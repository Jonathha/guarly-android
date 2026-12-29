from __future__ import annotations

import json
import os
from pathlib import Path, PurePosixPath
import tempfile
import native_release as native
import apk_catalog as catalog
import live_presentation as presentation
import cloud_encryption as encryption


def baseline_identity(root):
    from cloud_release import (
        CloudError, HEX, SHA, Tree, UUID, ci_identity, env_checked, number_env,
        pinned_release_cert, source_download_proof_version, source_encryption_version,
        source_live_presentation_version,
    )
    source=env_checked("GITHUB_SHA",SHA)
    tree=Tree(root,"HEAD")
    if tree.commit!=source:
        raise CloudError("Official APK source does not match the checked-out Git commit")
    host=env_checked("FF_CLOUD_HOST_CONTRACT",HEX)
    if tree.host_contract()!=host:
        raise CloudError("The official APK and cloud module host contract differ")
    result=dict(id=env_checked("BUILD_ID",UUID),runId=ci_identity(),sha=source,hostContract=host,
                apkSha256=env_checked("APK_SHA256",HEX),
                versionCode=number_env("RELEASE_VERSION_CODE",703,2100000000))
    # Existing build/OB protocol is unchanged unless the source explicitly
    # registers a catalog-consuming module. The proof capability additionally
    # requires the installed host marker and implementation in the pinned tree.
    registry=tree.registry()
    proof_version=source_download_proof_version(tree)
    encryption_version=source_encryption_version(tree)
    if encryption_version is not None:
        if proof_version!=1 or catalog.MODULE_ID not in registry:
            raise CloudError("Encrypted modules require the installed security/download proof contract")
        # Internal staged baseline identity; callbacks carry the per-module field.
        result["moduleEncryptionVersion"]=encryption_version
    live_version=source_live_presentation_version(tree)
    if live_version is not None and (proof_version!=1 or catalog.MODULE_ID not in registry):
        raise CloudError("Installed live presentation requires the download proof/security contract")
    if live_version is not None:
        # Fail before build if the source is absent or malformed.
        presentation.source_bytes(tree)
        result["livePresentationVersion"]=live_version
    if proof_version is not None and catalog.MODULE_ID not in registry:
        raise CloudError("Installed download proof requires the registered security module")
    if catalog.MODULE_ID in registry:
        cert=env_checked("APK_CERT_SHA256",HEX)
        if cert!=pinned_release_cert(tree):
            raise CloudError("Verified APK certificate differs from pinned fingerprint")
        result["certSha256"]=cert
        result["apkSizeBytes"]=number_env("APK_SIZE_BYTES",1,catalog.MAX_APK_BYTES)
        if proof_version is not None:
            result["downloadProofVersion"]=proof_version
    return result


def build_baseline(root,filename,*,run_tests=True):
    from cloud_release import (
        R2, Tree, baseline_identity, canonical, compile_modules, inspect_release_module,
        inspect_verified_apk, order_modules, source_fingerprints,
    )
    identity=baseline_identity(root)
    tree=Tree(root,identity["sha"])
    registry=tree.registry()
    source_fingerprints(tree,registry) # verify full registry and source closure
    live_data=presentation.source_bytes(tree) if identity.get("livePresentationVersion")==1 else None
    apk=Path(os.environ["APK_PATH"])
    local_patches=native.baseline_inventory(apk,identity["apkSha256"],tree) if native.enabled(tree) else None
    encryption_version=identity.get("moduleEncryptionVersion")
    if encryption_version is not None:
        encryption.master_key()
    bucket=R2()
    modules=compile_modules(root,registry,{},order_modules(registry),bucket,inspect=inspect_release_module,encryption_version=encryption_version,
                            inspect_host_abi=lambda classes,refs,observed:inspect_verified_apk(apk,identity["apkSha256"],classes,refs,observed),
                            run_tests=run_tests)
    document=dict(identity,modules=modules)
    if catalog.MODULE_ID in registry:
        expected=catalog.identity(identity["versionCode"],identity["apkSha256"],
                                  identity["apkSizeBytes"],identity["certSha256"])
        with tempfile.TemporaryDirectory() as directory:
            document["apkCatalog"]=catalog.stage(apk,expected,bucket,directory)
    if live_data is not None:
        with tempfile.TemporaryDirectory() as directory:
            document["uiPresentation"]=presentation.stage(live_data,bucket,directory)
    if local_patches is not None:
        document["localPatches"]=local_patches
    path=Path(filename)
    path.parent.mkdir(parents=True,exist_ok=True)
    temporary=path.with_suffix(".part")
    temporary.write_bytes(canonical(document))
    temporary.replace(path)
    print(f"Staged and verified {len(modules)} baseline cloud modules")


def load_staged_baseline(root,filename,expected=None):
    from cloud_release import CloudError, Tree, baseline_identity, validate_previous
    expected=baseline_identity(root) if expected is None else expected
    document=json.loads(Path(filename).read_bytes())
    tree=Tree(root,expected["sha"])
    has_local_patches=native.enabled(tree)
    fields={"modules","localPatches"} if has_local_patches else {"modules"}
    registry=tree.registry()
    if catalog.MODULE_ID in registry:
        fields.add("apkCatalog")
    if "livePresentationVersion" in expected:
        fields.add("uiPresentation")
    if not isinstance(document,dict) or set(document)!=set(expected)|fields or any(document[key]!=value for key,value in expected.items()):
        raise CloudError("Staged cloud baseline identity differs from the verified APK")
    if "downloadProofVersion" in document and (catalog.MODULE_ID not in registry or
            type(document["downloadProofVersion"]) is not int or document["downloadProofVersion"]!=1):
        raise CloudError("Staged baseline download proof capability is invalid")
    if "livePresentationVersion" in document:
        if (type(document["livePresentationVersion"]) is not int or document["livePresentationVersion"]!=1 or
                document.get("downloadProofVersion")!=1 or catalog.MODULE_ID not in registry):
            raise CloudError("Staged baseline live presentation capability is invalid")
        if presentation.validate_descriptor(document["uiPresentation"])!=presentation.descriptor(presentation.source_bytes(tree)):
            raise CloudError("Staged live presentation differs from pinned source")
    validate_previous(document["modules"],registry,expected.get("moduleEncryptionVersion"))
    if catalog.MODULE_ID in registry:
        catalog.validate_descriptor(document["apkCatalog"])
    if has_local_patches:
        native.validate_inventory(document["localPatches"],expected_slots=native.registered_slots(tree))
    return document
