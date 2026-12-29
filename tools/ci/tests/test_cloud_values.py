"""Regression for a configuration-only Guarly Nuvem revision.

The DEX fixture is synthetic: this verifies the actual CI source comparison,
canonical packaging and isolated R2 staging, not Android runtime behavior.
"""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
import zipfile

from test_cloud_release import Repo, IsolatedR2, cloud, make_dex_fixture, module


ASSET = "guarly-cloud/game-space-defaults.json"


class CloudValuesTest(unittest.TestCase):
    def test_configuration_only_revision_uploads_new_content_not_ob(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            repo = Repo(root)
            # Use the real source directory coverage from cloud/modules.json.
            ui = dict(module(), sourcePaths=["cloud-ui/"])
            source = "cloud-ui/src/main/cloudAssets/" + ASSET
            base_values = {
                "schema": 1,
                "graphicsPreset": {
                    "resolutionPercent": 70,
                    "saturationTenths": 10,
                    "colorOption": 0,
                    "fpsOption": 3,
                },
                "touchSensitivityDefault": 1.4,
            }
            next_values = dict(base_values, touchSensitivityDefault=1.5)
            repo.write(source, json.dumps(base_values))
            base = repo.commit("baseline with cloud defaults", [ui])
            contract = base.host_contract()
            artifact = root / ui["artifact"]
            # The compiler task is isolated; produce the same DEX with distinct
            # configuration assets to test hashing without an Android SDK.
            def produce(values):
                make_dex_fixture(artifact)
                with zipfile.ZipFile(artifact, "a") as archive:
                    archive.writestr(ASSET, json.dumps(values))

            bucket = IsolatedR2()
            registry = base.registry()
            produce(base_values)
            with patch.object(cloud.subprocess, "run",
                              return_value=subprocess.CompletedProcess(["gradle"], 0)) as gradle:
                baseline = cloud.compile_modules(root, registry, {}, ["ui-shell"], bucket)
                self.assertEqual(bucket.puts, 1)
                self.assertEqual(gradle.call_count, 1)
                baseline_hash = baseline[0]["sha256"]

            # Remove compiler output before committing the config-only change.
            artifact.unlink()
            repo.write(source, json.dumps(next_values))
            head = repo.commit("change only downloadable value", [ui])
            self.assertEqual(head.host_contract(), contract)
            registry, reuse, build, removed = cloud.compare_trees(
                base, base, head, contract, baseline, baseline
            )
            self.assertEqual(build, ["ui-shell"])
            self.assertFalse(reuse or removed)

            produce(next_values)
            with patch.object(cloud.subprocess, "run",
                              return_value=subprocess.CompletedProcess(["gradle"], 0)) as gradle:
                second = cloud.compile_modules(root, registry, reuse, build, bucket)
                self.assertEqual(gradle.call_count, 1)
                self.assertEqual(bucket.puts, 2)
            second_hash = second[0]["sha256"]
            self.assertNotEqual(second_hash, baseline_hash)

            # Inspect the bytes actually staged by production R2 orchestration.
            import io
            with zipfile.ZipFile(io.BytesIO(bucket.objects[baseline_hash])) as previous, \
                 zipfile.ZipFile(io.BytesIO(bucket.objects[second_hash])) as updated:
                self.assertEqual(previous.read("classes.dex"), updated.read("classes.dex"))
                self.assertEqual(json.loads(previous.read(ASSET)), base_values)
                self.assertEqual(json.loads(updated.read(ASSET)), next_values)

            # Repeating the same source does not compile or upload again.
            registry, reuse, build, removed = cloud.compare_trees(
                base, head, head, contract, baseline, second
            )
            self.assertFalse(build or removed)
            with patch.object(cloud.subprocess, "run") as gradle:
                self.assertEqual(cloud.compile_modules(root, registry, reuse, build, bucket),
                                 second)
                gradle.assert_not_called()
            self.assertEqual(bucket.puts, 2)


if __name__ == "__main__":
    unittest.main()
