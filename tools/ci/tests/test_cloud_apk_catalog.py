"""Synthetic ZIP tests: no actual signed APK, R2, Worker, or release deploy."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch
import warnings
import zipfile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import apk_catalog as catalog
import cloud_release as cloud


def make_zip(path, entries, directories=()):
    pairs = entries.items() if isinstance(entries, dict) else entries
    with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
        for directory in directories:
            archive.writestr(directory, b"")
        for name, content in pairs:
            archive.writestr(name, content)


class MemoryBucket:
    """Model existing R2 stage/readback with exact content-address verification."""
    def __init__(self, root):
        self.root = root
        self.objects = {}
        self.calls = []

    def stage(self, sha, size, artifact=None, inspect=None, content_type=None):
        self.calls.append((sha, size, artifact is not None, content_type))
        if sha not in self.objects:
            if artifact is None:
                raise cloud.MissingObject("synthetic missing object")
            self.objects[sha] = artifact.read_bytes()
        data = self.objects[sha]
        if len(data) != size or hashlib.sha256(data).hexdigest() != sha:
            raise cloud.CloudError("synthetic read-back mismatch")
        copy = self.root / "readback.json"
        copy.write_bytes(data)
        if inspect:
            inspect(copy)


class CatalogTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.apk = self.root / "fixture.apk"
        self.entries = {
            "classes.dex": b"synthetic DEX",
            "lib/arm64-v8a/libsample.so": b"synthetic ELF",
            "res/a.xml": b"synthetic resource",
            "META-INF/CERT.RSA": b"synthetic signature",
            "assets/empty": b"",
        }
        make_zip(self.apk, self.entries, ("res/", "assets/"))
        self.expected = self.apk_identity()

    def apk_identity(self):
        return catalog.identity(721, catalog.file_sha256(self.apk),
                                self.apk.stat().st_size, "a" * 64)

    def test_security_registry_matches_server_and_host_dependency_graph(self):
        def module(identifier, project, deps, native=False):
            return {"id":identifier,"name":identifier,"kind":"native-zip" if native else "dex-jar",
                    "minSdk":24,"abis":cloud.NATIVE_ABIS if native else [],"dependencies":deps,
                    "sourcePaths":[project+"/"],"task":":"+project+":assembleCloudFixtureRelease",
                    "artifact":project+"/build/outputs/cloud/"+identifier+(".zip" if native else ".jar")}
        def registry(native_deps):
            return {"schemaVersion":1,"modules":[
                module("ui-shell","cloud-ui",["native-features","security-engine"]),
                module("native-features","cloud-native",native_deps,True),
                module("security-engine","cloud-security",[],True)]}
        self.assertEqual(cloud.order_modules(cloud.parse_registry(registry(["security-engine"]))),
                         ["security-engine","native-features","ui-shell"])
        with self.assertRaises(cloud.CloudError):
            cloud.parse_registry(registry([]))

    def test_exact_content_hashes_sorted_identity_and_no_file_content(self):
        data = catalog.generate(self.apk, self.expected)
        value = catalog.parse_catalog(data, self.expected)
        wanted = [{"path": path, "sizeBytes": len(content),
                   "sha256": hashlib.sha256(content).hexdigest()}
                  for path, content in sorted(self.entries.items())]
        self.assertEqual(value["entries"], wanted)
        self.assertEqual(data, catalog.canonical(value))
        self.assertEqual(data, catalog.generate(self.apk, self.expected))
        self.assertNotIn(b"synthetic DEX", data)
        self.assertEqual(value["apkSizeBytes"], self.apk.stat().st_size)
        self.assertNotIn("apk-entry-catalog.json", [row["path"] for row in wanted])
        self.assertTrue(data.startswith(b'{"apkSha256":'))
        self.assertIn(b',"apkSizeBytes":', data)

    def test_changed_file_or_identity_cannot_match_original_catalog(self):
        original = catalog.generate(self.apk, self.expected)
        for field, wrong in (("apkSha256", "b" * 64), ("certSha256", "b" * 64),
                             ("apkSizeBytes", self.expected["apkSizeBytes"] + 1),
                             ("versionCode", 722)):
            with self.subTest(field=field), self.assertRaises(catalog.CatalogError):
                catalog.parse_catalog(original, dict(self.expected, **{field: wrong}))
        for path in ("classes.dex", "lib/arm64-v8a/libsample.so", "res/a.xml"):
            changed = dict(self.entries)
            changed[path] += b"changed"
            make_zip(self.apk, changed)
            with self.assertRaises(catalog.CatalogError):
                catalog.generate(self.apk, self.expected)
            new = catalog.generate(self.apk, self.apk_identity())
            self.assertNotEqual(original, new)
        output = self.root / "catalog.json"
        make_zip(self.apk, self.entries)
        current = self.apk_identity()
        with self.assertRaises(catalog.CatalogError):
            catalog.write_catalog(self.apk, current, self.apk)
        self.assertFalse(output.exists())

    def test_rejects_unsafe_duplicate_special_and_truncated_zip(self):
        for bad in ("../escape", "/absolute", "assets/../bad", "assets//bad",
                    "a\\b", "assets/" + "x" * 1024, "assets/é"):
            make_zip(self.apk, {**self.entries, bad: b"x"})
            with self.subTest(path=bad), self.assertRaises(catalog.CatalogError):
                catalog.generate(self.apk, self.apk_identity())
        with warnings.catch_warnings():
            warnings.simplefilter("ignore")
            make_zip(self.apk, [*self.entries.items(), ("classes.dex", b"second")])
        with self.assertRaises(catalog.CatalogError):
            catalog.generate(self.apk, self.apk_identity())
        make_zip(self.apk, self.entries, ("assets/empty/",))
        with self.assertRaises(catalog.CatalogError):
            catalog.generate(self.apk, self.apk_identity())
        make_zip(self.apk, self.entries)
        with zipfile.ZipFile(self.apk, "a") as archive:
            info = zipfile.ZipInfo("assets/link")
            info.create_system = 3
            info.external_attr = 0o120777 << 16
            archive.writestr(info, "target")
        with self.assertRaises(catalog.CatalogError):
            catalog.generate(self.apk, self.apk_identity())
        make_zip(self.apk, self.entries)
        self.apk.write_bytes(self.apk.read_bytes()[:-10])
        with self.assertRaises(catalog.CatalogError):
            catalog.generate(self.apk, self.apk_identity())

    def test_canonical_json_rejects_duplicates_and_bounds(self):
        data = catalog.generate(self.apk, self.expected)
        for bad in (data + b"\n",
                    data.replace(b'"schemaVersion":1', b'"schemaVersion":1,"schemaVersion":1'),
                    data.replace(b'"schemaVersion":1', b'"schemaVersion":true')):
            with self.assertRaises(catalog.CatalogError):
                catalog.parse_catalog(bad, self.expected)
        v = catalog.parse_catalog(data, self.expected)
        for rows in (list(reversed(v["entries"])),
                     v["entries"] + [v["entries"][-1]],
                     [dict(v["entries"][0], sizeBytes=-1)]):
            with self.assertRaises(catalog.CatalogError):
                catalog.parse_catalog(catalog.canonical(dict(v, entries=rows)), self.expected)
        with patch.object(catalog, "MAX_ENTRY_BYTES", 2):
            with self.assertRaises(catalog.CatalogError):
                catalog.generate(self.apk, self.expected)
        with patch.object(catalog, "MAX_ENTRIES", 1):
            with self.assertRaises(catalog.CatalogError):
                catalog.generate(self.apk, self.expected)

    def test_cli_outputs_exact_canonical_file_without_network(self):
        output = self.root / "out.json"
        script = Path(catalog.__file__)
        command = [sys.executable, str(script), "--apk", str(self.apk),
                   "--version-code", "721", "--apk-sha256", self.expected["apkSha256"],
                   "--apk-size-bytes", str(self.expected["apkSizeBytes"]),
                   "--cert-sha256", self.expected["certSha256"], "--output", str(output)]
        result = subprocess.run(command, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(output.read_bytes(), catalog.generate(self.apk, self.expected))
        command[command.index("--apk-sha256") + 1] = "b" * 64
        self.assertNotEqual(subprocess.run(command, capture_output=True).returncode, 0)

    def test_stage_readback_and_exact_repair(self):
        bucket = MemoryBucket(self.root)
        descriptor = catalog.stage(self.apk, self.expected, bucket, self.root)
        self.assertEqual(bucket.calls[-1][-1], "application/json")
        catalog.readback(descriptor, self.expected, bucket)
        self.assertEqual(len(bucket.calls), 2)
        with self.assertRaises(catalog.CatalogError):
            catalog.readback(descriptor, dict(self.expected, certSha256="b" * 64), bucket)
        with self.assertRaises(catalog.CatalogError):
            catalog.stage(self.apk, self.expected, bucket, self.root,
                          expected_descriptor=dict(descriptor, sha256="b" * 64))
        del bucket.objects[descriptor["sha256"]]
        with self.assertRaises(cloud.MissingObject):
            catalog.readback(descriptor, self.expected, bucket)
        self.assertEqual(catalog.stage(self.apk, self.expected, bucket, self.root,
                                       expected_descriptor=descriptor), descriptor)
        bucket.objects[descriptor["sha256"]] += b"bad"
        with self.assertRaises(cloud.CloudError):
            catalog.readback(descriptor, self.expected, bucket)

    def test_baseline_catalog_emitted_only_for_registered_consumer(self):
        identity = dict(self.expected, id="synthetic-id", runId=1, sha="a"*40, hostContract="b"*64)
        identity.pop("schemaVersion")
        modules = [{"id":"security-engine"}]
        tree = Mock()
        tree.registry.return_value = {"security-engine": {}}
        bucket = MemoryBucket(self.root)
        target = self.root / "baseline.json"
        with patch.dict(os.environ, {"APK_PATH":str(self.apk)}), \
                patch.object(cloud, "baseline_identity", return_value=identity), \
                patch.object(cloud, "Tree", return_value=tree), \
                patch.object(cloud, "source_fingerprints"), patch.object(cloud, "order_modules", return_value=["security-engine"]), \
                patch.object(cloud.native, "enabled", return_value=False), \
                patch.object(cloud, "R2", return_value=bucket), \
                patch.object(cloud, "compile_modules", return_value=modules) as compile_modules, \
                patch.object(cloud, "validate_previous"):
            cloud.build_baseline(self.root, target, run_tests=False)
            self.assertFalse(compile_modules.call_args.kwargs["run_tests"])
            self.assertTrue(callable(compile_modules.call_args.kwargs["inspect_host_abi"]))
            document = cloud.load_staged_baseline(self.root, target, expected=identity)
            self.assertIn("apkCatalog", document)
            with patch.dict(os.environ, {"FF_CLOUD_HOST_CONTRACT":"b"*64, "FF_CLOUD_BASELINE_PATH":str(target)}):
                self.assertEqual(cloud.cloud_ready_fields(self.root)["apkCatalog"], document["apkCatalog"])
            del document["apkCatalog"]
            target.write_text(json.dumps(document))
            with self.assertRaises(cloud.CloudError):
                cloud.load_staged_baseline(self.root, target, expected=identity)
            tree.registry.return_value = {"ui-shell": {}}
            cloud.build_baseline(self.root, target)
            self.assertNotIn("apkCatalog", json.loads(target.read_text()))

    def test_security_native_zip_exact_inventory_only(self):
        from test_cloud_native import elf
        raw=self.root/"security.zip"
        out=self.root/"canonical.zip"
        libraries={f"lib/{abi}/libguarly_security.so":elf(abi) for abi in cloud.NATIVE_ABIS}
        make_zip(raw,libraries)
        cloud.verify_native_zip(raw,out,cloud.NATIVE_ABIS,"security-engine")
        self.assertEqual(cloud.inspect_native_zip(out,cloud.NATIVE_ABIS,"security-engine"),set(libraries))
        for altered in ({**libraries,"lib/x86/libextra.so":elf("x86")},
                        {name:value for name,value in libraries.items() if "/x86/" not in name}):
            make_zip(raw,altered)
            with self.assertRaises(cloud.CloudError):
                cloud.verify_native_zip(raw,out,cloud.NATIVE_ABIS,"security-engine")
        make_zip(raw,libraries)
        with self.assertRaises(cloud.CloudError):
            cloud.verify_native_zip(raw,out,cloud.NATIVE_ABIS,"native-features")

    def test_update_catalog_immutable_and_callback_field(self):
        bucket = MemoryBucket(self.root)
        descriptor = catalog.stage(self.apk, self.expected, bucket, self.root)
        ident = {"id":"j", "sha":"c"*40, "baseBuildId":"b", "baseApkSha256":self.expected["apkSha256"],
                 "hostContract":"d"*64, "expectedGeneration":1}
        base = {"sourceCommit":"a"*40, "versionCode":721, "versionName":"721",
                "apkCatalog":descriptor, "apkSizeBytes":self.expected["apkSizeBytes"],
                "certSha256":self.expected["certSha256"], "modules":[]}
        prior = {"sourceCommit":"b"*40, "apkCatalog":descriptor, "modules":[]}
        reg={"security-engine":{}}
        tree=Mock()
        tree.files={} # Existing legacy stage8 host has no download proof source marker.
        tree.host_contract.return_value=ident["hostContract"]
        tree.commit=ident["sha"]
        env={"FF_CLOUD_BASE_SHA":"a"*40, "FF_CLOUD_PRIOR_SOURCE_SHA":"b"*40,
             "FF_CLOUD_BASE_VERSION_CODE":"721"}
        with patch.dict(os.environ,env), patch.object(cloud,"job_identity",return_value=ident), \
                patch.object(cloud,"Tree",return_value=tree), \
                patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                patch.object(cloud,"compare_trees",return_value=(reg,{},[],[])), \
                patch.object(cloud.native,"enabled",return_value=False), \
                patch.object(cloud,"pinned_release_cert",return_value=self.expected["certSha256"]), \
                patch.object(cloud,"R2",return_value=bucket), \
                patch.object(cloud,"compile_modules",return_value=[]), \
                patch.object(cloud,"job_callback") as cb:
            cloud.build_update(self.root)
            self.assertEqual(cb.call_args.kwargs["apk_catalog"], descriptor)
            prior["apkCatalog"] = dict(descriptor, sha256="b"*64)
            with self.assertRaises(cloud.CloudError):
                cloud.build_update(self.root)
            prior["apkCatalog"] = descriptor
            base["certSha256"] = "b"*64
            with self.assertRaises(cloud.CloudError):
                cloud.build_update(self.root)
        # A proof-capable signed base preserves the field end-to-end; a
        # downgrade is rejected before any module compilation or R2 access.
        base["certSha256"]=self.expected["certSha256"]
        base["downloadProofVersion"]=1
        prior["downloadProofVersion"]=1
        tree.files={cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE:("100644","a"*40),
                    cloud.DOWNLOAD_PROOF_CLIENT_SOURCE:("100644","b"*40)}
        marker=b"internal const val DOWNLOAD_PROOF_VERSION = 1\n"
        with patch.dict(os.environ,env), patch.object(cloud,"job_identity",return_value=ident), \
                patch.object(cloud,"Tree",return_value=tree), \
                patch.object(cloud,"cloud_request",return_value={"base":base,"prior":prior}), \
                patch.object(cloud,"compare_trees",return_value=(reg,{},[],[])), \
                patch.object(cloud.native,"enabled",return_value=False), \
                patch.object(cloud,"pinned_release_cert",return_value=self.expected["certSha256"]), \
                patch.object(cloud,"run_git",return_value=marker), \
                patch.object(cloud,"R2",return_value=bucket) as storage, \
                patch.object(cloud,"compile_modules",return_value=[{"id":"security-engine"}]) as compile, \
                patch.object(cloud,"job_callback") as cb:
            cloud.build_update(self.root)
            self.assertEqual(cb.call_args.kwargs["download_proof_version"],1)
            del prior["downloadProofVersion"]
            storage.reset_mock(); compile.reset_mock()
            with self.assertRaises(cloud.CloudError):
                cloud.build_update(self.root)
            storage.assert_not_called(); compile.assert_not_called()
        with patch.object(cloud,"ci_identity",return_value=1), patch.object(cloud,"cloud_request") as request:
            cloud.job_callback("ready", ident, modules=[], apk_catalog=descriptor)
            self.assertEqual(request.call_args.args[1]["apkCatalog"], descriptor)


if __name__ == "__main__":
    unittest.main()
