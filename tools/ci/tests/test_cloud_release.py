"""Local isolated contract/byte orchestration tests (no GitHub or R2 traffic).

DEX-shaped fixtures model compiler output only; Android compilation/loading is
verified separately with real Gradle/Android tooling.
"""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud


class Repo:
    def __init__(self,root):
        self.root=root
        self.git("init","-q")
        self.git("config","user.email","test@example.invalid")
        self.git("config","user.name","Cloud fixture")
        self.write("app/build.gradle.kts","// host")
        self.write("app/src/main/java/Host.kt","class Host")
        self.write("cloud-ui/src/UI.kt","interface UI")

    def git(self,*args):
        return subprocess.check_output(["git","-C",str(self.root),*args],text=True).strip()

    def write(self,path,data):
        p=self.root/path
        p.parent.mkdir(parents=True,exist_ok=True)
        p.write_text(data)

    def commit(self,description,modules):
        self.write(cloud.REGISTRY,json.dumps({"schemaVersion":1,"modules":modules}))
        self.git("add","-A")
        self.git("commit","-qm",description)
        return cloud.Tree(self.root,"HEAD")


def module(i="ui-shell",deps=(),directory="cloud-ui",name=None):
    return dict(id=i,name=name or i,kind="dex-jar",minSdk=24,abis=[],dependencies=list(deps),
                sourcePaths=[directory+"/src/"],task=f":{directory}:assembleCloud{i.replace('-','').title()}Release",
                artifact=f"{directory}/build/outputs/cloud/{i}.jar")


def fake_manifest(tree,seed):
    return [cloud.descriptor(mod,hashlib.sha256((seed+i).encode()).hexdigest(),123)
            for i,mod in sorted(tree.registry().items())]


class CompareTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo=Repo(Path(self.temp.name))
        self.ui=module()
        self.base=self.repo.commit("release baseline",[self.ui])
        self.host=self.base.host_contract()
        self.baseline=fake_manifest(self.base,"base")

    def compare(self,prior,head,prior_manifest):
        return cloud.compare_trees(self.base,prior,head,self.host,self.baseline,prior_manifest)

    def test_noop_identical_source_reuses_current_descriptor(self):
        self.repo.write("docs/readme.txt","documentation")
        head=self.repo.commit("non-build docs",[self.ui])
        registry,reuse,build,remove=self.compare(self.base,head,self.baseline)
        self.assertEqual(list(registry),["ui-shell"])
        self.assertEqual(reuse["ui-shell"],self.baseline[0])
        self.assertEqual(build,[])
        self.assertEqual(remove,[])

    def test_new_cloud_screen_and_destination_do_not_change_ob_contract(self):
        self.repo.write("cloud-ui/src/main/java/com/example/ui/navigation/NavigationState.kt",
                        "enum class AppScreen { HOME, NEW_SCREEN }")
        self.repo.write("cloud-ui/src/main/java/com/example/ui/NewScreen.kt", "class NewScreen")
        self.repo.write("cloud-ui/src/main/cloudAssets/guarly-cloud/new-screen.json", "{}")
        head=self.repo.commit("new compatible cloud screen",[self.ui])
        self.assertEqual(head.host_contract(),self.host)
        _,reuse,build,remove=self.compare(self.base,head,self.baseline)
        self.assertEqual(build,["ui-shell"])
        self.assertFalse(reuse or remove)

    def test_prior_cloud_revision_compared_not_just_original_ob(self):
        self.repo.write("cloud-ui/src/UI.kt","interface UpdatedUI")
        prior=self.repo.commit("published cloud update",[self.ui])
        previous=fake_manifest(prior,"previous")
        self.repo.write("docs/readme.txt","docs changed")
        head=self.repo.commit("same cloud UI",[self.ui])
        _,reuse,build,_=self.compare(prior,head,previous)
        self.assertEqual(build,[])
        self.assertEqual(reuse["ui-shell"],previous[0])
        self.repo.write("cloud-ui/src/UI.kt","interface UI")
        reverted=self.repo.commit("revert to released baseline",[self.ui])
        _,reuse,build,_=self.compare(prior,reverted,previous)
        self.assertEqual(build,[])
        self.assertEqual(reuse["ui-shell"],self.baseline[0])

    def test_new_dependency_added_and_transitive_change_rebuilds_dependents(self):
        dep=module("theme",directory="cloud-theme")
        self.repo.write("cloud-theme/src/Theme.kt","class Theme")
        with_dep=module(deps=["theme"])
        prior=self.repo.commit("added dependency",[with_dep,dep])
        registry,reuse,build,remove=self.compare(self.base,prior,self.baseline)
        self.assertEqual(build,["theme","ui-shell"])
        self.assertFalse(reuse or remove)
        previous=fake_manifest(prior,"dependent")
        self.repo.write("cloud-theme/src/Theme.kt","class ChangedTheme")
        head=self.repo.commit("transitive theme change",[with_dep,dep])
        _,reuse,build,_=self.compare(prior,head,previous)
        self.assertEqual(build,["theme","ui-shell"])
        self.assertFalse(reuse)

    def test_removed_dependency_excluded_and_ui_recompiled(self):
        self.repo.write("cloud-theme/src/Theme.kt","class Theme")
        prior=self.repo.commit("new dep",[module(deps=["theme"]),module("theme",directory="cloud-theme")])
        self.repo.write("cloud-ui/src/UI.kt","interface UI2")
        head=self.repo.commit("remove dep",[self.ui])
        _,reuse,build,remove=self.compare(prior,head,fake_manifest(prior,"dependent"))
        self.assertEqual(build,["ui-shell"])
        self.assertEqual(remove,["theme"])
        self.assertFalse(reuse)

    def test_removal_can_reuse_exact_original_baseline(self):
        self.repo.write("cloud-theme/src/Theme.kt","class Theme")
        prior=self.repo.commit("new dep",[module(deps=["theme"]),module("theme",directory="cloud-theme")])
        head=self.repo.commit("restore original registry",[self.ui])
        _,reuse,build,remove=self.compare(prior,head,fake_manifest(prior,"dependent"))
        self.assertEqual(build,[])
        self.assertEqual(remove,["theme"])
        self.assertEqual(reuse["ui-shell"],self.baseline[0])

    def test_missing_dependency_cycle_orphan_and_native_sources_rejected(self):
        fixtures=[
            [module(deps=["missing"])],
            [module(deps=["theme"]),module("theme",deps=["ui-shell"],directory="cloud-theme")],
            [module(),module("orphan",directory="cloud-orphan")],
            [dict(self.ui,sourcePaths=["app/src/main/"])],
            [dict(self.ui,minSdk=35)],
            [dict(self.ui,abis=["arm64-v8a"])],
        ]
        for modules in fixtures:
            with self.subTest(modules=modules),self.assertRaises(cloud.CloudError):
                cloud.parse_registry({"schemaVersion":1,"modules":modules})

    def test_native_source_resources_or_build_config_change_requires_ob(self):
        self.repo.write("app/src/main/java/Host.kt","class NewHost")
        head=self.repo.commit("native host changed",[self.ui])
        with self.assertRaises(cloud.NeedsOb):
            self.compare(self.base,head,self.baseline)

    def test_artifact_tool_change_rebuilds_without_requiring_new_native_ob(self):
        self.repo.write(cloud.ARTIFACT_TOOL,"# changed DEX normalization")
        head=self.repo.commit("cloud artifact tool changed",[self.ui])
        _,reuse,build,_=self.compare(self.base,head,self.baseline)
        self.assertEqual(build,["ui-shell"])
        self.assertFalse(reuse)

    def test_member_verifier_and_sdk_symbol_reader_change_rebuilds_without_new_ob(self):
        for path in (cloud.MEMBER_INSPECTOR,cloud.SDK_INSPECTOR):
            with self.subTest(path=path):
                self.repo.write(path,"# changed verifier")
                head=self.repo.commit("member audit tool changed",[self.ui])
                self.assertEqual(head.host_contract(),self.host)
                _,reuse,build,_=self.compare(self.base,head,self.baseline)
                self.assertEqual(build,["ui-shell"])
                self.assertFalse(reuse)

    def test_atomic_ready_fields_require_exact_staged_baseline_and_legacy_is_unchanged(self):
        root=self.repo.root
        env={"GITHUB_REPOSITORY":"Jonathha/guarly-android","GITHUB_RUN_ID":"123",
             "GITHUB_SHA":self.base.commit,"FF_CLOUD_HOST_CONTRACT":self.host,
             "BUILD_ID":"00000000-0000-4000-8000-000000000801","APK_SHA256":"a"*64,
             "RELEASE_VERSION_CODE":"801","FF_CLOUD_BASELINE_PATH":str(root/"baseline.json")}
        with patch.dict(cloud.os.environ,env,clear=True):
            identity=cloud.baseline_identity(root)
            payload=dict(identity,modules=self.baseline)
            (root/"baseline.json").write_bytes(cloud.canonical(payload))
            self.assertEqual(cloud.cloud_ready_fields(root),{"cloudHostContract":self.host,"cloudModules":self.baseline})
            for bad in (dict(payload,apkSha256="b"*64),dict(payload,runId=124),dict(payload,modules=[])):
                (root/"baseline.json").write_bytes(cloud.canonical(bad))
                with self.assertRaises(cloud.CloudError):
                    cloud.cloud_ready_fields(root)
        with patch.dict(cloud.os.environ,{},clear=True):
            self.assertEqual(cloud.cloud_ready_fields(root),{})

    def test_registry_and_manifest_mismatch_refuses_old_artifact_reuse(self):
        self.repo.write("docs/readme.txt","docs")
        head=self.repo.commit("docs",[self.ui])
        for fake in ([dict(self.baseline[0],name="changed")],[],[dict(self.baseline[0],sha256="bad")]):
            with self.subTest(fake=fake),self.assertRaises(cloud.CloudError):
                self.compare(self.base,head,fake)


