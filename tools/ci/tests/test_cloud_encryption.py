"""Production encrypted CI staging/plan tests with isolated R2 and public vectors.

Gradle is mocked only when generating synthetic DEX/ELF fixtures. No production
key, publication or network calls are used.
"""
import base64
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from test_cloud_release import Repo, IsolatedR2, cloud, make_dex_fixture, module
from test_cloud_native import elf, make_zip, native_entries
from test_cloud_live_presentation import labels
import test_cloud_live_presentation as live_tests
import cloud_encryption as enc

# PUBLIC TEST FIXTURE ONLY. Do not configure this key in production.
MASTER=bytes(range(32))
FIXTURE=base64.b64encode(MASTER).decode("ascii")
MARKER="internal const val CLOUD_ENCRYPTION_VERSION = 1\n"


def sha(value):
    return hashlib.sha256(value).hexdigest()


class EncryptionByteTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)
        self.plain=self.root/"plain"
        self.cipher=self.root/"cipher"
        self.decoded=self.root/"decoded"

    def test_fixed_cross_language_vectors(self):
        block=bytes(range(256))*(enc.CHUNK//256)
        vectors=(
            (b"Guarly v1 test fixture", "2_rITyA6xUNVID3bzrbgaGbB__-oQqXJLye-58jINxE",38,"cb0e0e4486d6c0e93b3e31f217645f5c2c7c8edaf6721fe11913a862c375e63e"),
            (block,"9Mnf2joedAG4Q1VQFtkP__GM5eFa-afvzKfkLb6_FO4",1048592,"36644439ef69eea6e5532eb9dba3875ae759ca675fb4cf6b8ac7a04d98bb8624"),
            (block+b"X","aioeFbIz8K5kRhtQl9MLMNSH2kJInFBpZRv3GEjeucE",1048609,"902a97a72a8d8d065b5a73f5b07ce688129780a94338046618144520fb251569"),
            (2*block,"eLqc0sDTfcLyilsF2d7YK4bluOVO4yh4VhZohuh174g",2097184,"276e5501e8217270775ceee469b5b3b3ff1d298bbf90cadfcc93dd02699e7722"),
        )
        for data,key,length,digest in vectors:
            with self.subTest(size=len(data)):
                self.plain.write_bytes(data)
                derived=base64.urlsafe_b64encode(enc.module_key(MASTER,sha(data))).decode().rstrip("=")
                self.assertEqual(derived,key)
                enc.encrypt_file(self.plain,self.cipher,sha(data),len(data),MASTER)
                self.assertEqual(enc.ciphertext_size(len(data)),length)
                self.assertEqual(self.cipher.stat().st_size,length)
                self.assertEqual(sha(self.cipher.read_bytes()),digest)
                enc.decrypt_file(self.cipher,self.decoded,sha(data),len(data),MASTER)
                self.assertEqual(self.decoded.read_bytes(),data)
                self.cipher.unlink();self.decoded.unlink()

    def test_reject_bad_input_before_cipher_created(self):
        self.plain.write_bytes(b"input does not match descriptor")
        for digest,size in (("0"*64,self.plain.stat().st_size), (sha(self.plain.read_bytes()),0), ("not-sha",1), (sha(self.plain.read_bytes()),2)):
            with self.subTest(digest=digest,size=size),self.assertRaises(enc.EncryptionError):
                enc.encrypt_file(self.plain,self.cipher,digest,size,MASTER)
            self.assertFalse(self.cipher.exists())
        # A preexisting file is neither overwritten nor removed.
        self.cipher.write_bytes(b"keep")
        with self.assertRaises(enc.EncryptionError):
            enc.encrypt_file(self.plain,self.cipher,sha(self.plain.read_bytes()),self.plain.stat().st_size,MASTER)
        self.assertEqual(self.cipher.read_bytes(),b"keep")

    def test_snapshot_then_source_change_cannot_change_ciphertext(self):
        data=b"original data"
        self.plain.write_bytes(data)
        actual_aead=enc._aead
        def alter_source(*args):
            self.plain.write_bytes(b"different data")
            return actual_aead(*args)
        with patch.object(enc,"_aead",side_effect=alter_source):
            enc.encrypt_file(self.plain,self.cipher,sha(data),len(data),MASTER)
        enc.decrypt_file(self.cipher,self.decoded,sha(data),len(data),MASTER)
        self.assertEqual(self.decoded.read_bytes(),data)

    def test_tamper_truncated_wrong_digest_wrong_master_swapped_chunks(self):
        data=bytes(range(256))*(2*enc.CHUNK//256)+b"last"
        self.plain.write_bytes(data)
        enc.encrypt_file(self.plain,self.cipher,sha(data),len(data),MASTER)
        raw=self.cipher.read_bytes(); stride=enc.CHUNK+enc.TAG
        tampered=bytearray(raw);tampered[stride+3]^=1
        for candidate,digest,key in ((bytes(tampered),sha(data),MASTER),(raw[:-1],sha(data),MASTER),
             (raw+b"!",sha(data),MASTER),(raw,"0"*64,MASTER),(raw,sha(data),b"x"*32),
             (raw[stride:2*stride]+raw[:stride]+raw[2*stride:],sha(data),MASTER)):
            with self.subTest(cipher_len=len(candidate),digest=digest),self.assertRaises(enc.EncryptionError):
                self.cipher.write_bytes(candidate)
                enc.decrypt_file(self.cipher,self.decoded,digest,len(data),key)
            self.assertFalse(self.decoded.exists())

    def test_cli_secret_capture_prevents_unfiltered_child_inheritance(self):
        with patch.object(enc,"_CAPTURED_SECRET",None),patch.dict(os.environ,{enc.SECRET:FIXTURE}):
            enc.capture_secret()
            self.assertNotIn(enc.SECRET,os.environ)
            self.assertEqual(enc.master_key(),MASTER)
            # Even subprocesses outside Gradle/AWS (e.g. AAPT2) cannot inherit the secret.
            result=subprocess.run(["python3","-c",f"import os;assert {enc.SECRET!r} not in os.environ"],capture_output=True)
            self.assertEqual(result.returncode,0)

    def test_master_requires_canonical_random_bytes_and_isolated_subprocess_env(self):
        for bad in ("", "abc", "A"*44, FIXTURE[:-1],FIXTURE+"\n", FIXTURE[:-2]+"9="):
            with self.subTest(length=len(bad)),patch.dict(os.environ,{enc.SECRET:bad}),self.assertRaises(enc.EncryptionError) as e:
                enc.master_key()
            if bad:
                self.assertNotIn(bad,str(e.exception))
        with patch.dict(os.environ,{enc.SECRET:FIXTURE}):
            self.assertEqual(enc.master_key(),MASTER)
            self.assertNotIn(enc.SECRET,cloud.gradle_environment())
            self.assertNotIn(enc.SECRET,cloud.aws_environment("fake-access","fake-secret"))


class EncryptedR2Test(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)
        self.src=self.root/"source"; self.src.write_bytes(b"Guarly cloud test")
        self.digest=sha(self.src.read_bytes()); self.size=self.src.stat().st_size
        self.bucket=IsolatedR2()
        self.env=patch.dict(os.environ,{enc.SECRET:FIXTURE});self.env.start();self.addCleanup(self.env.stop)
        self.key=self.digest+".enc1"

    def test_encrypted_stage_and_reuse_leave_legacy_object_untouched(self):
        self.bucket.stage(self.digest,self.size,self.src)
        self.bucket.stage(self.digest,self.size,self.src,encrypted=1,inspect=lambda p:self.assertEqual(p.read_bytes(),self.src.read_bytes()))
        self.assertEqual(set(self.bucket.objects),{self.key,self.digest})
        self.assertNotEqual(self.bucket.objects[self.key],self.src.read_bytes())
        self.assertEqual(self.bucket.objects[self.digest],self.src.read_bytes())
        first=self.bucket.objects[self.key]
        self.assertFalse(self.bucket.stage(self.digest,self.size,encrypted=1))
        self.assertEqual(self.bucket.puts,2)
        self.assertEqual(self.bucket.objects[self.key],first)
        # Same immutable content can recreate the same encrypted representation.
        del self.bucket.objects[self.key]
        with self.assertRaises(cloud.MissingObject):self.bucket.stage(self.digest,self.size,encrypted=1)
        self.bucket.stage(self.digest,self.size,self.src,encrypted=1)
        self.assertEqual(self.bucket.objects[self.key],first)

    def test_wrong_secret_missing_secret_tamper_fails_without_override_or_fallback(self):
        self.bucket.stage(self.digest,self.size,self.src,encrypted=1)
        old=self.bucket.objects[self.key];self.bucket.objects[self.digest]=self.src.read_bytes()
        for secret in ("",base64.b64encode(b"x"*32).decode()):
            with patch.dict(os.environ,{enc.SECRET:secret}),self.assertRaises(enc.EncryptionError):
                self.bucket.stage(self.digest,self.size,encrypted=1)
            self.assertEqual(self.bucket.objects[self.key],old)
        self.bucket.corrupt_readback=True
        with self.assertRaises(enc.EncryptionError): self.bucket.stage(self.digest,self.size,self.src,encrypted=1)
        self.assertEqual(self.bucket.puts,1)
        self.assertEqual(self.bucket.objects[self.key],old)

    def test_encryption_failure_prevents_any_upload(self):
        with self.assertRaises(enc.EncryptionError):self.bucket.stage("0"*64,self.size,self.src,encrypted=1)
        self.assertEqual(self.bucket.puts,0)
        for invalid in (True, False, "1",2,0):
            with self.subTest(invalid=invalid),self.assertRaises(cloud.CloudError):
                self.bucket.stage(self.digest,self.size,self.src,encrypted=invalid)
        self.assertFalse(self.bucket.objects)

    def test_build_native_and_ui_encrypted_and_reuse_preserves_verification(self):
        (self.root/"repo").mkdir();repo=Repo(self.root/"repo")
        mods=[module(deps=["native-features"]),dict(module("native-features",directory="cloud-native"),kind="native-zip",abis=cloud.NATIVE_ABIS,artifact="cloud-native/build/outputs/cloud/native-features.zip")]
        repo.write("cloud-native/src/motor.cpp","void run(){}")
        tree=repo.commit("fixture",mods);registry=tree.registry()
        make_dex_fixture(repo.root/registry["ui-shell"]["artifact"])
        native_path=repo.root/registry["native-features"]["artifact"]
        native_path.parent.mkdir(parents=True);make_zip(native_path,native_entries())
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)):
            result=cloud.compile_modules(repo.root,registry,{},list(registry),self.bucket,encryption_version=1)
        self.assertTrue(all(x["encrypted"]==1 for x in result))
        self.assertEqual(set(self.bucket.objects),{x["sha256"]+".enc1" for x in result})
        # Every reused representation is read back and native ZIP/ELF rechecked.
        with patch.object(cloud.subprocess,"run") as gradle:
            self.assertEqual(result,cloud.compile_modules(repo.root,registry,{x["id"]:x for x in result},[],self.bucket,encryption_version=1))
            gradle.assert_not_called()
        with self.assertRaises(cloud.CloudError):
            cloud.compile_modules(repo.root,registry,{x["id"]:x for x in result},[],self.bucket)
        with patch.dict(os.environ,{enc.SECRET:""}),patch.object(cloud.subprocess,"run") as gradle,self.assertRaises(enc.EncryptionError):
            cloud.compile_modules(repo.root,registry,{},list(registry),self.bucket,encryption_version=1)
        gradle.assert_not_called()


