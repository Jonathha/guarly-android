"""Local differential update tests. No network, production credentials or publication.
Native orchestration fixtures mock compilation/inspection; the ELF parser is additionally
exercised with a real compiler-built shared object. Actual Android/Rust APK verification
requires the integration build, and is not claimed by these unit tests.
"""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch, Mock
import zipfile

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud
import native_release as native
from test_cloud_release import Repo, module

PROJECT_ROOT=Path(__file__).resolve().parents[3]


class LocalRepo(Repo):
    def __init__(self,root):
        super().__init__(root)
        self.write(native.REGISTRY,json.dumps(native.EXPECTED_REGISTRY))
        self.write("app/src/main/rust/key_ui/src/ui.rs","mod layout;")
        self.write("app/src/main/rust/key_ui/src/ui/layout.rs","fn layout() {}")
        for path in native.HOST_PATHS:
            self.write(path,"// ABI")
        self.write("app/src/main/rust/key_ui/src/bridge.rs","// JNI")
        self.write("app/src/main/rust/key_ui/Cargo.lock","locked dependencies")
        for id,path in native.FONT_PATHS.items():
            destination=root/path
            destination.parent.mkdir(parents=True,exist_ok=True)
            shutil.copyfile(PROJECT_ROOT/path,destination)
        destination=root/native.STARTUP_PATH
        destination.parent.mkdir(parents=True,exist_ok=True)
        shutil.copyfile(PROJECT_ROOT/native.STARTUP_PATH,destination)
        self.write(native.SIGNALS_PATH,json.dumps({"schema":1,"rootArtifacts":list(native.ROOT_BASELINE)}))


def baseline_for(tree):
    # Deliberately models signed inventory, not executable native bytes.
    result=[]
    for abi in native.ABIS:
        sha=hashlib.sha256(("fake compiled "+abi).encode()).hexdigest()
        result.append(native.descriptor(native.KEY_UI_ID,abi,sha,sha,123))
    for id in sorted(native.FONTS):
        data=native.tree_font(tree,id)
        sha=hashlib.sha256(data).hexdigest()
        result.append(native.descriptor(id,"any",sha,sha,len(data)))
    for id in (native.STARTUP_ID,native.SIGNALS_ID):
        if (id,"any") in native.registered_slots(tree):
            data=native.tree_data(tree,id)
            sha=hashlib.sha256(data).hexdigest()
            result.append(native.descriptor(id,"any",sha,sha,len(data)))
    return sorted(result,key=lambda item:(item["id"],item["abi"]))


class NativeContractTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.repo=LocalRepo(Path(self.temp.name))
        self.base=self.repo.commit("baseline",[module()])
        self.inventory=baseline_for(self.base)

    def commit(self,message):
        return self.repo.commit(message,[module()])

    def test_registry_v2_exact_and_only_narrow_visual_paths(self):
        self.assertTrue(native.enabled(self.base))
        self.repo.write("app/src/main/rust/key_ui/src/ui/layout.rs","fn layout2() {}")
        head=self.commit("visual patch")
        self.assertEqual(head.host_contract(),self.base.host_contract())
        self.assertNotEqual(native.source_fingerprints(head),native.source_fingerprints(self.base))
        self.assertEqual(cloud.source_fingerprints(head,head.registry()),
                         cloud.source_fingerprints(self.base,self.base.registry()))
        for path in [*native.HOST_PATHS,"app/src/main/rust/key_ui/src/bridge.rs","app/src/main/rust/key_ui/Cargo.lock",
                     "app/src/main/cpp/integrity_guard.cpp","app/src/main/AndroidManifest.xml",
                     "app/src/main/jniLibs/arm64-v8a/libzycore.so","keys/signing/a",
                     "app/build.gradle.kts"]:
            with self.subTest(path=path):
                self.repo.write(path,"changed")
                head=self.commit(path)
                self.assertNotEqual(head.host_contract(),self.base.host_contract())
                self.repo.git("reset","--hard",self.base.commit)
        new=json.loads((self.repo.root/native.REGISTRY).read_text())
        new["slots"][0]["sourcePaths"]=["app/src/main/"]
        self.repo.write(native.REGISTRY,json.dumps(new))
        head=self.commit("unsupported registry")
        self.assertNotEqual(head.host_contract(),self.base.host_contract())
        with self.assertRaises(native.NativePatchError):
            native.enabled(head)

    def test_shared_font_does_not_change_host_but_invalidate_cloud_ui(self):
        path=self.repo.root/native.FONT_PATHS["update-body-font"]
        path.write_bytes((PROJECT_ROOT/"app/src/main/res/font/chakra_petch_regular.ttf").read_bytes())
        head=self.commit("font patch")
        self.assertEqual(head.host_contract(),self.base.host_contract())
        self.assertNotEqual(cloud.source_fingerprints(head,head.registry()),cloud.source_fingerprints(self.base,self.base.registry()))
        native_before=native.source_fingerprints(self.base)
        native_after=native.source_fingerprints(head)
        self.assertNotEqual(native_before["update-body-font"],native_after["update-body-font"])
        self.assertEqual(native_before[native.KEY_UI_ID],native_after[native.KEY_UI_ID])

    def test_inventory_rejects_new_slot_duplicate_hash_anchor_bad_size_or_baseline_flag(self):
        self.assertEqual(len(native.validate_inventory(self.inventory)),8)
        for change in (
            lambda v:v.pop(),
            lambda v:v.append(v[0].copy()),
            lambda v:v[0].__setitem__("id","integrity-guard"),
            lambda v:v[0].__setitem__("abi","mips"),
            lambda v:v[0].__setitem__("kind","native-so"),
            lambda v:v[0].__setitem__("baseSha256","a"*64),
            lambda v:v[0].__setitem__("sizeBytes",0),
            lambda v:v[0].__setitem__("extra","forbidden"),
        ):
            with self.subTest(change=change):
                v=[item.copy() for item in self.inventory];change(v)
                with self.assertRaises(native.NativePatchError):
                    native.validate_inventory(v)
        duplicated=[item.copy() for item in self.inventory]
        duplicated[1]["sha256"]=duplicated[1]["baseSha256"]=duplicated[0]["sha256"]
        with self.assertRaises(native.NativePatchError):
            native.validate_inventory(duplicated)
        duplicate_data=[item.copy() for item in self.inventory]
        startup=next(i for i in duplicate_data if i["id"]==native.STARTUP_ID)
        font=next(i for i in duplicate_data if i["id"]=="update-body-font")
        font.update(baseSha256=startup["sha256"],sha256=startup["sha256"],sizeBytes=startup["sizeBytes"])
        for candidate in (duplicate_data,list(reversed(duplicate_data))):
            with self.assertRaises(native.NativePatchError): native.validate_inventory(candidate)
        baseline=native.validate_inventory(self.inventory)
        v=[item.copy() for item in self.inventory];v[0]["sizeBytes"]+=3
        with self.assertRaises(native.NativePatchError):
            native.validate_inventory(v,baseline)

    def test_unchanged_base_no_compilation_or_r2_and_font_only_stages_one(self):
        bucket=Mock()
        apk_provider=Mock(side_effect=AssertionError("font-only must not download APK"))
        self.repo.write("README.md","docs")
        same=self.commit("docs only")
        with patch.object(native,"run_native_build",side_effect=AssertionError("no compile")):
            r=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,self.base,same,bucket,apk_provider)
        self.assertEqual(r,self.inventory)
        bucket.stage.assert_not_called()
        path=self.repo.root/native.FONT_PATHS["update-body-font"]
        path.write_bytes((PROJECT_ROOT/"app/src/main/res/font/chakra_petch_regular.ttf").read_bytes())
        changed=self.commit("new body font")
        with patch.object(native,"run_native_build",side_effect=AssertionError("no native compile")):
            r=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,same,changed,bucket,apk_provider)
        self.assertEqual(bucket.stage.call_count,1)
        apk_provider.assert_not_called()
        result=native.validate_inventory(r,native.validate_inventory(self.inventory))
        data=path.read_bytes();self.assertEqual(result["update-body-font","any"]["sha256"],hashlib.sha256(data).hexdigest())
        # Restore the OB's original font. No stored baseline artifact exists in R2.
        self.repo.git("checkout",self.base.commit,"--",native.FONT_PATHS["update-body-font"])
        reverted=self.commit("reversion")
        bucket.reset_mock()
        r=native.compile_inventory(self.repo.root,self.inventory,r,self.base,changed,reverted,bucket,apk_provider)
        self.assertEqual(r,self.inventory)
        bucket.stage.assert_not_called()

    def test_missing_reused_local_patch_recovers_only_identical_bytes(self):
        path=self.repo.root/native.FONT_PATHS["update-body-font"]
        path.write_bytes((PROJECT_ROOT/"app/src/main/res/font/chakra_petch_regular.ttf").read_bytes())
        changed=self.commit("font update")
        bucket=Mock()
        never=Mock(side_effect=AssertionError("unexpected APK retrieve"))
        prior=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,self.base,changed,bucket,never)
        bucket.reset_mock()
        bucket.stage.side_effect=[cloud.MissingObject("gone"),True]
        result=native.compile_inventory(self.repo.root,self.inventory,prior,self.base,changed,changed,bucket,never)
        self.assertEqual(result,prior)
        self.assertEqual(bucket.stage.call_count,2)
        forged=[item.copy() for item in prior]
        modified=next(item for item in forged if item["id"]=="update-body-font")
        modified["sha256"]="f"*64
        bucket.reset_mock();bucket.stage.side_effect=cloud.MissingObject("gone")
        with self.assertRaises(native.NativePatchError):
            native.compile_inventory(self.repo.root,self.inventory,forged,self.base,changed,changed,bucket,never)
        self.assertEqual(bucket.stage.call_count,1)

    def test_native_visual_build_changed_abis_and_preserves_font_inventory(self):
        self.repo.write("app/src/main/rust/key_ui/src/ui/layout.rs","fn new_layout() {}")
        changed=self.commit("native visual update")
        bucket=Mock()
        actual=native.validate_inventory(self.inventory)
        contracts={abi:{"needed":["libc.so"],"soname":["libkey_ui.so"],"exports":sorted(native.REQUIRED_SYMBOLS)} for abi in native.ABIS}
        paths={}
        for abi in native.ABIS:
            p=self.repo.root/abi/"libkey_ui.so"
            p.parent.mkdir()
            p.write_bytes(("updated native fixture "+abi).encode()*4);paths[abi]=p
        provider=Mock(return_value=(self.repo.root/"base.apk","a"*64))
        with patch.object(native,"run_native_build") as run, patch.object(native,"extract_baseline",return_value=(actual,contracts)), \
             patch.object(native,"candidate_artifact",side_effect=lambda root,abi:paths[abi]), \
             patch.object(native,"elf_contract",side_effect=lambda path,abi:contracts[abi]):
            result=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,self.base,changed,bucket,provider)
        self.assertEqual(run.call_count,1)
        self.assertEqual(run.call_args[0][1],"gradle")
        self.assertEqual(bucket.stage.call_count,4)
        entries=native.validate_inventory(result,actual)
        for abi in native.ABIS:
            self.assertEqual(entries[native.KEY_UI_ID,abi]["sha256"],native.digest_file(paths[abi]))
        for id in [*native.FONTS,native.STARTUP_ID,native.SIGNALS_ID]:
            self.assertEqual(entries[id,"any"],actual[id,"any"])

    def test_startup_data_patch_does_not_change_host_or_cloud_module(self):
        path=self.repo.root/native.STARTUP_PATH
        old=path.read_bytes();data=json.loads(old);data["accessCardRadiusDp"]=20
        path.write_text(json.dumps(data,separators=(",",":")))
        changed=self.commit("startup presentation only")
        self.assertEqual(changed.host_contract(),self.base.host_contract())
        self.assertEqual(cloud.source_fingerprints(changed,changed.registry()),cloud.source_fingerprints(self.base,self.base.registry()))
        before,after=map(native.source_fingerprints,(self.base,changed))
        self.assertEqual([i for i in before if before[i]!=after[i]],[native.STARTUP_ID])
        calls=[]
        def stage(sha,size,artifact=None,**kwargs):
            if artifact is not None:
                self.assertEqual(artifact.read_bytes(),path.read_bytes())
                calls.append((sha,size))
        bucket=Mock();bucket.stage.side_effect=stage
        never=Mock(side_effect=AssertionError("data-only update must not retrieve APK"))
        with patch.object(native,"run_native_build",side_effect=AssertionError("data-only must not compile native")):
            result=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,self.base,changed,bucket,never)
        patch_item=next(i for i in result if i["id"]==native.STARTUP_ID)
        self.assertEqual(calls,[(hashlib.sha256(path.read_bytes()).hexdigest(),path.stat().st_size)])
        self.assertEqual(patch_item["sha256"],calls[0][0]);self.assertNotEqual(patch_item["sha256"],patch_item["baseSha256"])
        self.assertEqual([i for i in result if i["id"]!=native.STARTUP_ID],[i for i in self.inventory if i["id"]!=native.STARTUP_ID])
        never.assert_not_called()
        # Known missing object is repairable by exact pinned data; no second APK.
        bucket.reset_mock();bucket.stage.side_effect=[cloud.MissingObject("missing"),True]
        self.assertEqual(native.compile_inventory(self.repo.root,self.inventory,result,self.base,changed,changed,bucket,never),result)
        self.assertEqual(bucket.stage.call_count,2)
        # Reverting to embedded identity needs no object download/upload.
        path.write_bytes(old);revert=self.commit("return installed asset")
        bucket.reset_mock();bucket.stage.side_effect=None
        self.assertEqual(native.compile_inventory(self.repo.root,self.inventory,result,self.base,changed,revert,bucket,never),self.inventory)
        bucket.stage.assert_not_called()

    def test_startup_schema_change_requires_bootstrap_even_with_same_registry(self):
        path=self.repo.root/native.STARTUP_PATH
        current=json.loads(path.read_text())
        legacy={k:v for k,v in current.items() if k in native.STARTUP_RANGES}
        legacy["schema"]=1
        path.write_text(json.dumps(legacy))
        older=self.commit("schema one installed")
        old_inventory=baseline_for(older)
        path.write_text(json.dumps(current))
        newer=self.commit("schema two candidate")
        with self.assertRaisesRegex(native.NativePatchError,"Presentation schema differs"):
            native.compile_inventory(self.repo.root,old_inventory,old_inventory,older,older,newer,Mock(),Mock())

    def test_previous_six_slot_registry_is_explicit_not_incomplete_new_inventory(self):
        self.repo.write(native.REGISTRY,json.dumps(native.LEGACY_REGISTRY))
        old=self.commit("previous six-slot registry")
        inventory=baseline_for(old)
        self.assertEqual(native.registered_slots(old),native.LEGACY_SLOTS)
        self.assertEqual(len(native.validate_inventory(inventory,expected_slots=native.LEGACY_SLOTS)),6)
        with self.assertRaises(native.NativePatchError): native.validate_inventory(inventory,expected_slots=native.SLOTS)
        with self.assertRaises(native.NativePatchError): native.validate_inventory(self.inventory,expected_slots=native.LEGACY_SLOTS)
        self.repo.write(native.STARTUP_PATH,"changed legacy host asset")
        altered=self.commit("asset outside previous registry")
        self.assertNotEqual(old.host_contract(),altered.host_contract())
        with self.assertRaises(native.NativePatchError):
            native.compile_inventory(self.repo.root,inventory,inventory,old,old,self.base,Mock(),Mock())
        self.assertNotEqual(old.host_contract(),self.base.host_contract())

    def test_previous_seven_slot_registry_hashes_signal_asset_as_host(self):
        self.repo.write(native.REGISTRY,json.dumps(native.STARTUP_REGISTRY))
        old=self.commit("previous seven slot registry")
        inventory=baseline_for(old)
        self.assertEqual(native.registered_slots(old),native.STARTUP_SLOTS)
        self.assertEqual(len(native.validate_inventory(inventory,expected_slots=native.STARTUP_SLOTS)),7)
        self.assertTrue(native.startup_registered(old))
        self.assertFalse(native.signals_registered(old))
        self.repo.write(native.SIGNALS_PATH,json.dumps({"schema":1,"rootArtifacts":["/sbin/su"]}))
        changed=self.commit("legacy host signal asset")
        self.assertNotEqual(old.host_contract(),changed.host_contract())
        self.assertNotEqual(old.host_contract(),self.base.host_contract())
        with self.assertRaises(native.NativePatchError):
            native.compile_inventory(self.repo.root,inventory,inventory,old,old,self.base,Mock(),Mock())

    def test_integrity_marker_patch_only_stages_one_data_object_and_checks_readback(self):
        path=self.repo.root/native.SIGNALS_PATH
        original=path.read_bytes()
        data=json.loads(original);data["rootArtifacts"].append("/data/adb/new-marker")
        path.write_text(json.dumps(data))
        changed=self.commit("signed marker update")
        self.assertEqual(changed.host_contract(),self.base.host_contract())
        self.assertEqual(cloud.source_fingerprints(changed,changed.registry()),cloud.source_fingerprints(self.base,self.base.registry()))
        before,after=map(native.source_fingerprints,(self.base,changed))
        self.assertEqual([i for i in before if before[i]!=after[i]],[native.SIGNALS_ID])
        seen=[]
        def stage(sha,size,artifact=None,**kwargs):
            checked_file=artifact or path
            kwargs["inspect"](checked_file)
            seen.append((sha,size))
            self.assertEqual(checked_file.read_bytes(),path.read_bytes())
        bucket=Mock();bucket.stage.side_effect=stage
        never=Mock(side_effect=AssertionError("marker-only cannot retrieve APK"))
        with patch.object(native,"run_native_build",side_effect=AssertionError("marker-only cannot build native")):
            result=native.compile_inventory(self.repo.root,self.inventory,self.inventory,self.base,self.base,changed,bucket,never)
        self.assertEqual(len(seen),1)
        patch_item=next(i for i in result if i["id"]==native.SIGNALS_ID)
        self.assertEqual(patch_item["sha256"],hashlib.sha256(path.read_bytes()).hexdigest())
        self.assertEqual([i for i in result if i["id"]!=native.SIGNALS_ID],[i for i in self.inventory if i["id"]!=native.SIGNALS_ID])
        never.assert_not_called()
        bucket.reset_mock()
        self.assertEqual(native.compile_inventory(self.repo.root,self.inventory,result,self.base,changed,changed,bucket,never),result)
        self.assertEqual(bucket.stage.call_count,1)
        bucket.reset_mock();bucket.stage.side_effect=[cloud.MissingObject("gone"),True]
        self.assertEqual(native.compile_inventory(self.repo.root,self.inventory,result,self.base,changed,changed,bucket,never),result)
        self.assertEqual(bucket.stage.call_count,2)
        path.write_bytes(original);reverted=self.commit("revert markers")
        bucket.reset_mock();bucket.stage.side_effect=None
        self.assertEqual(native.compile_inventory(self.repo.root,self.inventory,result,self.base,changed,reverted,bucket,never),self.inventory)
        bucket.stage.assert_not_called()

    def test_integrity_signals_baseline_exact_apk_bytes_no_omission(self):
        apk=self.repo.root/"marker-fixture.apk"
        fonts={id:"res/"+name for id,name in native.FONTS.items()}
        expected=native.tree_data(self.base,native.SIGNALS_ID)
        def package(data,path=native.SIGNALS_ENTRY,duplicate=False):
            with zipfile.ZipFile(apk,"w") as archive:
                for abi in native.ABIS: archive.writestr(f"lib/{abi}/{native.KEY_UI_LIBRARY}",b"fixture ELF")
                for id,name in fonts.items(): archive.writestr(name,native.tree_font(self.base,id))
                archive.writestr(native.STARTUP_ENTRY,native.tree_data(self.base,native.STARTUP_ID))
                archive.writestr(path,data)
                if duplicate:
                    import warnings
                    with warnings.catch_warnings():
                        warnings.simplefilter("ignore",UserWarning);archive.writestr(path,data)
        with patch.object(native,"font_resource_entries",return_value=fonts),patch.object(native,"elf_contract",return_value={}):
            package(expected)
            got=native.baseline_inventory(apk,native.digest_file(apk),self.base)
            self.assertEqual(next(i for i in got if i["id"]==native.SIGNALS_ID),next(i for i in self.inventory if i["id"]==native.SIGNALS_ID))
            for data,path,dup in [(expected+b" ",native.SIGNALS_ENTRY,False),(expected,native.SIGNALS_ENTRY+".bak",False),
                                  (expected,native.SIGNALS_ENTRY,True),(b'{"schema":1,"rootArtifacts":[]}',native.SIGNALS_ENTRY,False)]:
                package(data,path,dup)
                with self.assertRaises(native.NativePatchError):
                    native.baseline_inventory(apk,native.digest_file(apk),self.base)

    def test_startup_baseline_extracts_exact_packaged_asset_bytes(self):
        apk=self.repo.root/"fixture.apk"
        entries={id:"res/"+name for id,name in native.FONTS.items()}
        expected=native.tree_data(self.base,native.STARTUP_ID)
        def package(data,duplicate=False,wrong_path=False):
            with zipfile.ZipFile(apk,"w") as archive:
                for abi in native.ABIS: archive.writestr(f"lib/{abi}/{native.KEY_UI_LIBRARY}",b"fixture ELF")
                for id,name in entries.items(): archive.writestr(name,native.tree_font(self.base,id))
                archive.writestr(native.SIGNALS_ENTRY,native.tree_data(self.base,native.SIGNALS_ID))
                archive.writestr(native.STARTUP_ENTRY+('.bak' if wrong_path else ''),data)
                if duplicate:
                    import warnings
                    with warnings.catch_warnings():
                        warnings.simplefilter("ignore",UserWarning);archive.writestr(native.STARTUP_ENTRY,data)
        # Stub only unrelated four ELF contracts / AAPT lookup; bytes come from ZIP.
        with patch.object(native,"font_resource_entries",return_value=entries),patch.object(native,"elf_contract",return_value={}):
            package(expected)
            got=native.baseline_inventory(apk,native.digest_file(apk),self.base)
            self.assertEqual(next(i for i in got if i["id"]==native.STARTUP_ID),next(i for i in self.inventory if i["id"]==native.STARTUP_ID))
            for data,dup,wrong in [(expected+b" ",False,False),(expected,True,False),(expected,False,True),(b"{}",False,False)]:
                package(data,dup,wrong)
                with self.assertRaises(native.NativePatchError): native.baseline_inventory(apk,native.digest_file(apk),self.base)

    def test_local_baseline_metadata_legacy_unchanged(self):
        expected={"id":"baseline","sha":self.base.commit}
        module_desc=[cloud.descriptor(m,"a"*64,123) for m in self.base.registry().values()]
        path=self.repo.root/"baseline.json"
        path.write_text(json.dumps(dict(expected,modules=module_desc,localPatches=self.inventory)))
        document=cloud.load_staged_baseline(self.repo.root,path,expected=expected)
        self.assertEqual(document["localPatches"],self.inventory)
        path.write_text(json.dumps(dict(expected,modules=module_desc)))
        with self.assertRaises(cloud.CloudError):
            cloud.load_staged_baseline(self.repo.root,path,expected=expected)


