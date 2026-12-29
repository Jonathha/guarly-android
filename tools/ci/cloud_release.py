"""Build/stage Guarly cloud modules from pinned source and immutable artifacts.

The independently signed APK remains the host. This tool never installs, signs,
publishes or uploads arbitrary source files. Cloud publication is the Worker CAS
after verification of the complete descriptor. The OB build uses baseline mode.
"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path, PurePosixPath
import subprocess
import sys
import zipfile
import native_release as native
import apk_catalog as catalog
import live_presentation as presentation
import cloud_encryption as encryption

# Dependencies look up the public entry point at call time, also in CLI mode.
if __name__ == "__main__":
    sys.modules["cloud_release"] = sys.modules[__name__]

from cloud_release_contract import (
    ORIGIN, REPOSITORY, REGISTRY, OBJECT_PREFIX, HEX, SHA, UUID, MODULE_ID, CLOUD_PATH, TASK,
    DEX_ENTRY, DATA_ENTRY, RESOURCE_ENTRY, RESOURCE_PACKAGE, NATIVE_ABI, NATIVE_ABIS,
    NATIVE_ENTRY, NATIVE_MAX_ENTRIES, BOOTSTRAP_LIBRARIES, ARM64_FEATURE_LIBRARIES,
    REQUIRED_FEATURE_LIBRARIES, MAX_ARTIFACT, MAX_SET, ARTIFACT_TOOL, ENCRYPTION_TOOL,
    ARTIFACT_INSPECTOR, MEMBER_INSPECTOR, SDK_INSPECTOR, HOST_EXACT, HOST_PREFIXES,
    DESCRIPTOR_FIELDS, CloudError, MissingObject, NeedsOb, canonical, fingerprint, file_hash,
    run_git, descriptor, validate_previous,
)
from cloud_release_sources import Tree, compare_trees
from cloud_release_registry import safe_cloud_path, parse_registry, order_modules, source_fingerprints
from cloud_release_resources import verify_resource_pack, verify_jar
from cloud_release_native_layout import validate_native_elf_header, native_zip_entries, verify_native_zip32
from cloud_release_archives import validate_set_size, inspect_native_zip, verify_native_zip, inspect_native_host
from cloud_release_storage import R2, gradle_environment, aws_environment
from cloud_release_inspection import (
    ObservedModule, inspect_release_module, inspect_verified_apk, download_released_apk,
    inspect_released_host, validate_class_set,
)
from cloud_release_compiler import compile_modules
from cloud_release_callbacks import (
    NoRedirect, callback_payload, cloud_request, env_checked, ci_identity, number_env,
    job_identity, job_callback,
)
from cloud_release_capabilities import (
    pinned_release_cert, DOWNLOAD_PROOF_MANIFEST_SOURCE, DOWNLOAD_PROOF_CLIENT_SOURCE,
    source_download_proof_version, download_proof_plan_version,
    LIVE_PRESENTATION_CLIENT_SOURCE, LIVE_PRESENTATION_SOCKET_SOURCE,
    source_live_presentation_version, live_presentation_plan, ENCRYPTION_CLIENT_SOURCE,
    source_encryption_version,
)
from cloud_release_baseline import baseline_identity, build_baseline, load_staged_baseline
from cloud_release_update import cloud_ready_fields, build_update


def main(argv=None):
    encryption.capture_secret()
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root",default=".")
    commands=parser.add_subparsers(dest="command",required=True)
    contract=commands.add_parser("contract")
    contract.add_argument("--revision",default="HEAD")
    baseline=commands.add_parser("baseline")
    baseline.add_argument("--output",required=True)
    baseline.add_argument("--skip-tests",action="store_true",help="Skip JVM tests only; artifact verification remains mandatory")
    inspect=commands.add_parser("inspect-local-apk")
    inspect.add_argument("--apk",required=True)
    inspect.add_argument("--revision",default="HEAD")
    inspect_native=commands.add_parser("inspect-native-archive")
    inspect_native.add_argument("--archive",required=True)
    inspect_native.add_argument("--module-id",default="native-features")
    inspect_native.add_argument("--host",action="append",default=[])
    canonical_native=commands.add_parser("canonicalize-native-archive")
    canonical_native.add_argument("--archive",required=True)
    canonical_native.add_argument("--output",required=True)
    canonical_native.add_argument("--aar",action="store_true",help="Take native files from the standard Android library archive")
    canonical_native.add_argument("--module-id",default="native-features")
    commands.add_parser("running")
    commands.add_parser("build")
    commands.add_parser("failed")
    args=parser.parse_args(argv)
    root=Path(args.root).resolve()
    try:
        if args.command=="contract":
            print(Tree(root,args.revision).host_contract())
        elif args.command=="inspect-local-apk":
            tree=Tree(root,args.revision)
            if not native.enabled(tree):
                raise CloudError("Selected source does not support local patches")
            apk=Path(args.apk)
            inventory=native.baseline_inventory(apk,file_hash(apk),tree)
            print(canonical(inventory).decode())
        elif args.command in ("inspect-native-archive","canonicalize-native-archive"):
            registry=parse_registry(json.loads((root/REGISTRY).read_bytes()))
            item=registry.get(args.module_id)
            if item is None or item["kind"]!="native-zip":
                raise CloudError("Unknown native cloud module")
            archive=Path(args.archive)
            if args.command=="canonicalize-native-archive":
                output=Path(args.output)
                if archive.resolve()==output.resolve():
                    raise CloudError("Native archive output must differ from the input")
                output.parent.mkdir(parents=True,exist_ok=True)
                verify_native_zip(archive,output,item["abis"],args.module_id,aar=args.aar)
                archive=output
            paths=inspect_native_zip(archive,item["abis"],args.module_id)
            for host in getattr(args,"host",[]):
                inspect_native_host(Path(host),paths)
            print("Verified native cloud archive: "+", ".join(sorted(paths)))
        elif args.command=="running":
            identity=job_identity()
            if Tree(root,"HEAD").commit!=identity["sha"]:
                raise CloudError("Cloud workflow checkout does not match the reserved source")
            job_callback("running",identity)
        elif args.command=="failed":
            job_callback("failed",job_identity(),error="Falha na compilação ou validação dos módulos em Nuvem.")
        elif args.command=="baseline":
            build_baseline(root,args.output,run_tests=not args.skip_tests)
        else:
            build_update(root)
    except (CloudError,RuntimeError,KeyError,ValueError,OSError,subprocess.SubprocessError,zipfile.BadZipFile) as error:
        # Never print environment values, credentials, raw server payloads or
        # AWS stderr. Git/Gradle command errors retain their own useful log.
        detail=str(error) if isinstance(error,(CloudError,native.NativePatchError,catalog.CatalogError,presentation.PresentationError,encryption.EncryptionError)) else type(error).__name__
        parser.exit(1,"Cloud CI: "+detail+"\n")


if __name__=="__main__":
    main()