class EncryptionPlanTest(unittest.TestCase):
    def test_host_marker_and_both_manifests_match_immutable_version(self):
        with tempfile.TemporaryDirectory() as directory:
            repo=Repo(Path(directory));mods=[module()]
            old=repo.commit("legacy",mods)
            plain=[cloud.descriptor(old.registry()["ui-shell"],"a"*64,123)]
            repo.write(cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE,MARKER)
            incomplete=repo.commit("marker without implementation",mods)
            with self.assertRaises(cloud.CloudError):cloud.source_encryption_version(incomplete)
            repo.write(cloud.ENCRYPTION_CLIENT_SOURCE,"class CloudEncryption")
            base=repo.commit("new ciphertext host",mods)
            self.assertEqual(cloud.source_encryption_version(base),1)
            encrypted=[dict(plain[0],encrypted=1)]
            self.assertEqual(cloud.source_encryption_version(old),None)
            with self.assertRaises(cloud.NeedsOb):cloud.compare_trees(old,old,base,old.host_contract(),plain,plain)
            repo.write("cloud-ui/src/UI.kt","interface Updated")
            head=repo.commit("compatible cloud-only update",mods)
            _,reuse,build,_=cloud.compare_trees(base,base,head,base.host_contract(),encrypted,encrypted)
            self.assertEqual(build,["ui-shell"]);self.assertFalse(reuse)
            for bad in (plain,[dict(plain[0],encrypted=True)],[dict(plain[0],encrypted=2)],[dict(plain[0],encrypted=None)]):
                for first,second in ((bad,encrypted),(encrypted,bad)):
                    with self.assertRaises(cloud.CloudError):cloud.compare_trees(base,base,head,base.host_contract(),first,second)
            with self.assertRaises(cloud.CloudError):cloud.compare_trees(old,old,old,old.host_contract(),plain,encrypted)

    def test_new_baseline_and_ready_fields_reject_downgrade(self):
        fixture=live_tests.RevisionTest("test_labels_only_real_compare_and_stage_no_gradle_and_one_new_object")
        fixture.setUp()
        try:
            fixture.repo.write(cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE,(fixture.root/cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE).read_text()+MARKER)
            fixture.repo.write(cloud.ENCRYPTION_CLIENT_SOURCE,"class CloudEncryption")
            tree=fixture.repo.commit("encrypted baseline",fixture.mods)
            env={"GITHUB_REPOSITORY":cloud.REPOSITORY,"GITHUB_RUN_ID":"123","GITHUB_SHA":tree.commit,
                 "FF_CLOUD_HOST_CONTRACT":tree.host_contract(),"BUILD_ID":"00000000-0000-4000-8000-000000000001",
                 "RELEASE_VERSION_CODE":"721","APK_SHA256":fixture.apk_identity["apkSha256"],
                 "APK_CERT_SHA256":fixture.apk_identity["certSha256"],"APK_SIZE_BYTES":str(fixture.apk_identity["apkSizeBytes"]),
                 "APK_PATH":str(fixture.catalog_apk),enc.SECRET:FIXTURE}
            target=fixture.objects/"baseline.json";env["FF_CLOUD_BASELINE_PATH"]=str(target)
            registry=tree.registry()
            for ident,item in registry.items():
                dst=fixture.root/item["artifact"]
                dst.parent.mkdir(parents=True,exist_ok=True)
                dst.write_bytes((fixture.objects/(ident+".raw")).read_bytes())
            original=subprocess.run; gradle_calls=[]
            def run(args,*a,**k):
                if args[0]=="gradle":gradle_calls.append(args);return subprocess.CompletedProcess(args,0)
                return original(args,*a,**k)
            with patch.dict(os.environ,env), patch.object(cloud,"R2",return_value=fixture.bucket),\
                 patch.object(cloud,"inspect_release_module",return_value=cloud.ObservedModule(set(),set(),set(),{},set())),\
                 patch.object(cloud,"inspect_verified_apk"),patch.object(cloud.subprocess,"run",side_effect=run):
                cloud.build_baseline(fixture.root,target)
                self.assertEqual(len(gradle_calls),1)
                document=cloud.load_staged_baseline(fixture.root,target)
                self.assertEqual(document["moduleEncryptionVersion"],1)
                result=cloud.cloud_ready_fields(fixture.root)
                self.assertNotIn("moduleEncryptionVersion",result)
                self.assertTrue(all(m["encrypted"]==1 for m in result["cloudModules"]))
                self.assertTrue(all(m["sha256"]+".enc1" in fixture.bucket.objects for m in result["cloudModules"]))
                self.assertEqual(result["apkCatalog"],fixture.catalog)
                self.assertEqual(result["uiPresentation"],fixture.base_presentation)
                import json
                del document["modules"][0]["encrypted"]
                target.write_text(json.dumps(document))
                with self.assertRaises(cloud.CloudError):cloud.cloud_ready_fields(fixture.root)
                # No staging or Gradle with incomplete key provisioning.
                gradle_calls.clear();puts=fixture.bucket.puts
                with patch.dict(os.environ,{enc.SECRET:""}),self.assertRaises(enc.EncryptionError):
                    cloud.build_baseline(fixture.root,target)
                self.assertFalse(gradle_calls);self.assertEqual(fixture.bucket.puts,puts)
        finally:
            fixture.doCleanups()

    def test_labels_only_encrypted_ob_reuses_modules_and_plain_metadata(self):
        # Reuse existing genuine CI orchestration fixture with encrypted modules.
        fixture=live_tests.RevisionTest("test_labels_only_real_compare_and_stage_no_gradle_and_one_new_object")
        fixture.setUp()
        try:
            with patch.dict(os.environ,{enc.SECRET:FIXTURE}):
                fixture.repo.write(cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE,(fixture.root/cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE).read_text()+MARKER)
                fixture.repo.write(cloud.ENCRYPTION_CLIENT_SOURCE,"class CloudEncryption")
                fixture.base=fixture.repo.commit("encrypted baseline",fixture.mods)
                for item in fixture.module_desc:
                    raw=fixture.objects/(item["id"]+".artifact")
                    fixture.bucket.stage(item["sha256"],item["sizeBytes"],raw,encrypted=1)
                    del fixture.bucket.objects[item["sha256"]]
                    item["encrypted"]=1
                fixture.repo.write(cloud.presentation.SOURCE,labels("Novo início"))
                head=fixture.repo.commit("encrypted labels only",fixture.mods)
                ident,base,prior,env=fixture.plan(head)
                puts=fixture.bucket.puts;original=subprocess.run
                gradle_calls=[]
                def run(args,*a,**k):
                    if args[0]=="gradle":gradle_calls.append(args);return subprocess.CompletedProcess(args,0)
                    return original(args,*a,**k)
                with patch.dict(os.environ,env),patch.object(cloud,"job_identity",return_value=ident), \
                     patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                     patch.object(cloud,"R2",return_value=fixture.bucket), \
                     patch.object(cloud,"inspect_release_module",return_value=cloud.ObservedModule(set(),set(),set(),{},set())), \
                     patch.object(cloud,"job_callback") as callback,patch.object(cloud.subprocess,"run",side_effect=run):
                    cloud.build_update(fixture.root)
                self.assertFalse(gradle_calls)
                self.assertEqual(puts+1,fixture.bucket.puts)
                self.assertEqual(callback.call_args.kwargs["modules"],fixture.module_desc)
                self.assertEqual(callback.call_args.kwargs["ui_presentation"],cloud.presentation.descriptor(cloud.presentation.source_bytes(head)))
                self.assertIn(fixture.catalog["sha256"],fixture.bucket.objects)
                self.assertIn(callback.call_args.kwargs["ui_presentation"]["sha256"],fixture.bucket.objects)
        finally:
            fixture.doCleanups()


if __name__=="__main__":unittest.main()