class LocalArtifactTest(unittest.TestCase):
    def test_startup_presentation_strict_parser_and_ranges(self):
        source=(PROJECT_ROOT/native.STARTUP_PATH).read_bytes()
        values=native.verify_startup(source)
        self.assertEqual(set(values),set(native.STARTUP_V2_RANGES))
        # Boundary values and arbitrary property order are legal.
        for version,ranges in ((1,native.STARTUP_RANGES),(2,native.STARTUP_V2_RANGES)):
            for bound in (0,1):
                data={k:v[bound] for k,v in ranges.items()}
                data["schema"]=version
                self.assertEqual(native.verify_startup(json.dumps(data,sort_keys=True).encode()),data)
        for payload in (source+b"x",source.replace(b'"schema": 2',b'"schema": 01'),source.replace(b'"schema": 2',b'"schema": 1.0'),source.replace(b'"schema": 2',b'"schema": 1e0'),source.replace(b'"schema": 2',b'"schema": true'),source.replace(b'"schema": 2',b'"schema": -1'),source.replace(b'"schema": 2',b'"schema": "1"'),source.replace(b'"schema": 2',b'"schema": 1,"schema":1'),source.replace(b'"schema"',b'"\\u0073chema"'),source.replace(b'"schema": 2,',b''),source.replace(b'"schema": 2',b'"schema": 1,"networkDelay":1'),source.rstrip()[:-1]+b',}',source+b' '*8192,source.replace(b'{',b'{//comment',1),b'\xef\xbb\xbf'+source):
            with self.subTest(payload=payload[:80]),self.assertRaises(native.NativePatchError): native.verify_startup(payload)
        for field,(low,high) in native.STARTUP_V2_RANGES.items():
            for invalid in (low-1,high+1):
                data=dict(values);data[field]=invalid
                with self.subTest(field=field,invalid=invalid),self.assertRaises(native.NativePatchError): native.verify_startup(json.dumps(data).encode())

    def test_access_presentation_versions_are_exact(self):
        source=json.loads((PROJECT_ROOT/native.STARTUP_PATH).read_bytes())
        legacy={k:v for k,v in source.items() if k in native.STARTUP_RANGES}
        legacy["schema"]=1
        self.assertEqual(native.verify_startup(json.dumps(legacy).encode()),legacy)
        for candidate in (dict(source,schema=1),dict(legacy,schema=2),
                          dict(source,accessButtonHeightDp=47),dict(source,accessCompactCardHeightDp=71),
                          dict(source,accessSelectionMs=301),dict(source,checkoutUrl=1)):
            with self.subTest(candidate=candidate),self.assertRaises(native.NativePatchError):
                native.verify_startup(json.dumps(candidate).encode())

    def test_integrity_signals_parser_exact_grammar_paths_and_size(self):
        accepted={"schema":1,"rootArtifacts":list(native.ROOT_BASELINE)}
        native.verify_signals((PROJECT_ROOT/native.SIGNALS_PATH).read_bytes()) # actual current registered data
        self.assertEqual(native.verify_signals(json.dumps(accepted).encode()),accepted)
        self.assertEqual(native.verify_signals(b'{"rootArtifacts":["/data/adb/.new"],"schema":1}'),{"schema":1,"rootArtifacts":["/data/adb/.new"]})
        for bad in (
            b'{"schema":1,"rootArtifacts":[]}', b'{"schema":1,"schema":1,"rootArtifacts":["/sbin/su"]}',
            b'{"schema":1.0,"rootArtifacts":["/sbin/su"]}', b'{"schema":true,"rootArtifacts":["/sbin/su"]}',
            b'{"schema":1,"rootArtifacts":["/sbin/su",]}', b'{"schema":1,"rootArtifacts":["/sbin/su"],"other":1}',
            b'{"schema":1,"rootArtifacts":["\\u002fsbin/su"]}', b'{"schema":1,"rootArtifacts":["/sbin/su"]}\x0b',
            json.dumps({"schema":1,"rootArtifacts":["/sbin/su"]*2}).encode(),
            json.dumps({"schema":1,"rootArtifacts":[f"/sbin/m{i}" for i in range(65)]}).encode(),
            json.dumps(accepted).encode()+b" "*8192,
        ):
            with self.subTest(payload=bad[:100]),self.assertRaises(native.NativePatchError): native.verify_signals(bad)
        for path in ("/", "/sdcard/file", "/system/bin/", "/system/bin/../su", "/system/bin/./su",
                     "/system/bin//su","/system/bin/space x","/sbin/a/b/c/d/e/f/g/h","/sbin/"+"a"*193,"/system/bin/č"):
            with self.subTest(path=path),self.assertRaises(native.NativePatchError):
                native.verify_signals(json.dumps({"schema":1,"rootArtifacts":[path]},ensure_ascii=False).encode())
        self.assertEqual(set(native.verify_signals(json.dumps({"schema":1,"rootArtifacts":[f"/sbin/m{i}" for i in range(64)]}).encode())["rootArtifacts"]),
                         {f"/sbin/m{i}" for i in range(64)})

    def test_fonts_real_resources_and_malformed_table_rejected(self):
        for source in native.FONT_PATHS.values():
            data=(PROJECT_ROOT/source).read_bytes()
            native.verify_font(data)
            for malformed in (b"garbage",b"\x00\x01\x00\x00"+b"\xff"*8,data[:64]):
                with self.assertRaises(native.NativePatchError):
                    native.verify_font(malformed)

    def test_resource_table_exact_name_resolution_not_path_guess(self):
        dump="""    resource 0x7f080004 com.example:font/oxanium_bold
      () (file) res/aB.ttf type=FONT
    resource 0x7f080005 font/chakra_petch_semibold
      () (file) res/cD.ttf type=FONT
    resource 0x7f080006 font/other
      () (file) res/unrelated.ttf
"""
        with patch.object(native.subprocess,"check_output",return_value=dump):
            self.assertEqual(native.font_resource_entries("test.apk",reader="aapt2"),
                             {"update-body-font":"res/cD.ttf","update-heading-font":"res/aB.ttf"})
        with patch.object(native.subprocess,"check_output",return_value=dump.replace("font/oxanium_bold","font/wrong")):
            with self.assertRaises(native.NativePatchError):
                native.font_resource_entries("test.apk",reader="aapt2")

    @unittest.skipUnless(shutil.which("gcc") and shutil.which("readelf"),"host C compiler and readelf required")
    def test_real_compiled_elf_checks_android_api_symbols_and_architecture(self):
        # A Linux host ELF can share the machine and JNI names. Reject it;
        # the real Android fixtures below require the NDK used by release.
        with tempfile.TemporaryDirectory() as td:
            p=Path(td)
            text="#include <stdio.h>\n"+ "\n".join(f'__attribute__((visibility("default"))) int {name}(void) {{ puts("key");return 1; }}' for name in native.REQUIRED_SYMBOLS)
            source=p/"fixture.c";source.write_text(text)
            artifact=p/"libkey_ui.so"
            flags=["-fPIC","-shared","-Wl,-z,max-page-size=16384","-Wl,-soname,libkey_ui.so"]
            subprocess.run(["gcc",*flags,str(source),"-o",str(artifact)],check=True)
            with self.assertRaises(native.NativePatchError):
                native.elf_contract(artifact,"x86_64")
            sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or "/nonexistent")
            ndk=sdk/"ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
            clang=ndk/"x86_64-linux-android24-clang"
            if not clang.is_file():
                return # CI always installs this NDK; host-only test confirms rejection.
            subprocess.run([str(clang),*flags,str(source),"-o",str(artifact)],check=True)
            contract=native.elf_contract(artifact,"x86_64")
            self.assertEqual(contract["exports"],sorted(native.REQUIRED_SYMBOLS))
            with self.assertRaises(native.NativePatchError):
                native.elf_contract(artifact,"arm64-v8a")
            newer=ndk/"x86_64-linux-android26-clang"
            subprocess.run([str(newer),*flags,str(source),"-o",str(artifact)],check=True)
            with self.assertRaisesRegex(native.NativePatchError,"API 24"):
                native.elf_contract(artifact,"x86_64")
            source.write_text(text.replace(next(iter(native.REQUIRED_SYMBOLS)),"missing_symbol"))
            subprocess.run([str(clang),*flags,str(source),"-o",str(artifact)],check=True)
            with self.assertRaises(native.NativePatchError):
                native.elf_contract(artifact,"x86_64")


if __name__=="__main__":
    unittest.main()
