from __future__ import annotations

import os
from pathlib import Path, PurePosixPath
import re
import tempfile
import native_release as native
import apk_catalog as catalog
import live_presentation as presentation
import cloud_encryption as encryption


def cloud_ready_fields(root):
    from cloud_release import CloudError, load_staged_baseline
    host=os.environ.get("FF_CLOUD_HOST_CONTRACT","")
    if not host:
        return {} # Legacy APK build callback.
    document=load_staged_baseline(root,os.environ["FF_CLOUD_BASELINE_PATH"])
    result={"cloudHostContract":host,"cloudModules":document["modules"]}
    if "localPatches" in document:
        result["localPatches"]=document["localPatches"]
    if "apkCatalog" in document:
        result["apkCatalog"]=document["apkCatalog"]
    if "downloadProofVersion" in document:
        if "apkCatalog" not in document or type(document["downloadProofVersion"]) is not int or document["downloadProofVersion"]!=1:
            raise CloudError("Staged baseline download proof capability is invalid")
        result["downloadProofVersion"]=document["downloadProofVersion"]
    if "livePresentationVersion" in document:
        result["livePresentationVersion"]=document["livePresentationVersion"]
        result["uiPresentation"]=document["uiPresentation"]
    return result


def build_update(root):
    from cloud_release import (
        CloudError, MissingObject, NeedsOb, R2, SHA, Tree, cloud_request, compare_trees,
        compile_modules, download_proof_plan_version, download_released_apk, env_checked,
        gradle_environment, inspect_release_module, inspect_verified_apk, job_callback,
        job_identity, live_presentation_plan, number_env, pinned_release_cert,
        source_encryption_version,
    )
    identity=job_identity()
    base_sha=env_checked("FF_CLOUD_BASE_SHA",SHA)
    prior_sha=env_checked("FF_CLOUD_PRIOR_SOURCE_SHA",SHA)
    if Tree(root,"HEAD").commit!=identity["sha"]:
        raise CloudError("Cloud workflow checkout does not match the reserved source commit")
    base,prior,head=(Tree(root,rev) for rev in (base_sha,prior_sha,identity["sha"]))
    # Compare native contract before the expensive Gradle build/R2 access.
    try:
        if any(t.host_contract()!=identity["hostContract"] for t in (base,prior,head)):
            raise NeedsOb("Native source/build contract differs from the released OB")
        plan=cloud_request("plan",identity,retry=True)
        baseline,current=plan.get("base"),plan.get("prior")
        if not isinstance(baseline,dict) or not isinstance(current,dict) or baseline.get("sourceCommit")!=base_sha or current.get("sourceCommit")!=prior_sha:
            raise CloudError("Worker plan changed from reserved source revisions")
        registry,reuse,build,removed=compare_trees(base,prior,head,identity["hostContract"],baseline.get("modules"),current.get("modules"))
        proof_version=download_proof_plan_version(base,prior,head,baseline,current,registry)
        encryption_version=source_encryption_version(head)
        if encryption_version is not None:
            if proof_version!=1 or catalog.MODULE_ID not in registry:
                raise CloudError("Encrypted modules require the installed security/download proof contract")
            encryption.master_key()
        live_version,live_data,live_descriptor=live_presentation_plan(
            base,prior,head,baseline,current,proof_version,registry)
        has_local_patches=native.enabled(head)
        if has_local_patches:
            native.validate_inventory(current.get("localPatches"),native.validate_inventory(baseline.get("localPatches"),expected_slots=native.registered_slots(base)),expected_slots=native.registered_slots(head))
        elif baseline.get("localPatches") is not None or current.get("localPatches") is not None:
            raise CloudError("Selected legacy OB cannot publish local patches")
    except NeedsOb:
        job_callback("ob_required",identity,error="O código nativo mudou ou não contém a base compatível. Gere uma nova OB.")
        print("Cloud update requires a new OB; no module compiled or uploaded")
        return
    # Compile against the selected official OB metadata, not the default
    # versionCode, so host BuildConfig constants cannot drift.
    version=number_env("FF_CLOUD_BASE_VERSION_CODE",703,2100000000)
    name=baseline.get("versionName")
    if baseline.get("versionCode")!=version or not isinstance(name,str) or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9.+_-]{0,63}",name):
        raise CloudError("Worker plan omitted or changed official OB version metadata")
    catalog_descriptor=None
    if catalog.MODULE_ID in registry:
        catalog_descriptor=catalog.validate_descriptor(baseline.get("apkCatalog"))
        if current.get("apkCatalog")!=catalog_descriptor:
            raise CloudError("Cloud update changed the immutable official APK catalog")
        cert=pinned_release_cert(base)
        if baseline.get("certSha256")!=cert:
            raise CloudError("Worker plan certificate differs from pinned official certificate")
        catalog_expected=catalog.identity(version,identity["baseApkSha256"],
                                          baseline.get("apkSizeBytes"),cert)
    elif baseline.get("apkCatalog") is not None or current.get("apkCatalog") is not None:
        raise CloudError("Legacy OB has no APK catalog contract")
    os.environ["RELEASE_VERSION_CODE"]=str(version)
    os.environ["RELEASE_VERSION_NAME"]=name
    # An identical revision still undergoes read-back and callback CAS. Worker
    # makes the authoritative no-change decision on complete module descriptors.
    audit_reused_change=not build and sorted(reuse.values(),key=lambda item:item["id"])!=sorted(current["modules"],key=lambda item:item["id"])
    with tempfile.TemporaryDirectory() as td:
        official=None
        def apk_provider():
            nonlocal official
            if official is None:
                official=download_released_apk(identity,version,Path(td)/"official.apk")
            return official,identity["baseApkSha256"]
        def inspect_host_abi(classes,refs,observed):
            apk,sha=apk_provider()
            inspect_verified_apk(apk,sha,classes,refs,observed)
        bucket=R2()
        if catalog_descriptor is not None:
            try:
                catalog.readback(catalog_descriptor,catalog_expected,bucket)
            except MissingObject:
                official_apk,_=apk_provider()
                catalog.stage(official_apk,catalog_expected,bucket,td,
                              expected_descriptor=catalog_descriptor)
        if live_version is not None:
            if live_descriptor==current["uiPresentation"]:
                try:
                    presentation.readback(live_descriptor,bucket)
                except MissingObject:
                    presentation.stage(live_data,bucket,td)
            else:
                presentation.stage(live_data,bucket,td)
        # Build and verify both full inventories before the single CAS callback.
        local_patches=native.compile_inventory(root,baseline.get("localPatches"),current.get("localPatches"),
              base,prior,head,bucket,apk_provider,build_env=gradle_environment()) if has_local_patches else None
        modules=compile_modules(root,registry,reuse,build,bucket,inspect=inspect_release_module,
                               inspect_host_abi=inspect_host_abi,audit_reused_change=audit_reused_change,encryption_version=encryption_version)
    job_callback("ready",identity,modules=modules,local_patches=local_patches,apk_catalog=catalog_descriptor,
                 download_proof_version=proof_version,live_presentation_version=live_version,
                 ui_presentation=live_descriptor)
    print(f"Cloud compare complete: {len(build)} rebuilt, {len(reuse)} reused, {len(removed)} removed")