def make_dex_fixture(path,date=(2024,1,1,0,0,0),extra=None):
    path.parent.mkdir(parents=True,exist_ok=True)
    # Only an input fixture, not an executable D8 artifact.
    data=b"dex\n035\0"+b"\0"*104
    with zipfile.ZipFile(path,"w") as out:
        out.writestr(zipfile.ZipInfo("classes.dex",date),data)
        if extra:
            out.writestr(extra,b"not dex")


class IsolatedR2(cloud.R2):
    """Emulates exact S3 command inputs/status; executes production stage logic."""
    def __init__(self):
        self.objects={}
        self.puts=0
        self.gets=0
        self.corrupt_readback=False
        self.reject_upload=False

    def command(self,op,sha,args=()):
        def result(code=0,stdout="",stderr=""):
            return subprocess.CompletedProcess([op],code,stdout,stderr)
        if op=="head-object":
            return result(stdout=json.dumps({"ContentLength":len(self.objects[sha])})) if sha in self.objects else result(1,stderr="(404)")
        if op=="put-object":
            self.puts+=1
            if self.reject_upload:
                return result(1,stderr="(403)")
            if sha in self.objects:
                return result(1,stderr="(412)")
            self.objects[sha]=Path(args[args.index("--body")+1]).read_bytes()
            return result()
        if op=="get-object":
            self.gets+=1
            if sha not in self.objects:
                return result(1,stderr="(404)")
            data=self.objects[sha]
            if self.corrupt_readback:
                data=bytes([data[0]^1])+data[1:]
            Path(args[0]).write_bytes(data)
            return result()
        raise AssertionError(op)


class ArtifactTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)

    def test_canonical_archive_identical_despite_source_zip_timestamps(self):
        a,b,outa,outb=(self.root/f for f in ("a.jar","b.jar","oa.jar","ob.jar"))
        make_dex_fixture(a)
        make_dex_fixture(b,date=(2025,2,2,0,0,0))
        self.assertEqual(cloud.verify_jar(a,outa),cloud.verify_jar(b,outb))
        self.assertEqual(outa.read_bytes(),outb.read_bytes())

    def test_declared_visual_json_preserved_and_changes_artifact_digest(self):
        a,b,outa,outb=(self.root/f for f in ("a.jar","b.jar","oa.jar","ob.jar"))
        make_dex_fixture(a)
        make_dex_fixture(b)
        for path,value in ((a,b'{"schema":1,"titleSp":32}'),(b,b'{"schema":1,"titleSp":33}')):
            with zipfile.ZipFile(path,"a") as jar:
                jar.writestr("guarly-cloud/home-visuals.json",value)
        first=cloud.verify_jar(a,outa)
        second=cloud.verify_jar(b,outb)
        self.assertNotEqual(first[0],second[0])
        with zipfile.ZipFile(outa) as archive:
            self.assertEqual(archive.read("guarly-cloud/home-visuals.json"),b'{"schema":1,"titleSp":32}')
            self.assertEqual(set(archive.namelist()),{"classes.dex","guarly-cloud/home-visuals.json"})
        for entry,value in (("guarly-cloud/../escape.json",b"{}"),
                            ("guarly-cloud/native.so",b"{}"),
                            ("guarly-cloud/visuals.json",b"not JSON"),
                            ("guarly-cloud/visuals.json",b'{"nan":NaN}')):
            make_dex_fixture(a)
            with zipfile.ZipFile(a,"a") as jar:
                jar.writestr(entry,value)
            with self.assertRaises(cloud.CloudError):
                cloud.verify_jar(a,outa)

    def test_reject_source_or_native_payload_and_corrupt_jar(self):
        for extra in ("source.kt","lib/arm64-v8a/foo.so","../escape"):
            a,b=self.root/"a.jar",self.root/"o.jar"
            make_dex_fixture(a,extra=extra)
            with self.assertRaises(cloud.CloudError):
                cloud.verify_jar(a,b)
        (self.root/"a.jar").write_bytes(b"not a jar")
        with self.assertRaises(zipfile.BadZipFile):
            cloud.verify_jar(self.root/"a.jar",self.root/"o.jar")

    def test_real_staging_logic_puts_only_missing_digest_and_reads_every_time(self):
        archive=self.root/"a.jar"
        make_dex_fixture(archive)
        sha,size=cloud.file_hash(archive),archive.stat().st_size
        bucket=IsolatedR2()
        self.assertTrue(bucket.stage(sha,size,archive))
        self.assertFalse(bucket.stage(sha,size,archive))
        self.assertFalse(bucket.stage(sha,size))
        self.assertEqual(bucket.puts,1)
        self.assertEqual(bucket.gets,3)
        self.assertEqual(bucket.objects[sha],archive.read_bytes())

    def test_corrupted_readback_or_refused_upload_or_missing_reused_object_fails(self):
        archive=self.root/"a.jar"
        make_dex_fixture(archive)
        sha,size=cloud.file_hash(archive),archive.stat().st_size
        bucket=IsolatedR2()
        with self.assertRaises(cloud.CloudError):
            bucket.stage(sha,size)
        bucket.reject_upload=True
        with self.assertRaises(cloud.CloudError):
            bucket.stage(sha,size,archive)
        bucket.reject_upload=False
        bucket.stage(sha,size,archive)
        bucket.corrupt_readback=True
        with self.assertRaises(cloud.CloudError):
            bucket.stage(sha,size,archive)
        before=bucket.puts
        bucket.corrupt_readback=False
        with self.assertRaises(cloud.CloudError):
            bucket.stage(sha,size+1,archive)
        self.assertEqual(bucket.puts,before)

    def test_compilation_only_explicit_changed_tasks_and_noop_zero_gradle_calls(self):
        ui=module()
        registry={"ui-shell":ui}
        make_dex_fixture(self.root/ui["artifact"])
        bucket=IsolatedR2()
        real_run=subprocess.run
        calls=[]
        def runner(*args,**kwargs):
            calls.append(args[0])
            return subprocess.CompletedProcess(args[0],0)
        with patch.object(cloud.subprocess,"run",side_effect=runner):
            # fake R2 overrides command; Gradle is the only subprocess here.
            result=cloud.compile_modules(self.root,registry,{},["ui-shell"],bucket)
            self.assertEqual(calls,[["gradle","--no-daemon",":app:testDebugUnitTest",":cloud-ui:testReleaseUnitTest",ui["task"]]])
            self.assertEqual(bucket.puts,1)
            calls.clear()
            repeat=cloud.compile_modules(self.root,registry,{"ui-shell":result[0]},[],bucket)
            self.assertEqual(result,repeat)
            self.assertEqual(calls,[])
            self.assertEqual(bucket.puts,1)
        self.assertIs(cloud.subprocess.run,real_run)

    def test_skip_jvm_tests_still_builds_and_verifies_artifacts(self):
        ui=module()
        registry={"ui-shell":ui}
        artifact=self.root/ui["artifact"]
        make_dex_fixture(artifact)
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)) as gradle:
            result=cloud.compile_modules(self.root,registry,{},["ui-shell"],bucket,run_tests=False)
            self.assertEqual(gradle.call_args.args[0],["gradle","--no-daemon",ui["task"]])
            self.assertEqual(bucket.puts,1)
            self.assertEqual(result[0]["sha256"],hashlib.sha256(bucket.objects[result[0]["sha256"]]).hexdigest())
            artifact.write_bytes(b"bad artifact")
            with self.assertRaises(zipfile.BadZipFile):
                cloud.compile_modules(self.root,registry,{},["ui-shell"],bucket,run_tests=False)
            self.assertEqual(bucket.puts,1)

    def test_baseline_cli_keeps_tests_on_unless_explicitly_skipped(self):
        with patch.object(cloud.encryption,"capture_secret"), patch.object(cloud,"build_baseline") as baseline:
            cloud.main(["baseline","--output","baseline.json"])
            self.assertTrue(baseline.call_args.kwargs["run_tests"])
            cloud.main(["baseline","--output","baseline.json","--skip-tests"])
            self.assertFalse(baseline.call_args.kwargs["run_tests"])

    def test_missing_reused_digest_recovers_only_exact_identical_bytes(self):
        ui=module()
        registry={"ui-shell":ui}
        make_dex_fixture(self.root/ui["artifact"])
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)) as gradle:
            previous=cloud.compile_modules(self.root,registry,{},["ui-shell"],bucket)
            sha=previous[0]["sha256"]
            old=bucket.objects.pop(sha)
            gradle.reset_mock()
            recovered=cloud.compile_modules(self.root,registry,{"ui-shell":previous[0]},[],bucket)
            self.assertEqual(previous,recovered)
            self.assertEqual(bucket.objects[sha],old)
            self.assertEqual(gradle.call_count,1)
            bucket.objects.pop(sha)
            wrong=dict(previous[0],sha256="a"*64)
            with self.assertRaises(cloud.CloudError):
                cloud.compile_modules(self.root,registry,{"ui-shell":wrong},[],bucket)
            self.assertEqual(bucket.objects,{})

    def test_all_changed_artifacts_verified_before_first_put(self):
        ui=module(deps=["theme"])
        theme=module("theme",directory="cloud-theme")
        make_dex_fixture(self.root/theme["artifact"])
        invalid=self.root/ui["artifact"]
        invalid.parent.mkdir(parents=True,exist_ok=True)
        invalid.write_bytes(b"bad artifact")
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)):
            with self.assertRaises(zipfile.BadZipFile):
                cloud.compile_modules(self.root,{"ui-shell":ui,"theme":theme},{},["theme","ui-shell"],bucket)
        self.assertEqual(bucket.puts,0)

    def test_distinct_digest_size_budget_and_duplicate_size_consistency(self):
        item={"sha256":"a"*64,"sizeBytes":250_000_000}
        cloud.validate_set_size([item,item,{"sha256":"b"*64,"sizeBytes":250_000_000}])
        with self.assertRaises(cloud.CloudError):
            cloud.validate_set_size([item,dict(item,sizeBytes=1)])
        with self.assertRaises(cloud.CloudError):
            cloud.validate_set_size([item,{"sha256":"b"*64,"sizeBytes":250_000_000},
                                     {"sha256":"c"*64,"sizeBytes":1}])

    def test_existing_bucket_fallback_uses_complete_tuple_without_mixing_credentials(self):
        endpoint="https://"+"a"*32+".r2.cloudflarestorage.com"
        existing={"FF_BUILD_R2_ENDPOINT":endpoint,"FF_BUILD_R2_BUCKET_NAME":"existing-bucket",
                  "FF_BUILD_R2_ACCESS_KEY_ID":"existing-id","FF_BUILD_R2_SECRET_ACCESS_KEY":"existing-secret"}
        with patch.dict(cloud.os.environ,dict(existing,FF_CLOUD_R2_ACCESS_KEY_ID="partial"),clear=True):
            bucket=cloud.R2()
            self.assertEqual(bucket.bucket,"existing-bucket")
            self.assertEqual(bucket.environment["AWS_ACCESS_KEY_ID"],"existing-id")
        explicit={"FF_CLOUD_R2_ENDPOINT":endpoint,"FF_CLOUD_R2_BUCKET_NAME":"cloud-bucket",
                  "FF_CLOUD_R2_ACCESS_KEY_ID":"cloud-id","FF_CLOUD_R2_SECRET_ACCESS_KEY":"cloud-secret"}
        with patch.dict(cloud.os.environ,dict(existing,**explicit),clear=True):
            bucket=cloud.R2()
            self.assertEqual(bucket.bucket,"cloud-bucket")
            self.assertEqual(bucket.environment["AWS_ACCESS_KEY_ID"],"cloud-id")

    def test_no_secrets_in_gradle_environment_and_duplicate_classes_fail(self):
        with patch.dict(cloud.os.environ,{"FF_CLOUD_CALLBACK_SECRET":"private","AWS_SECRET_ACCESS_KEY":"private",
                 "FF_BUILD_R2_SECRET_ACCESS_KEY":"private","FF_CLOUD_R2_ACCESS_KEY_ID":"private",
                 "KEYSTORE_PATH":"private","FF_CLOUD_HOST_CONTRACT":"a"*64,"RELEASE_VERSION_CODE":"718"},clear=True):
            env=cloud.gradle_environment()
            self.assertEqual(env,{"FF_CLOUD_HOST_CONTRACT":"a"*64,"RELEASE_VERSION_CODE":"718"})
        self.assertEqual(cloud.validate_class_set({"ui-shell":{"L1;"},"theme":{"L2;"}}),({"L1;","L2;"},set()))
        with self.assertRaises(cloud.CloudError):
            cloud.validate_class_set({"ui-shell":{"L1;"},"theme":{"L1;"}})

    def test_official_apk_exact_key_sha_and_classes_verified_before_staging(self):
        host=b"fixture official APK bytes"
        expected=hashlib.sha256(host).hexdigest()
        identity={"baseBuildId":"00000000-0000-4000-8000-000000000801","baseApkSha256":expected}
        env={"FF_BUILD_R2_ENDPOINT":"https://"+"a"*32+".r2.cloudflarestorage.com",
             "FF_BUILD_R2_BUCKET_NAME":"existing-bucket","FF_BUILD_R2_ACCESS_KEY_ID":"existing-id",
             "FF_BUILD_R2_SECRET_ACCESS_KEY":"existing-secret","FF_CLOUD_CALLBACK_SECRET":"private"}
        with patch.dict(cloud.os.environ,env,clear=True),patch("verify_cloud_layout.inspect_host") as inspected:
            def download(args,**kwargs):
                self.assertEqual(args[args.index("--key")+1],
                    f"builds/ff/801/{identity['baseBuildId']}/{expected}.apk")
                self.assertNotIn("FF_CLOUD_CALLBACK_SECRET",kwargs["env"])
                Path(args[-1]).write_bytes(host)
                return subprocess.CompletedProcess(args,0)
            with patch.object(cloud.subprocess,"run",side_effect=download):
                cloud.inspect_released_host(identity,801,{"LRealUi;"})
            inspected.assert_called_once()
            self.assertEqual(inspected.call_args.args[1],{"LRealUi;"})
            inspected.reset_mock()
            def corrupt(args,**kwargs):
                Path(args[-1]).write_bytes(b"wrong base")
                return subprocess.CompletedProcess(args,0)
            with patch.object(cloud.subprocess,"run",side_effect=corrupt),self.assertRaises(cloud.CloudError):
                cloud.inspect_released_host(identity,801,{"LRealUi;"})
            inspected.assert_not_called()

    def test_base_host_class_collision_aborts_before_any_artifact_put(self):
        ui=module()
        make_dex_fixture(self.root/ui["artifact"])
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)):
            with self.assertRaises(RuntimeError):
                cloud.compile_modules(self.root,{"ui-shell":ui},{},["ui-shell"],bucket,
                    inspect=lambda *_:{"LHostDuplicate;"},
                    inspect_host=lambda *_:(_ for _ in ()).throw(RuntimeError("collision")))
        self.assertEqual(bucket.puts,0)

    def test_member_gate_observes_reused_and_new_dependencies_without_extra_readback(self):
        from verify_cloud_members import Definition, audit_observed_members
        theme=module("theme",directory="cloud-theme")
        ui=module(deps=["theme"])
        registry={"ui-shell":ui,"theme":theme}
        make_dex_fixture(self.root/ui["artifact"])
        make_dex_fixture(self.root/theme["artifact"])
        with zipfile.ZipFile(self.root/theme["artifact"],"a") as jar:
            jar.writestr("guarly-cloud/theme.json",b"{}")
        member=("method","value","()V")
        host={"LHost;":Definition(1,[],{member:1})}
        bucket=IsolatedR2()
        inspected=[]
        def inspect(path,i):
            self.assertTrue(path.is_file())
            inspected.append(i)
            name="L"+i+";"
            return cloud.ObservedModule({name},{"LHost;"},set(),{name:Definition(1,[],{})},{("LHost;",*member)})
        audits=[]
        def verify(classes,refs,observed):
            self.assertEqual(set(observed),set(registry))
            self.assertEqual(len(classes),2)
            self.assertEqual(refs,{"LHost;"})
            mods={k:v for layout in observed.values() for k,v in layout.definitions.items()}
            targets=set().union(*(layout.targets for layout in observed.values()))
            result=audit_observed_members(host,mods,targets,set())
            audits.append(result)
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)):
            result=cloud.compile_modules(self.root,registry,{},list(registry),bucket,inspect=inspect,inspect_host_abi=verify)
            self.assertEqual((bucket.gets,bucket.puts,len(audits)),(2,2,1))
            previous={x["id"]:x for x in result}
            inspected.clear()
            cloud.compile_modules(self.root,registry,previous,[],bucket,inspect=inspect,inspect_host_abi=verify)
            self.assertEqual((bucket.gets,bucket.puts,len(audits)),(4,2,1))
            self.assertCountEqual(inspected,list(registry))
            # A genuine descriptor change reusing existing immutable bytes
            # audits the complete closure without recompilation/new upload.
            cloud.compile_modules(self.root,registry,previous,[],bucket,inspect=inspect,inspect_host_abi=verify,audit_reused_change=True)
            self.assertEqual((bucket.gets,bucket.puts,len(audits)),(6,2,2))
            # Exact missing object repair must audit the rebuilt + reused closure again.
            bucket.objects.pop(previous["theme"]["sha256"])
            cloud.compile_modules(self.root,registry,previous,[],bucket,inspect=inspect,inspect_host_abi=verify)
            self.assertEqual((bucket.gets,bucket.puts,len(audits)),(8,3,3))
            # New bytes must not be uploaded when their member ABI is incompatible.
            with zipfile.ZipFile(self.root/ui["artifact"],"a") as jar:
                jar.writestr("guarly-cloud/new.json",b"{}")
            host["LHost;"]=Definition(1,[],{})
            with self.assertRaisesRegex(RuntimeError,"missing member"):
                cloud.compile_modules(self.root,registry,{"theme":previous["theme"]},["ui-shell"],bucket,
                    inspect=inspect,inspect_host_abi=verify)
            self.assertEqual((bucket.gets,bucket.puts,len(audits)),(9,3,3))

    def test_official_apk_member_gate_uses_verified_local_host_and_observed_module(self):
        from verify_cloud_members import Definition
        apk=self.root/"official.apk"
        apk.write_bytes(b"fixture APK")
        classes={"LRealUi;"}
        definitions={"LRealUi;":Definition(1,[],{})}
        targets={("LHost;","method","value","()V")}
        observed={"ui-shell":cloud.ObservedModule(classes,{"LHost;"},set(),definitions,targets)}
        host={"LHost;":Definition(1,[],{("method","value","()V"):1})}
        with patch("verify_cloud_layout.inspect_host") as types,patch("verify_cloud_members.read_artifact",return_value=(host,set())) as read,patch("verify_cloud_members.audit_observed_members",return_value={"hostLinks":1}) as audit:
            cloud.inspect_verified_apk(apk,cloud.file_hash(apk),classes,{"LHost;"},observed)
            types.assert_called_once_with(apk,classes,{"LHost;"})
            read.assert_called_once_with(apk)
            audit.assert_called_once_with(host,definitions,targets)
            with self.assertRaisesRegex(cloud.CloudError,"Incomplete cloud member"):
                cloud.inspect_verified_apk(apk,cloud.file_hash(apk),classes,{"LHost;"},{})
            self.assertEqual(audit.call_count,1)

    def test_dependency_resource_collision_rejected(self):
        from verify_cloud_layout import DexLayout
        a=DexLayout({"L1;"},set(),{"guarly-cloud/home-visuals.json"})
        b=DexLayout({"L2;"},set(),{"guarly-cloud/home-visuals.json"})
        with self.assertRaisesRegex(cloud.CloudError,"resource paths"):
            cloud.validate_class_set({"ui-shell":a,"dependency":b})
        b=DexLayout({"L2;"},set(),{"guarly-cloud/another.json"})
        self.assertEqual(cloud.validate_class_set({"ui-shell":a,"dependency":b})[0],{"L1;","L2;"})

    def test_signed_callback_domains_separate_legacy_and_cloud(self):
        import hmac
        payload={"phase":"ready","id":"test","modules":[]}
        secret=b"local-secret-that-is-long-enough"
        timestamp="1700000000"
        raw,a=cloud.callback_payload(payload,secret,timestamp,"ff-build-v1")
        _,b=cloud.callback_payload(payload,secret,timestamp,"ff-cloud-v1")
        self.assertEqual(a,hmac.new(secret,b"ff-build-v1\n"+timestamp.encode()+b"\n"+raw,hashlib.sha256).hexdigest())
        self.assertNotEqual(a,b)

    def test_compiler_error_never_stages_new_revision(self):
        ui=module()
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",side_effect=subprocess.CalledProcessError(1,["gradle"])):
            with self.assertRaises(subprocess.CalledProcessError):
                cloud.compile_modules(self.root,{"ui-shell":ui},{},["ui-shell"],bucket)
        self.assertEqual(bucket.puts,0)
        self.assertEqual(bucket.objects,{})


if __name__=="__main__":
    unittest.main()
