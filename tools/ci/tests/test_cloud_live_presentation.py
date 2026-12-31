"""Synthetic signed-revision CI tests, independent live labels; no network or Android build."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud
import live_presentation as live
import apk_catalog as catalog
from test_cloud_release import Repo, IsolatedR2, fake_manifest, make_dex_fixture
from test_cloud_native import elf, native_entries, make_zip

MARKERS = ("internal const val DOWNLOAD_PROOF_VERSION = 1\n"
           "internal const val LIVE_PRESENTATION_VERSION = 1\n")
CERT = "a"*64
EMPTY = b'{"labels":{},"schemaVersion":1}'


def labels(value):
    return json.dumps({"schemaVersion":1,"labels":{"home.title":{"pt":value,"en":"Home","default":"Guarly"}}},
                      ensure_ascii=False,indent=2)


class SchemaTest(unittest.TestCase):
    def test_canonical_default_pretty_source_utf8_and_utf16_limit(self):
        actual=Path(__file__).resolve().parents[3]/live.SOURCE
        self.assertEqual(actual.read_bytes(),EMPTY)
        self.assertEqual(live.parse(EMPTY,True),EMPTY)
        self.assertEqual(live.parse(b'{"schemaVersion":1,"labels":{}}'),EMPTY)
        text=labels("Início ☀")
        result=live.parse(text.encode())
        self.assertIn("Início ☀".encode(),result)
        self.assertTrue(result.startswith(b'{"labels":{"home.title":{"default":'))
        self.assertEqual(live.parse(result,True),result)
        self.assertEqual(live.descriptor(result)["sha256"],hashlib.sha256(result).hexdigest())
        self.assertEqual(live.parse(labels("😀"*60).encode()),live.canonical(json.loads(labels("😀"*60))))
        with self.assertRaises(live.PresentationError):
            live.parse(labels("😀"*61).encode())

    def test_reject_duplicate_schema_locale_key_controls_and_nontext(self):
        invalid=[
            b'{"schemaVersion":1,"schemaVersion":1,"labels":{}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":"x","pt":"y"}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":"x"},"a":{"pt":"y"}}}',
            b'{"schemaVersion":true,"labels":{}}',
            b'{"schemaVersion":2,"labels":{}}',
            b'{"schemaVersion":1,"labels":{},"unexpected":true}',
            b'{"schemaVersion":1,"labels":{"a":{}}}',
            b'{"schemaVersion":1,"labels":{"A":{"pt":"x"}}}',
            b'{"schemaVersion":1,"labels":{"a":{"fr":"x"}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":""}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":4}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":"\\u0000"}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":"\\u0085"}}}',
            b'{"schemaVersion":1,"labels":{"a":{"pt":"\\ud800"}}}',
            json.dumps({"schemaVersion":1,"labels":{f"k{i}":{"pt":"x"} for i in range(257)}}).encode(),
            EMPTY+b" "*live.MAX_BYTES,
        ]
        for payload in invalid:
            with self.subTest(payload=payload[:90]),self.assertRaises(live.PresentationError):
                live.parse(payload)
        with self.assertRaises(live.PresentationError):
            live.parse(b'{"schemaVersion":1,"labels":{}}',require_canonical=True)

    def test_r2_exact_canonical_object_reuse_and_corruption(self):
        with tempfile.TemporaryDirectory() as d:
            bucket=IsolatedR2()
            descriptor=live.stage(live.parse(labels("Teste").encode()),bucket,d)
            self.assertEqual(bucket.puts,1)
            live.readback(descriptor,bucket)
            self.assertEqual(bucket.puts,1)
            bucket.corrupt_readback=True
            with self.assertRaises(cloud.CloudError):
                live.readback(descriptor,bucket)
            for size in (0,30,True,live.MAX_BYTES+1):
                with self.assertRaises(live.PresentationError):
                    live.validate_descriptor(dict(descriptor,sizeBytes=size))


class RevisionTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo=Repo(Path(self.temp.name))
        self.root=self.repo.root
        self.mods=json.loads((Path(__file__).resolve().parents[3]/cloud.REGISTRY).read_bytes())["modules"]
        self.repo.write(cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE,MARKERS)
        self.repo.write(cloud.DOWNLOAD_PROOF_CLIENT_SOURCE,"class CloudRequestProof")
        self.repo.write(cloud.LIVE_PRESENTATION_CLIENT_SOURCE,"class CloudLivePresentation")
        self.repo.write(cloud.LIVE_PRESENTATION_SOCKET_SOURCE,"class CloudLiveSocket")
        self.repo.write("keys/signing/release-signing-certificate.sha256",CERT)
        self.repo.write("cloud-security/src/lib.rs","fn a(){}")
        self.repo.write("cloud-native/src/motor.cpp","void run(){}")
        self.repo.write(live.SOURCE,EMPTY.decode())
        self.base=self.repo.commit("signed baseline source",self.mods)
        self.bucket=IsolatedR2()
        self.temp_objects=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp_objects.cleanup)
        self.objects=Path(self.temp_objects.name)
        self.module_desc=[]
        self.catalog_apk=self.objects/"fixture.apk"
        make_zip(self.catalog_apk,{"classes.dex":b"synthetic APK"})
        self.apk_identity=catalog.identity(721,catalog.file_sha256(self.catalog_apk),self.catalog_apk.stat().st_size,CERT)
        self.catalog=catalog.stage(self.catalog_apk,self.apk_identity,self.bucket,self.objects)
        self.base_presentation=live.stage(EMPTY,self.bucket,self.objects)
        for ident,item in self.base.registry().items():
            raw=self.objects/(ident+".raw")
            out=self.objects/(ident+".artifact")
            if ident=="ui-shell":
                make_dex_fixture(raw)
                digest,size=cloud.verify_jar(raw,out)
            else:
                if ident=="native-features" and item["abis"]==["arm64-v8a"]:
                    entries={f"lib/arm64-v8a/{name}":elf("arm64-v8a") for name in cloud.ARM64_FEATURE_LIBRARIES}
                else:
                    entries=(native_entries() if ident=="native-features" else
                             {f"lib/{abi}/libguarly_security.so":elf(abi) for abi in cloud.NATIVE_ABIS})
                make_zip(raw,entries)
                digest,size=cloud.verify_native_zip(raw,out,item["abis"],ident)
            self.bucket.objects[digest]=out.read_bytes()
            self.module_desc.append(cloud.descriptor(item,digest,size))
        self.module_desc.sort(key=lambda item:item["id"])

    def plan(self,head):
        identity={"id":"fixture","sha":head.commit,"baseBuildId":"fixture","baseApkSha256":self.apk_identity["apkSha256"],
                  "hostContract":self.base.host_contract(),"expectedGeneration":1}
        base={"sourceCommit":self.base.commit,"versionCode":721,"versionName":"721",
              "apkCatalog":self.catalog,"apkSizeBytes":self.apk_identity["apkSizeBytes"],"certSha256":CERT,
              "modules":self.module_desc,"downloadProofVersion":1,
              "livePresentationVersion":1,"uiPresentation":self.base_presentation}
        prior={"sourceCommit":self.base.commit,"apkCatalog":self.catalog,"modules":self.module_desc,
               "downloadProofVersion":1,"livePresentationVersion":1,"uiPresentation":self.base_presentation}
        env={"FF_CLOUD_BASE_SHA":self.base.commit,"FF_CLOUD_PRIOR_SOURCE_SHA":self.base.commit,
             "FF_CLOUD_BASE_VERSION_CODE":"721"}
        return identity,base,prior,env

    def test_labels_only_real_compare_and_stage_no_gradle_and_one_new_object(self):
        self.repo.write(live.SOURCE,labels("Novo início"))
        head=self.repo.commit("labels only",self.mods)
        self.assertEqual(head.host_contract(),self.base.host_contract())
        reg,reuse,build,removed=cloud.compare_trees(self.base,self.base,head,self.base.host_contract(),self.module_desc,self.module_desc)
        self.assertEqual(build,[]);self.assertEqual(set(reuse),set(reg));self.assertEqual(removed,[])
        identity,base,prior,env=self.plan(head)
        puts=self.bucket.puts
        original=subprocess.run
        gradle_calls=[]
        def run(args,*a,**k):
            if args[0]=="gradle":
                gradle_calls.append(args)
                return subprocess.CompletedProcess(args,0)
            return original(args,*a,**k)
        with patch.dict(os.environ,env),patch.object(cloud,"job_identity",return_value=identity), \
                patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                patch.object(cloud,"R2",return_value=self.bucket), \
                patch.object(cloud,"inspect_release_module",return_value=cloud.ObservedModule(set(),set(),set(),{},set())), \
                patch.object(cloud,"job_callback") as callback,patch.object(cloud.subprocess,"run",side_effect=run):
            cloud.build_update(self.root)
        self.assertFalse(gradle_calls)
        self.assertEqual(self.bucket.puts,puts+1)
        self.assertEqual(callback.call_args.kwargs["modules"],self.module_desc)
        self.assertEqual(callback.call_args.kwargs["ui_presentation"],live.descriptor(live.source_bytes(head)))
        self.assertEqual(callback.call_args.kwargs["live_presentation_version"],1)

    def test_mixed_ui_and_label_update_keeps_normal_module_build(self):
        self.repo.write(live.SOURCE,labels("Novo"))
        self.repo.write("cloud-ui/src/UI.kt","interface NewUI")
        head=self.repo.commit("mixed",self.mods)
        reg,reuse,build,removed=cloud.compare_trees(self.base,self.base,head,self.base.host_contract(),self.module_desc,self.module_desc)
        self.assertEqual(build,["ui-shell"]);self.assertEqual(set(reuse),{"native-features","security-engine"})
        # Real synthetic JAR artifact after pinned commit, only Gradle execution mocked.
        output=self.root/reg["ui-shell"]["artifact"];output.parent.mkdir(parents=True)
        with zipfile.ZipFile(output,"w") as archive:
            archive.writestr("classes.dex",b"dex\n035\0"+b"\0"*104+b"updated")
        identity,base,prior,env=self.plan(head)
        puts=self.bucket.puts
        # Avoid intercepting git subprocess calls while observing Gradle: preserve
        # real run for git/check_output; handle only explicit gradle invocation.
        original=subprocess.run
        gradle_calls=[]
        def run(args,*a,**k):
            if args[0]=="gradle":
                gradle_calls.append(args)
                return subprocess.CompletedProcess(args,0)
            return original(args,*a,**k)
        with patch.dict(os.environ,env),patch.object(cloud,"job_identity",return_value=identity), \
                patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                patch.object(cloud,"R2",return_value=self.bucket), \
                patch.object(cloud,"inspect_release_module",return_value=cloud.ObservedModule(set(),set(),set(),{},set())), \
                patch.object(cloud,"download_released_apk",return_value=self.catalog_apk), \
                patch.object(cloud,"inspect_verified_apk"),patch.object(cloud,"job_callback") as callback, \
                patch.object(cloud.subprocess,"run",side_effect=run):
            cloud.build_update(self.root)
        self.assertEqual(len(gradle_calls),1)
        self.assertIn(reg["ui-shell"]["task"],gradle_calls[0])
        self.assertNotIn(reg["native-features"]["task"],gradle_calls[0])
        self.assertNotIn(reg["security-engine"]["task"],gradle_calls[0])
        self.assertEqual(self.bucket.puts,puts+2)
        self.assertEqual(callback.call_args.kwargs["ui_presentation"],live.descriptor(live.source_bytes(head)))

    def test_plan_capability_immutable_and_descriptor_matches_pinned_source(self):
        identity,base,prior,env=self.plan(self.base)
        for value in (None,False,0,2):
            bad=dict(prior,livePresentationVersion=value)
            with self.assertRaises(cloud.CloudError):
                cloud.live_presentation_plan(self.base,self.base,self.base,base,bad,1,self.base.registry())
        bad=dict(prior);del bad["uiPresentation"]
        with self.assertRaises(live.PresentationError):
            cloud.live_presentation_plan(self.base,self.base,self.base,base,bad,1,self.base.registry())
        with self.assertRaises(cloud.CloudError):
            cloud.live_presentation_plan(self.base,self.base,self.base,base,dict(prior,uiPresentation={"sha256":"f"*64,"sizeBytes":31}),1,self.base.registry())
        self.repo.write(live.SOURCE,'{"schemaVersion":1,"labels":{"bad":{"en":""}}}')
        invalid=self.repo.commit("invalid labels",self.mods)
        with self.assertRaises(live.PresentationError):
            cloud.live_presentation_plan(self.base,self.base,invalid,base,prior,1,self.base.registry())

    def test_legacy_cannot_retrofit_or_send_optional_fields(self):
        with tempfile.TemporaryDirectory() as d:
            repo=Repo(Path(d))
            base=repo.commit("legacy",[self.mods[0] | {"dependencies":[]}])
            self.assertEqual(cloud.live_presentation_plan(base,base,base,{}, {},None,base.registry()),(None,None,None))
            with self.assertRaises(cloud.CloudError):
                cloud.live_presentation_plan(base,base,base,{},{"uiPresentation":None},None,base.registry())
            repo.write(live.SOURCE,EMPTY.decode())
            head=repo.commit("attempt retrofit label source",[self.mods[0] | {"dependencies":[]}])
            with self.assertRaises(cloud.NeedsOb):
                cloud.live_presentation_plan(base,base,head,{}, {},None,base.registry())

    def test_actual_baseline_identity_uses_pinned_host_and_default_data(self):
        env={"GITHUB_SHA":self.base.commit,"FF_CLOUD_HOST_CONTRACT":self.base.host_contract(),
             "BUILD_ID":"00000000-0000-4000-8000-000000000000","APK_SHA256":self.apk_identity["apkSha256"],
             "APK_CERT_SHA256":CERT,"APK_SIZE_BYTES":str(self.apk_identity["apkSizeBytes"]),
             "RELEASE_VERSION_CODE":"721"}
        with patch.dict(os.environ,env),patch.object(cloud,"ci_identity",return_value=1):
            identity=cloud.baseline_identity(self.root)
        self.assertEqual(identity["livePresentationVersion"],1)
        self.assertEqual(identity["downloadProofVersion"],1)
        self.repo.write(cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE,MARKERS.replace("LIVE_PRESENTATION_VERSION = 1","LIVE_PRESENTATION_VERSION = 2"))
        bad=self.repo.commit("unsupported host capability",self.mods)
        with self.assertRaises(cloud.CloudError):
            cloud.source_live_presentation_version(bad)

    def test_pretty_equivalent_update_reuses_published_data_and_no_rebuild(self):
        self.repo.write(live.SOURCE,'{\n  "schemaVersion":1,\n  "labels":{}\n}')
        head=self.repo.commit("presentation formatting only",self.mods)
        identity,base,prior,env=self.plan(head)
        puts=self.bucket.puts
        original=subprocess.run
        gradle_calls=[]
        def run(args,*a,**k):
            if args[0]=="gradle":
                gradle_calls.append(args)
                return subprocess.CompletedProcess(args,0)
            return original(args,*a,**k)
        with patch.dict(os.environ,env),patch.object(cloud,"job_identity",return_value=identity), \
                patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                patch.object(cloud,"R2",return_value=self.bucket), \
                patch.object(cloud,"inspect_release_module",return_value=cloud.ObservedModule(set(),set(),set(),{},set())), \
                patch.object(cloud,"job_callback") as callback,patch.object(cloud.subprocess,"run",side_effect=run):
            cloud.build_update(self.root)
            self.assertEqual(self.bucket.puts,puts)
            self.assertEqual(callback.call_args.kwargs["ui_presentation"],self.base_presentation)
            del self.bucket.objects[self.base_presentation["sha256"]]
            cloud.build_update(self.root)
            self.assertEqual(self.bucket.puts,puts+1)
            self.assertEqual(callback.call_args.kwargs["ui_presentation"],self.base_presentation)
        self.assertFalse(gradle_calls)

    def test_baseline_identity_and_callback_descriptor_paired(self):
        identity={"id":"synthetic","runId":1,"sha":self.base.commit,"hostContract":self.base.host_contract(),
                  "apkSha256":self.apk_identity["apkSha256"],"apkSizeBytes":self.apk_identity["apkSizeBytes"],"certSha256":CERT,
                  "versionCode":721,"downloadProofVersion":1,"livePresentationVersion":1}
        output=self.objects/"baseline.json"
        with patch.dict(os.environ,{"APK_PATH":str(self.catalog_apk),"FF_CLOUD_HOST_CONTRACT":identity["hostContract"],
                                   "FF_CLOUD_BASELINE_PATH":str(output)}), \
                patch.object(cloud,"baseline_identity",return_value=identity), \
                patch.object(cloud,"R2",return_value=self.bucket), \
                patch.object(cloud,"compile_modules",return_value=self.module_desc):
            cloud.build_baseline(self.root,output)
            document=cloud.load_staged_baseline(self.root,output,expected=identity)
            self.assertEqual(document["uiPresentation"],self.base_presentation)
            result=cloud.cloud_ready_fields(self.root)
            self.assertEqual(result["livePresentationVersion"],1)
            self.assertEqual(result["uiPresentation"],self.base_presentation)
            document["uiPresentation"]=dict(self.base_presentation,sha256="f"*64)
            output.write_text(json.dumps(document))
            with self.assertRaises(cloud.CloudError):
                cloud.load_staged_baseline(self.root,output,expected=identity)
        with patch.object(cloud,"ci_identity",return_value=1),patch.object(cloud,"cloud_request") as request:
            cloud.job_callback("ready",identity,modules=self.module_desc,apk_catalog=self.catalog,
                               download_proof_version=1,live_presentation_version=1,ui_presentation=self.base_presentation)
            self.assertEqual(request.call_args.args[1]["uiPresentation"],self.base_presentation)
            with self.assertRaises(cloud.CloudError):
                cloud.job_callback("ready",identity,modules=self.module_desc,apk_catalog=self.catalog,
                                   download_proof_version=1,live_presentation_version=1)


if __name__=="__main__":
    unittest.main()
