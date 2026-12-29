from __future__ import annotations

import re
import apk_catalog as catalog
import live_presentation as presentation
import cloud_encryption as encryption


def pinned_release_cert(tree):
    from cloud_release import CloudError, HEX, run_git
    path="keys/signing/release-signing-certificate.sha256"
    if path not in tree.files:
        raise CloudError("APK catalog requires the pinned release certificate fingerprint")
    cert=re.sub(r"[\s:]","",run_git(tree.root,"show",f"{tree.commit}:{path}").decode("ascii")).lower()
    if not HEX.fullmatch(cert):
        raise CloudError("Invalid pinned release certificate fingerprint")
    return cert


DOWNLOAD_PROOF_MANIFEST_SOURCE = "app/src/main/java/com/example/cloud/CloudManifest.kt"
DOWNLOAD_PROOF_CLIENT_SOURCE = "app/src/main/java/com/example/cloud/CloudRequestProof.kt"


def source_download_proof_version(tree):
    """Capability of the pinned installed host, not a client-selected option."""
    from cloud_release import (
        CloudError, DOWNLOAD_PROOF_CLIENT_SOURCE, DOWNLOAD_PROOF_MANIFEST_SOURCE, run_git,
    )
    manifest=DOWNLOAD_PROOF_MANIFEST_SOURCE
    implementation=DOWNLOAD_PROOF_CLIENT_SOURCE in tree.files
    declarations=[]
    if manifest in tree.files:
        source=run_git(tree.root,"show",f"{tree.commit}:{manifest}").decode("utf-8")
        declarations=re.findall(r"^\s*internal\s+const\s+val\s+DOWNLOAD_PROOF_VERSION\s*=\s*([^\r\n]+?)\s*$",source,re.M)
    if not declarations and not implementation:
        return None  # Existing published OB, including older stage8 builds.
    if declarations!=["1"] or not implementation or any(
            tree.files[path][0] not in ("100644","100755")
            for path in (manifest,DOWNLOAD_PROOF_CLIENT_SOURCE)):
        raise CloudError("Incomplete or unsupported installed download proof contract")
    return 1


def download_proof_plan_version(base,prior,head,baseline,current,registry):
    """Never infer or upgrade capability from a newly compiled cloud module."""
    from cloud_release import CloudError, NeedsOb, source_download_proof_version
    source_versions=[source_download_proof_version(tree) for tree in (base,prior,head)]
    if any(value!=source_versions[0] for value in source_versions):
        raise NeedsOb("Installed download proof contract changed")
    expected=source_versions[0]
    if expected is not None and catalog.MODULE_ID not in registry:
        raise CloudError("Download proof requires the registered security module")
    for document in (baseline,current):
        if expected is None:
            if "downloadProofVersion" in document:
                raise CloudError("Legacy OB cannot acquire a download proof capability")
        elif type(document.get("downloadProofVersion")) is not int or document["downloadProofVersion"]!=expected:
            raise CloudError("Worker plan changed the immutable OB download proof capability")
    return expected


LIVE_PRESENTATION_CLIENT_SOURCE = "app/src/main/java/com/example/cloud/CloudLivePresentation.kt"
LIVE_PRESENTATION_SOCKET_SOURCE = "app/src/main/java/com/example/cloud/CloudLiveSocket.kt"


def source_live_presentation_version(tree):
    """The installed host declares the consumer; labels alone cannot enable it."""
    from cloud_release import (
        CloudError, DOWNLOAD_PROOF_MANIFEST_SOURCE, LIVE_PRESENTATION_CLIENT_SOURCE,
        LIVE_PRESENTATION_SOCKET_SOURCE, run_git,
    )
    manifest=DOWNLOAD_PROOF_MANIFEST_SOURCE
    implementations=(LIVE_PRESENTATION_CLIENT_SOURCE,LIVE_PRESENTATION_SOCKET_SOURCE)
    declarations=[]
    if manifest in tree.files:
        source=run_git(tree.root,"show",f"{tree.commit}:{manifest}").decode("utf-8")
        declarations=re.findall(r"^\s*internal\s+const\s+val\s+LIVE_PRESENTATION_VERSION\s*=\s*([^\r\n]+?)\s*$",source,re.M)
    if not declarations and not any(path in tree.files for path in implementations):
        return None
    if declarations!=["1"] or any(path not in tree.files or
            tree.files[path][0] not in ("100644","100755") for path in (manifest,*implementations)):
        raise CloudError("Incomplete or unsupported installed live presentation contract")
    return 1


def live_presentation_plan(base,prior,head,baseline,current,proof_version,registry):
    """Version pinned to OB; content descriptor free to change independently."""
    from cloud_release import CloudError, NeedsOb, source_live_presentation_version
    versions=[source_live_presentation_version(tree) for tree in (base,prior,head)]
    if any(version!=versions[0] for version in versions):
        raise NeedsOb("Installed live presentation contract changed")
    version=versions[0]
    if version is None:
        for document in (baseline,current):
            if "livePresentationVersion" in document or "uiPresentation" in document:
                raise CloudError("Legacy OB cannot acquire a live presentation capability")
        if any(tree.files.get(presentation.SOURCE)!=base.files.get(presentation.SOURCE) for tree in (prior,head)):
            raise NeedsOb("Live presentation data requires a compatible installed OB")
        return None,None,None
    if proof_version!=1 or catalog.MODULE_ID not in registry:
        raise CloudError("Live presentation requires the installed download proof/security contract")
    for tree,document in ((base,baseline),(prior,current)):
        if type(document.get("livePresentationVersion")) is not int or document["livePresentationVersion"]!=version:
            raise CloudError("Worker plan changed the immutable live presentation capability")
        expected=presentation.descriptor(presentation.source_bytes(tree))
        if presentation.validate_descriptor(document.get("uiPresentation"))!=expected:
            raise CloudError("Worker plan live presentation differs from its pinned source")
    data=presentation.source_bytes(head)
    return version,data,presentation.descriptor(data)


ENCRYPTION_CLIENT_SOURCE = "app/src/main/java/com/example/cloud/CloudEncryption.kt"


def source_encryption_version(tree):
    """ encryption must be declared by the pinned installed host itself. """
    from cloud_release import CloudError, DOWNLOAD_PROOF_MANIFEST_SOURCE, ENCRYPTION_CLIENT_SOURCE, run_git
    manifest=DOWNLOAD_PROOF_MANIFEST_SOURCE
    implementation=ENCRYPTION_CLIENT_SOURCE in tree.files
    declarations=[]
    if manifest in tree.files:
        source=run_git(tree.root,"show",f"{tree.commit}:{manifest}").decode("utf-8")
        declarations=re.findall(r"^\s*internal\s+const\s+val\s+CLOUD_ENCRYPTION_VERSION\s*=\s*([^\r\n]+?)\s*$",source,re.M)
    if not declarations and not implementation:
        return None
    if declarations!=[str(encryption.VERSION)] or not implementation or any(
            tree.files[path][0] not in ("100644","100755") for path in (manifest,ENCRYPTION_CLIENT_SOURCE)):
        raise CloudError("Incomplete or unsupported installed module encryption contract")
    return encryption.VERSION
