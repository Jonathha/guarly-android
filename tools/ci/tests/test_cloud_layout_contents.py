"""Actual AAPT2 packaging check: cloud feature templates must not be in the installed APK."""
import os
import zipfile
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from verify_cloud_layout import inspect_host_resources
from cloud_release import RESOURCE_ENTRY, CloudError, verify_jar


class CloudLayoutContentsTest(unittest.TestCase):
    def test_compiled_feature_layout_is_detected_but_empty_host_is_accepted(self):
        sdk_raw=os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
        if not sdk_raw:
            self.skipTest("Android SDK unavailable")
        sdk=Path(sdk_raw)
        aapt=sdk/"build-tools/36.1.0/aapt2"
        platform=sdk/"platforms/android-36.1/android.jar"
        if not aapt.is_file() or not platform.is_file():
            self.skipTest("Android build-tools 36.1 unavailable")
        with tempfile.TemporaryDirectory() as directory:
            root=Path(directory)
            manifest=root/"AndroidManifest.xml"
            manifest.write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.cloud.packagingfixture"><uses-sdk android:minSdkVersion="24"/><application android:hasCode="false"/></manifest>')
            clean=root/"clean.apk"
            subprocess.run([str(aapt),"link","-I",str(platform),"--manifest",str(manifest),"-o",str(clean)],check=True)
            inspect_host_resources(clean)
            layout=root/"res/layout/activity_game_space.xml"
            layout.parent.mkdir(parents=True)
            layout.write_text('<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android" android:layout_width="match_parent" android:layout_height="match_parent"/>')
            flat=root/"res.zip"
            subprocess.run([str(aapt),"compile","--dir",str(root/"res"),"-o",str(flat)],check=True)
            duplicate=root/"duplicate.apk"
            subprocess.run([str(aapt),"link","-I",str(platform),"--manifest",str(manifest),"-o",str(duplicate),str(flat)],check=True)
            with self.assertRaisesRegex(RuntimeError,"activity_game_space"):
                inspect_host_resources(duplicate)

            # The cloud pack is an actual AAPT2 archive, with its own
            # resource namespace, not a layout template duplicated in base.
            manifest.write_text(manifest.read_text().replace("com.example.cloud.packagingfixture",
                "com.example.guarly.cloud.resources"))
            pack=root/"resource-pack.apk"
            subprocess.run([str(aapt),"link","-I",str(platform),"--manifest",str(manifest),"-o",str(pack),str(flat)],check=True)
            module=root/"module.jar";canonical=root/"canonical.jar"
            def write_module():
                with zipfile.ZipFile(module,"w") as z:
                    z.writestr("classes.dex", b"dex\n035\0"+bytes(104))
                    z.write(pack,RESOURCE_ENTRY)
            write_module()
            verify_jar(module,canonical)
            with zipfile.ZipFile(canonical) as z:
                self.assertEqual(z.read(RESOURCE_ENTRY),pack.read_bytes())
            with zipfile.ZipFile(pack,"a") as z:
                z.writestr("classes.dex",b"NOT a resource")
            write_module()
            with self.assertRaisesRegex(CloudError,"Non-resource payload"):
                verify_jar(module,canonical)


if __name__=="__main__":
    unittest.main()
