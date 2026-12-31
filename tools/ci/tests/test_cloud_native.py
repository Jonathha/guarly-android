"""Native protected archive orchestration fixtures (not executable ELF proof)."""
import hashlib
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import warnings
import zipfile

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud
from test_cloud_release import Repo, module, fake_manifest, make_dex_fixture, IsolatedR2


def native_module(abis=None,id="native-features"):
    return dict(id=id,name=id,kind="native-zip",minSdk=24,abis=list(abis or cloud.NATIVE_ABIS),
                dependencies=[],sourcePaths=["cloud-native/src/"],task=":cloud-native:assembleCloudNativeRelease",
                artifact=f"cloud-native/build/outputs/cloud/{id}.zip")


def elf(abi, marker=b"", etype=3):
    cls,machine=cloud.NATIVE_ABI[abi]
    header=bytearray(64 if cls==2 else 52)
    header[:7]=b"\x7fELF"+bytes((cls,1,1))
    struct.pack_into("<HHI",header,16,etype,machine,1)
    struct.pack_into("<H",header,52 if cls==2 else 40,len(header))
    return bytes(header)+marker


def native_entries(marker=b""):
    return {**{f"lib/{a}/libguarly_manual_touch.so":elf(a,marker) for a in cloud.NATIVE_ABIS},
            "lib/arm64-v8a/libzycore.so":elf("arm64-v8a",marker),
            "lib/arm64-v8a/libspake2.so":elf("arm64-v8a",marker)}


def make_zip(path,entries,compression=zipfile.ZIP_STORED,date=(2025,1,1,0,0,0)):
    path.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(path,"w") as archive:
        for name,content in entries.items() if isinstance(entries,dict) else entries:
            info=zipfile.ZipInfo(name,date)
            info.create_system=3
            info.external_attr=0o100644<<16
            info.compress_type=compression
            archive.writestr(info,content)


class NativeRegistryTests(unittest.TestCase):
    def test_type_abi_path_and_ui_root_validation(self):
        ui=module(deps=["native-features"])
        native=native_module()
        parse=lambda mods:cloud.parse_registry({"schemaVersion":1,"modules":mods})
        self.assertEqual(parse([ui,native])[native["id"]]["abis"],cloud.NATIVE_ABIS)
        self.assertEqual(parse([ui,dict(native,abis=list(reversed(cloud.NATIVE_ABIS)))])[native["id"]]["abis"],cloud.NATIVE_ABIS)
        for bad in (dict(native,abis=[]),dict(native,abis=["unknown"]),dict(native,abis=["x86","x86"]),
                    dict(native,artifact=native["artifact"].replace(".zip",".jar")),dict(native,sourcePaths=["app/src/main/"])):
            with self.subTest(bad=bad), self.assertRaises(cloud.CloudError):
                parse([ui,bad])
        with self.assertRaises(cloud.CloudError):
            parse([native_module(id="ui-shell")])
        self.assertEqual(parse([module()])["ui-shell"]["kind"],"dex-jar")

    def test_old_host_rejects_new_native_registry_even_if_contract_unchanged(self):
        with tempfile.TemporaryDirectory() as d:
            repo=Repo(Path(d))
            old=repo.commit("old",[module()]); old_descriptors=fake_manifest(old,"old")
            repo.write("cloud-native/src/motor.cpp","void motor(){}")
            head=repo.commit("native added",[module(deps=["native-features"]),native_module()])
            self.assertEqual(old.host_contract(),head.host_contract())
            with self.assertRaisesRegex(cloud.NeedsOb,"does not support protected native"):
                cloud.compare_trees(old,old,head,old.host_contract(),old_descriptors,old_descriptors)

    def test_source_update_rebuilds_native_and_dependents_without_changing_host_identity(self):
        with tempfile.TemporaryDirectory() as d:
            repo=Repo(Path(d)); repo.write("cloud-native/src/motor.cpp","void motor(){}")
            mods=[module(deps=["native-features"]),native_module()]
            base=repo.commit("native capable baseline",mods)
            prev=fake_manifest(base,"base")
            repo.write("cloud-native/src/motor.cpp","void motor(){volatile int x=1;}")
            head=repo.commit("native feature logic change",mods)
            self.assertEqual(base.host_contract(),head.host_contract())
            _,reuse,build,removed=cloud.compare_trees(base,base,head,base.host_contract(),prev,prev)
            self.assertEqual(build,["native-features","ui-shell"]);self.assertFalse(reuse or removed)
            missing=repo.commit("accidental removal",[module()])
            with self.assertRaisesRegex(cloud.NeedsOb,"requires its native feature inventory"):
                cloud.compare_trees(base,base,missing,base.host_contract(),prev,prev)


class NativeArtifactTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory();self.addCleanup(self.temp.cleanup)
        self.root=Path(self.temp.name)
        self.source=self.root/"in.zip";self.canonical=self.root/"out.zip"

    def test_determinism_real_inventory_and_update_changes_bytes(self):
        entries=native_entries()
        make_zip(self.source,entries,zipfile.ZIP_DEFLATED)
        result=cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        self.assertEqual(cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features"),set(entries))
        self.assertEqual(set(entries),cloud.REQUIRED_FEATURE_LIBRARIES)
        make_zip(self.source,dict(reversed(list(entries.items()))),date=(2023,1,1,0,0,0))
        self.assertEqual(result,cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features"))
        make_zip(self.source,native_entries(b"changed"))
        self.assertNotEqual(result,cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features"))
        with zipfile.ZipFile(self.canonical) as z:
            self.assertEqual(z.namelist(),sorted(entries))
            self.assertTrue(all(i.compress_type==zipfile.ZIP_STORED for i in z.infolist()))

    def test_retired_touch_feature_archive_is_exact_arm64_allowlist(self):
        entries = {f"lib/arm64-v8a/{name}": elf("arm64-v8a")
                   for name in cloud.ARM64_FEATURE_LIBRARIES}
        make_zip(self.source, entries)
        cloud.verify_native_zip(self.source, self.canonical, ["arm64-v8a"], "native-features")
        self.assertEqual(cloud.inspect_native_zip(self.canonical, ["arm64-v8a"], "native-features"), set(entries))
        make_zip(self.source, {**entries, "lib/arm64-v8a/libguarly_manual_touch.so": elf("arm64-v8a")})
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source, self.canonical, ["arm64-v8a"], "native-features")
        make_zip(self.source, {"lib/arm64-v8a/libspake2.so": elf("arm64-v8a")})
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source, self.canonical, ["arm64-v8a"], "native-features")

    def test_aar_intermediate_only_packages_jni_files_and_rejects_unsafe_entries(self):
        entries={"jni/"+name.removeprefix("lib/"):content for name,content in native_entries().items()}
        entries.update({"AndroidManifest.xml":b"aar metadata","classes.jar":b"ignored"})
        make_zip(self.source,entries)
        with zipfile.ZipFile(self.source,"a") as archive:
            archive.writestr("jni/",b"")
            for abi in cloud.NATIVE_ABIS:
                archive.writestr("jni/"+abi+"/",b"")
        self.assertEqual(cloud.inspect_native_zip(self.source,cloud.NATIVE_ABIS,"native-features",
                                                 self.canonical,aar=True),set(native_entries()))
        self.assertEqual(cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features"),set(native_entries()))
        with zipfile.ZipFile(self.source,"a") as archive:
            archive.writestr("jni/../",b"")
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features",aar=True)
        make_zip(self.source,{**entries,"jni/x86/config.json":b"unexpected"})
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features",aar=True)

    def test_invalid_entries_elf_abi_and_missing_engine_rejected(self):
        good=native_entries(); missing=dict(good); missing.pop("lib/arm64-v8a/libzycore.so")
        missing_spake=dict(good); missing_spake.pop("lib/arm64-v8a/libspake2.so")
        bad=[{**good,"lib/x86/lib../bad.so":elf("x86")},
             {**good,"lib/arm64-v8a/libkey_ui.so":elf("arm64-v8a")},
             {**good,"lib/arm64-v8a/libintegrity_guard.so":elf("arm64-v8a")},
             {**good,"lib/riscv64/libfoo.so":elf("x86")},
             {**good,"lib/x86/libfoo.so":elf("arm64-v8a")},
             {**good,"lib/x86/libfoo.so":elf("x86",etype=2)},
             {**good,"lib/x86/libfoo.so":b"\x7fELF"},
             {**good,"README.md":b"not library"},
             {**good,"lib/x86/lib"+"a"*129+".so":elf("x86")},
             {**good,"lib/x86/libzycore.so":elf("x86")},
             {**good,"lib/x86/libspake2.so":elf("x86")},
             missing,missing_spake]
        for entries in bad:
            make_zip(self.source,entries)
            with self.subTest(entries=list(entries)),self.assertRaises(cloud.CloudError):
                cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        make_zip(self.source,[(name,data) for name,data in good.items() if not name.startswith("lib/x86/")])
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        with warnings.catch_warnings():
            warnings.simplefilter("ignore")
            make_zip(self.source,[*good.items(),next(iter(good.items()))])
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        make_zip(self.source,good)
        with zipfile.ZipFile(self.source,"a") as archive:
            info=zipfile.ZipInfo("lib/x86/liblink.so");info.create_system=3;info.external_attr=0o120777<<16
            archive.writestr(info,b"/tmp/other")
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")

    def test_native_readback_limits_and_host_duplication_are_checked(self):
        good=native_entries()
        make_zip(self.source,good,zipfile.ZIP_DEFLATED)
        with self.assertRaisesRegex(cloud.CloudError,"canonical"):
            cloud.inspect_native_zip(self.source,cloud.NATIVE_ABIS,"native-features")
        cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        with patch.object(cloud,"MAX_ARTIFACT",100):
            with self.assertRaises(cloud.CloudError):
                cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features")
        apk=self.root/"host.apk"
        roots={f"lib/{abi}/{name}":elf(abi) for abi in cloud.NATIVE_ABIS for name in cloud.BOOTSTRAP_LIBRARIES}
        make_zip(apk,roots)
        cloud.inspect_native_host(apk,good)
        missing_root=dict(roots); missing_root.pop("lib/x86_64/libintegrity_guard.so")
        make_zip(apk,missing_root)
        with self.assertRaisesRegex(cloud.CloudError,"missing pre-license native trust roots"):
            cloud.inspect_native_host(apk,good)
        for name in ("libzycore.so","libspake2.so"):
            make_zip(apk,{"lib/x86/"+name:elf("x86")})
            with self.assertRaisesRegex(cloud.CloudError,"duplicated in the APK-base"):
                cloud.inspect_native_host(apk,good)
        native=cloud.ObservedModule(set(),set(),set(),{},set(),frozenset(good))
        with self.assertRaisesRegex(cloud.CloudError,"Duplicate native library"):
            cloud.validate_class_set({"native-features":native,"other":native})

    def test_canonical_zip32_rejects_hidden_metadata_and_local_header_mismatch(self):
        make_zip(self.source,native_entries())
        cloud.verify_native_zip(self.source,self.canonical,cloud.NATIVE_ABIS,"native-features")
        pristine=self.canonical.read_bytes()
        extra_byte=pristine+b"trailing"
        extra_preamble=b"hidden"+pristine
        corrupt=bytearray(pristine); corrupt[6]=8
        crc=bytearray(pristine); crc[14]^=1
        for data in (extra_byte,extra_preamble,corrupt,crc):
            self.canonical.write_bytes(data)
            with self.assertRaises(cloud.CloudError):
                cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features")
        self.canonical.write_bytes(pristine)
        with zipfile.ZipFile(self.canonical,"a") as archive:
            archive.comment=b"not canonical"
        with self.assertRaises(cloud.CloudError):
            cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features")
        self.canonical.write_bytes(pristine)
        with zipfile.ZipFile(self.canonical,"a") as archive:
            entry=zipfile.ZipInfo("lib/x86_64/libz.so")
            entry.extra=b"\x01\x10\x00\x00"
            archive.writestr(entry,elf("x86_64"))
        with self.assertRaises(cloud.CloudError):
            cloud.inspect_native_zip(self.canonical,cloud.NATIVE_ABIS,"native-features")

    def test_native_digest_cannot_alias_dex_or_another_native_module(self):
        native={"kind":"native-zip","sha256":"a"*64,"sizeBytes":100}
        for descriptor in (native,dict(native,kind="dex-jar")):
            with self.assertRaises(cloud.CloudError):
                cloud.validate_set_size([native,descriptor])
        dex=dict(native,kind="dex-jar")
        cloud.validate_set_size([dex,dex])

    def test_staging_reuses_only_verified_native_objects_and_rejects_failed_readback(self):
        ui=module(deps=["native-features"]); native=native_module()
        registry={"ui-shell":ui,"native-features":native}
        make_dex_fixture(self.root/ui["artifact"])
        make_zip(self.root/native["artifact"],native_entries())
        bucket=IsolatedR2()
        with patch.object(cloud.subprocess,"run",return_value=subprocess.CompletedProcess(["gradle"],0)) as gradle:
            result=cloud.compile_modules(self.root,registry,{},list(registry),bucket)
            self.assertEqual(bucket.puts,2)
            first={x["id"]:x for x in result}
            self.assertEqual(first["native-features"]["kind"],"native-zip")
            gradle.reset_mock()
            self.assertEqual(cloud.compile_modules(self.root,registry,first,[],bucket),result)
            gradle.assert_not_called()
            make_zip(self.root/native["artifact"],native_entries(b"update"))
            updated=cloud.compile_modules(self.root,registry,{"ui-shell":first["ui-shell"]},["native-features"],bucket)
            self.assertNotEqual(updated,result)
            bucket.corrupt_readback=True
            with self.assertRaises(cloud.CloudError):
                cloud.compile_modules(self.root,registry,first,[],bucket)
            self.assertEqual(bucket.puts,3)


if __name__=="__main__":unittest.main()
