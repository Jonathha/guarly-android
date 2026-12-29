"""Real D8 dependency-link test against the installed Android build tools."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from verify_cloud_layout import layout_in_package, platform_classes, validate_links, inspect_module, class_collisions
from cloud_release import validate_class_set, verify_jar
from verify_cloud_members import audit_members


class RealDexDependencyTest(unittest.TestCase):
    def test_new_compiled_dependency_links_and_missing_dependency_is_rejected(self):
        sdk=os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
        java=os.environ.get("JAVA_HOME")
        if not sdk or not java:
            self.skipTest("Requires the real installed Android SDK and JDK")
        platform=Path(sdk)/"platforms/android-36.1/android.jar"
        d8=Path(sdk)/"build-tools/36.1.0/d8"
        javac=Path(java)/"bin/javac"
        if not all(p.is_file() for p in (platform,d8,javac)):
            self.skipTest("Android SDK 36.1 D8/JDK unavailable")
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            sources={
                "Host": "package fixture; public class Host { public String value(){return \"host\";} }",
                "Dependency": "package fixture; public class Dependency { public String text(){return \"dep\";} public static class DepException extends RuntimeException {} }",
                "BuildOnly": "package fixture; import java.lang.annotation.*; @Retention(RetentionPolicy.CLASS) public @interface BuildOnly {}",
                "NamespaceDependency": "package kotlinx.cloudtest; public class NamespaceDependency { public String text(){return \"new\";} }",
                "Pair": "package android.util; public class Pair {}",
                "Feature": "package fixture; @BuildOnly public class Feature extends Host { public String inherited(){return value()+toString();} public String text(Host host){return host.value()+new Dependency().text();} public Object asDependency(Object v){return (Dependency)v;} public String newNamespace(){return new kotlinx.cloudtest.NamespaceDependency().text();} public String caught(Host h){try{return h.value();} catch(Dependency.DepException e){return \"caught\";}} }",
            }
            for name,source in sources.items():
                (root/(name+".java")).write_text(source)
            classes=root/"classes"
            subprocess.run([str(javac),"--release","11","-d",str(classes),*[str(root/(n+".java")) for n in sources]],check=True)
            jars={}
            for name in sources:
                p=root/(name+".jar")
                with zipfile.ZipFile(p,"w") as jar:
                    package={"NamespaceDependency":"kotlinx/cloudtest","Pair":"android/util"}.get(name,"fixture")
                    jar.write(classes/package/(name+".class"),f"{package}/{name}.class")
                    for nested in sorted((classes/package).glob(name+"$*.class")):
                        jar.write(nested,package+"/"+nested.name)
                jars[name]=p
            outputs={}
            for name,deps in (("Host",[]),("Dependency",[]),("NamespaceDependency",[]),("Pair",[]),
                              ("Feature",["Host","Dependency","NamespaceDependency","BuildOnly"])):
                target=root/(name+"-dex.jar")
                args=[str(d8),"--release","--min-api","24","--lib",str(platform),"--output",str(target)]
                for dep in deps:
                    args.extend(("--classpath",str(jars[dep])))
                args.append(str(jars[name]))
                subprocess.run(args,check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
                canonical=root/(name+"-canonical.jar")
                verify_jar(target,canonical)
                outputs[name]=canonical
            host=layout_in_package(outputs["Host"])
            dep=layout_in_package(outputs["Dependency"],True)
            feature=layout_in_package(outputs["Feature"],True)
            self.assertIn("Lfixture/Host;",feature.references)
            self.assertIn("Lfixture/Dependency;",feature.references)
            self.assertIn("Lfixture/Dependency$DepException;",feature.references)
            self.assertNotIn("Lfixture/BuildOnly;",feature.references)
            namespace=inspect_module(outputs["NamespaceDependency"],"new-namespace")
            system=platform_classes()
            self.assertIn("Lkotlinx/cloudtest/NamespaceDependency;",namespace.classes)
            self.assertIn("Lkotlinx/cloudtest/NamespaceDependency;",feature.references)
            self.assertFalse(class_collisions(namespace.classes,host.classes,system))
            shadow=inspect_module(outputs["Pair"],"shadow")
            self.assertIn("Landroid/util/Pair;",class_collisions(shadow.classes,host.classes,system))
            combined,refs=validate_class_set({"feature":feature,"dep":dep,"namespace":namespace})
            validate_links(refs,combined,host.classes,system)
            module_paths=[outputs["Feature"],outputs["Dependency"],outputs["NamespaceDependency"]]
            result=audit_members(outputs["Host"],module_paths,system)
            self.assertGreater(result["hostLinks"],0)
            # Compile the same host class with a removed / inaccessible member
            # while keeping the original cloud DEX byte for byte.
            for body,diagnosis,qualifier in [("","missing","public "),("private String value(){return \"bad\";}","inaccessible","public "),("public String value(){return \"package\";}","non-public","")]:
                alt=root/diagnosis
                alt.mkdir()
                src=alt/"Host.java"
                src.write_text("package fixture; "+qualifier+"class Host { "+body+" }")
                alt_classes=alt/"classes"
                subprocess.run([str(javac),"--release","11","-d",str(alt_classes),str(src)],check=True)
                alt_jar=alt/"host.jar"
                with zipfile.ZipFile(alt_jar,"w") as jar:
                    jar.write(alt_classes/"fixture/Host.class","fixture/Host.class")
                alt_dex=alt/"host-dex.jar"
                subprocess.run([str(d8),"--release","--min-api","24","--lib",str(platform),"--output",str(alt_dex),str(alt_jar)],
                    check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
                with self.assertRaisesRegex(RuntimeError,diagnosis+" (?:inherited |host )?(?:member|owner)"):
                    audit_members(alt_dex,module_paths,system)
            with self.assertRaisesRegex(RuntimeError,"Lfixture/Dependency;"):
                validate_links(feature.references,feature.classes,host.classes,platform_classes())


if __name__=="__main__":
    unittest.main()
