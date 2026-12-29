from __future__ import annotations

import hashlib
import json
import re
import subprocess
import cloud_encryption as encryption


ORIGIN = "https://ff-access.primeonmax.workers.dev"
REPOSITORY = "Jonathha/guarly-android"
REGISTRY = "cloud/modules.json"
OBJECT_PREFIX = "cloud/v1/objects/"
HEX = re.compile(r"[a-f0-9]{64}")
SHA = re.compile(r"[a-f0-9]{40}")
UUID = re.compile(r"[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")
MODULE_ID = re.compile(r"[a-z][a-z0-9-]{0,63}")
CLOUD_PATH = re.compile(r"cloud-[a-z][a-z0-9-]*(?:/[a-zA-Z0-9_.-]+)*")
TASK = re.compile(r":cloud-[a-z][a-z0-9-]*:assembleCloud[A-Za-z0-9]+Release")
DEX_ENTRY = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex")
DATA_ENTRY = re.compile(r"guarly-cloud/(?:[a-zA-Z0-9][a-zA-Z0-9_.-]*/)*[a-zA-Z0-9][a-zA-Z0-9_.-]*\.json")
RESOURCE_ENTRY = "guarly-cloud/resources/ui-resources.apk"
RESOURCE_PACKAGE = "com.example.guarly.cloud.resources"
NATIVE_ABI = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86": (1, 3), "x86_64": (2, 62)}
NATIVE_ABIS = sorted(NATIVE_ABI)
NATIVE_ENTRY = re.compile(r"lib/(arm64-v8a|armeabi-v7a|x86|x86_64)/(lib[A-Za-z0-9_]+\.so)")
NATIVE_MAX_ENTRIES = 1024
BOOTSTRAP_LIBRARIES = frozenset(("libkey_ui.so", "libintegrity_guard.so"))
ARM64_FEATURE_LIBRARIES = frozenset(("libzycore.so", "libspake2.so"))
REQUIRED_FEATURE_LIBRARIES = (frozenset(f"lib/{abi}/libguarly_manual_touch.so" for abi in NATIVE_ABIS) |
                              {f"lib/arm64-v8a/{name}" for name in ARM64_FEATURE_LIBRARIES})
MAX_ARTIFACT = 250_000_000
MAX_SET = 500_000_000
ARTIFACT_TOOL = "tools/ci/cloud_release.py"
ENCRYPTION_TOOL = "tools/ci/cloud_encryption.py"
ARTIFACT_INSPECTOR = "tools/ci/verify_cloud_layout.py"
MEMBER_INSPECTOR = "tools/ci/verify_cloud_members.py"
SDK_INSPECTOR = "tools/ci/verify_sdk_members.py"
HOST_EXACT = frozenset(("app/build.gradle.kts", "app/proguard-rules.pro", "build.gradle.kts",
                        "settings.gradle.kts", "gradle.properties"))
HOST_PREFIXES = ("app/src/main/", "gradle/", "keys/")
DESCRIPTOR_FIELDS = ("id", "name", "kind", "minSdk", "abis", "dependencies")


class CloudError(RuntimeError):
    pass


class MissingObject(CloudError):
    """A previously verified object is unexpectedly absent from R2."""


class NeedsOb(CloudError):
    """The pinned host contract does not match the selected official OB."""


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")


def fingerprint(value):
    from cloud_release import canonical
    return hashlib.sha256(canonical(value)).hexdigest()


def file_hash(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def run_git(root, *args):
    return subprocess.check_output(["git", "-C", str(root), *args])


def descriptor(module, sha, size, encryption_version=None):
    from cloud_release import CloudError, DESCRIPTOR_FIELDS
    result=dict({k:module[k] for k in DESCRIPTOR_FIELDS}, sha256=sha, sizeBytes=size)
    if encryption_version is not None:
        if type(encryption_version) is not int or encryption_version!=encryption.VERSION:
            raise CloudError("Unsupported cloud module encryption version")
        result["encrypted"]=encryption_version
    return result


def validate_previous(items, registry, encryption_version=None):
    from cloud_release import (
        CloudError,
        DESCRIPTOR_FIELDS,
        HEX,
        MAX_ARTIFACT,
        validate_set_size,
    )

    if not isinstance(items, list):
        raise CloudError("Worker plan did not return a module set")
    result = {}
    for item in items:
        fields = set(DESCRIPTOR_FIELDS) | {"sha256", "sizeBytes"}
        if encryption_version is not None:
            fields.add("encrypted")
        if not isinstance(item, dict) or set(item) != fields:
            raise CloudError("Worker module descriptor has unexpected fields")
        if encryption_version is not None and (
            type(item["encrypted"]) is not int or item["encrypted"] != encryption_version
        ):
            raise CloudError("Worker module encryption does not match the installed host")
        i = item.get("id")
        if not isinstance(i, str) or i in result or i not in registry:
            raise CloudError(
                "Worker descriptor does not match its pinned source registry"
            )
        if (
            not isinstance(item.get("sha256"), str)
            or not HEX.fullmatch(item["sha256"])
            or type(item.get("sizeBytes")) is not int
            or not 0 < item["sizeBytes"] <= MAX_ARTIFACT
        ):
            raise CloudError("Worker module hash/size invalid")
        if any(item[k] != registry[i][k] for k in DESCRIPTOR_FIELDS):
            raise CloudError(
                "Worker module metadata does not match its pinned source registry"
            )
        result[i] = item
    if set(result) != set(registry):
        raise CloudError("Worker descriptor is missing module dependencies")
    validate_set_size(result.values())
    return result
