from __future__ import annotations

from dataclasses import dataclass, field
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import tempfile


@dataclass(frozen=True)
class ObservedModule:
    classes: set
    references: set
    resources: set
    definitions: dict
    targets: set
    native_paths: frozenset = field(default_factory=frozenset)


def inspect_release_module(path,module_id):
    from cloud_release import CloudError, ObservedModule
    from verify_cloud_layout import inspect_module
    from verify_cloud_members import read_artifact
    layout=inspect_module(path,module_id)
    definitions,targets=read_artifact(path)
    if layout.classes!=set(definitions):
        raise CloudError("Cloud DEX class/member inspections disagree")
    return ObservedModule(layout.classes,layout.references,layout.resources,definitions,targets)


def inspect_verified_apk(apk,expected_sha,classes,references=None,observed=None):
    from cloud_release import CloudError, ObservedModule, file_hash, inspect_native_host
    from verify_cloud_layout import inspect_host
    path=Path(apk)
    if not path.is_file() or not 0<path.stat().st_size<=250_000_000 or file_hash(path)!=expected_sha:
        raise CloudError("Official host APK read-back does not match the reserved SHA")
    inspect_host(path,classes,references)
    if observed is not None:
        from verify_cloud_members import audit_observed_members, read_artifact
        host,_=read_artifact(path)
        modules={}
        targets=set()
        native_paths=set()
        for layout in observed.values():
            if not isinstance(layout,ObservedModule) or modules.keys()&layout.definitions.keys():
                raise CloudError("Missing or duplicate cloud member audit metadata")
            modules.update(layout.definitions)
            targets.update(layout.targets)
            if native_paths.intersection(layout.native_paths):
                raise CloudError("Duplicate native library paths across cloud modules")
            native_paths.update(layout.native_paths)
        if native_paths:
            inspect_native_host(path,native_paths)
        if set(modules)!=set(classes):
            raise CloudError("Incomplete cloud member audit metadata")
        print("Verified installed host member ABI:",audit_observed_members(host,modules,targets))


def download_released_apk(identity,version,apk):
    # Actual released host APK always resides in the existing private build
    # bucket, even if cloud objects use a dedicated bucket. No host download
    # occurs on a source-identical/no-repair publication.
    from cloud_release import CloudError, HEX, UUID, aws_environment, file_hash
    endpoint=os.environ.get("FF_BUILD_R2_ENDPOINT","")
    bucket=os.environ.get("FF_BUILD_R2_BUCKET_NAME","")
    access=os.environ.get("FF_BUILD_R2_ACCESS_KEY_ID","")
    secret=os.environ.get("FF_BUILD_R2_SECRET_ACCESS_KEY","")
    if (not re.fullmatch(r"https://[a-f0-9]{32}\.r2\.cloudflarestorage\.com",endpoint)
            or not re.fullmatch(r"[a-z0-9][a-z0-9-]{1,61}[a-z0-9]",bucket) or not access or not secret):
        raise CloudError("Cannot verify the selected official host APK in the private build bucket")
    sha,build_id=identity["baseApkSha256"],identity["baseBuildId"]
    if not HEX.fullmatch(sha) or not UUID.fullmatch(build_id) or type(version) is not int or not 703<=version<=2100000000:
        raise CloudError("Invalid official host APK identity")
    key=f"builds/ff/{version}/{build_id}/{sha}.apk"
    apk=Path(apk)
    result=subprocess.run(["aws","--region","auto","--endpoint-url",endpoint,"--no-cli-pager","s3api",
        "get-object","--bucket",bucket,"--key",key,str(apk)],stdout=subprocess.PIPE,stderr=subprocess.PIPE,
        text=True,timeout=300,env=aws_environment(access,secret))
    if result.returncode or not apk.is_file() or not 0<apk.stat().st_size<=250_000_000 or file_hash(apk)!=sha:
        raise CloudError("Could not retrieve the exact released host APK")
    return apk


def inspect_released_host(
    identity, version, classes, references=None, observed=None
):
    from cloud_release import (
        download_released_apk,
        inspect_verified_apk,
    )

    with tempfile.TemporaryDirectory() as directory:
        apk = download_released_apk(
            identity, version, Path(directory) / "official.apk"
        )
        inspect_verified_apk(
            apk,
            identity["baseApkSha256"],
            classes,
            references,
            observed,
        )


def validate_class_set(observed):
    from cloud_release import CloudError
    all_classes=set()
    references=set()
    resources=set()
    native_paths=set()
    for i in sorted(observed):
        layout=observed[i]
        classes=layout.classes if hasattr(layout,"classes") else layout
        if all_classes.intersection(classes):
            raise CloudError("Duplicate class definitions across cloud module dependencies")
        all_classes.update(classes)
        references.update(getattr(layout,"references",set()))
        names=getattr(layout,"resources",set())
        if resources.intersection(names):
            raise CloudError("Duplicate declarative resource paths across cloud module dependencies")
        resources.update(names)
        native_names=getattr(layout,"native_paths",set())
        if native_paths.intersection(native_names):
            raise CloudError("Duplicate native library paths across cloud module dependencies")
        native_paths.update(native_names)
    return all_classes,references
