"""Immutable signed-OB download proof capability; synthetic CI metadata only."""
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import cloud_release as cloud

SECURITY = {"security-engine": {}}
DESCRIPTOR = {"sha256": "e"*64, "sizeBytes": 300}
MARKER = b"package com.example.cloud\ninternal const val DOWNLOAD_PROOF_VERSION = 1\n"


def host(proof=True):
    tree = Mock()
    tree.files = {
        cloud.DOWNLOAD_PROOF_MANIFEST_SOURCE: ("100644","a"*40),
        **({cloud.DOWNLOAD_PROOF_CLIENT_SOURCE: ("100644","b"*40)} if proof else {}),
    }
    tree.root = Path(".")
    tree.commit = "a"*40
    tree.host_contract.return_value = "c"*64
    tree.registry.return_value = SECURITY
    return tree


class DownloadProofTest(unittest.TestCase):
    def test_pinned_marker_and_implementation_required(self):
        tree = host()
        with patch.object(cloud, "run_git", return_value=MARKER):
            self.assertEqual(cloud.source_download_proof_version(tree), 1)
            tree.files.pop(cloud.DOWNLOAD_PROOF_CLIENT_SOURCE)
            with self.assertRaises(cloud.CloudError):
                cloud.source_download_proof_version(tree)
        tree = host()
        for source in (b"package com.example.cloud\n", MARKER.replace(b"= 1", b"= 2"), MARKER+MARKER):
            with patch.object(cloud, "run_git", return_value=source):
                with self.assertRaises(cloud.CloudError):
                    cloud.source_download_proof_version(tree)
        with patch.object(cloud, "run_git", return_value=b"package com.example.cloud\n"):
            self.assertIsNone(cloud.source_download_proof_version(host(False)))

    def test_baseline_identity_only_enables_supported_installed_host(self):
        env = {
            "GITHUB_SHA":"a"*40, "FF_CLOUD_HOST_CONTRACT":"c"*64,
            "BUILD_ID":"00000000-0000-4000-8000-000000000000",
            "APK_SHA256":"d"*64, "APK_CERT_SHA256":"f"*64,
            "RELEASE_VERSION_CODE":"721", "APK_SIZE_BYTES":"1000",
        }
        with patch.dict(os.environ,env), patch.object(cloud,"Tree",return_value=host()), \
                patch.object(cloud,"ci_identity",return_value=1), \
                patch.object(cloud,"pinned_release_cert",return_value="f"*64), \
                patch.object(cloud,"run_git",return_value=MARKER):
            identity=cloud.baseline_identity(Path("."))
            self.assertEqual(identity["downloadProofVersion"],1)
        old=host(False)
        with patch.dict(os.environ,env), patch.object(cloud,"Tree",return_value=old), \
                patch.object(cloud,"ci_identity",return_value=1), \
                patch.object(cloud,"pinned_release_cert",return_value="f"*64), \
                patch.object(cloud,"run_git",return_value=b"package com.example.cloud\n"):
            self.assertNotIn("downloadProofVersion",cloud.baseline_identity(Path(".")))

    def test_ready_callback_baseline_known_version_and_legacy_no_field(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/"baseline.json"
            expected={"sha":"a"*40,"downloadProofVersion":1}
            document=dict(expected,modules=[],apkCatalog=DESCRIPTOR)
            path.write_text(json.dumps(document))
            tree=host()
            with patch.object(cloud,"baseline_identity",return_value=expected), patch.object(cloud,"Tree",return_value=tree), \
                    patch.object(cloud.native,"enabled",return_value=False),patch.object(cloud,"validate_previous"), \
                    patch.dict(os.environ,{"FF_CLOUD_HOST_CONTRACT":"c"*64,"FF_CLOUD_BASELINE_PATH":str(path)}):
                self.assertEqual(cloud.cloud_ready_fields(Path(d))["downloadProofVersion"],1)
                for wrong in (None,0,False,2):
                    path.write_text(json.dumps(dict(document,downloadProofVersion=wrong)))
                    if wrong==1: continue
                    with self.assertRaises(cloud.CloudError):
                        cloud.cloud_ready_fields(Path(d))
                legacy={"sha":"a"*40}
                document.pop("downloadProofVersion")
                path.write_text(json.dumps(document))
                with patch.object(cloud,"baseline_identity",return_value=legacy):
                    self.assertNotIn("downloadProofVersion",cloud.cloud_ready_fields(Path(d)))
                    path.write_text(json.dumps(dict(document,downloadProofVersion=1)))
                    with self.assertRaises(cloud.CloudError):
                        cloud.cloud_ready_fields(Path(d))

    def test_plan_no_downgrade_no_upgrade_unknown_or_explicit_null(self):
        new=host()
        with patch.object(cloud,"run_git",return_value=MARKER):
            self.assertEqual(cloud.download_proof_plan_version(new,new,new,
                             {"downloadProofVersion":1},{"downloadProofVersion":1},SECURITY),1)
            for bad in ({},{"downloadProofVersion":None},{"downloadProofVersion":0},
                        {"downloadProofVersion":True},{"downloadProofVersion":2}):
                for left,right in ((bad,{"downloadProofVersion":1}),({"downloadProofVersion":1},bad)):
                    with self.assertRaises(cloud.CloudError):
                        cloud.download_proof_plan_version(new,new,new,left,right,SECURITY)
            with self.assertRaises(cloud.CloudError):
                cloud.download_proof_plan_version(new,new,new,{"downloadProofVersion":1},
                                                  {"downloadProofVersion":1},{"ui-shell":{}})
        old=host(False)
        with patch.object(cloud,"run_git",return_value=b"package com.example.cloud\n"):
            self.assertIsNone(cloud.download_proof_plan_version(old,old,old,{},{},SECURITY))
            for bad in ({"downloadProofVersion":1},{"downloadProofVersion":None}):
                with self.assertRaises(cloud.CloudError):
                    cloud.download_proof_plan_version(old,old,old,bad,{},SECURITY)
        with patch.object(cloud,"source_download_proof_version",side_effect=[None,None,1]):
            with self.assertRaises(cloud.NeedsOb):
                cloud.download_proof_plan_version(old,old,new,{},{},SECURITY)

    def test_update_ready_callback_carries_immutable_version_only(self):
        identity={"id":"fixture"}
        modules=[{"id":"security-engine"}]
        with patch.object(cloud,"ci_identity",return_value=1),patch.object(cloud,"cloud_request") as request:
            cloud.job_callback("ready",identity,modules=modules,apk_catalog=DESCRIPTOR,download_proof_version=1)
            self.assertEqual(request.call_args.args[1]["downloadProofVersion"],1)
            cloud.job_callback("ready",identity,modules=modules,apk_catalog=DESCRIPTOR)
            self.assertNotIn("downloadProofVersion",request.call_args.args[1])
            for wrong in (0,2,True):
                with self.assertRaises(cloud.CloudError):
                    cloud.job_callback("ready",identity,modules=modules,apk_catalog=DESCRIPTOR,download_proof_version=wrong)
            with self.assertRaises(cloud.CloudError):
                cloud.job_callback("ready",identity,modules=modules,download_proof_version=1)


if __name__=="__main__":
    unittest.main()
