from __future__ import annotations

import hashlib
import hmac
import json
import os
import re
import time
from urllib.error import HTTPError, URLError
from urllib.request import HTTPRedirectHandler, Request, build_opener
import apk_catalog as catalog
import live_presentation as presentation


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs):
        return None


def callback_payload(body,secret,timestamp,domain="ff-cloud-v1"):
    from cloud_release import CloudError, canonical
    if domain not in ("ff-cloud-v1","ff-build-v1"):
        raise CloudError("Unknown CI callback HMAC domain")
    raw=canonical(body)
    signature=hmac.new(secret,domain.encode()+b"\n"+timestamp.encode()+b"\n"+raw,hashlib.sha256).hexdigest()
    return raw,signature


def cloud_request(path,body,*,retry=False):
    from cloud_release import CloudError, NoRedirect, ORIGIN, REPOSITORY, callback_payload
    if path not in ("plan","callback"):
        raise CloudError("Unknown cloud CI operation")
    secret=os.environ["FF_CLOUD_CALLBACK_SECRET"].encode()
    if len(secret)<32 or os.environ.get("GITHUB_REPOSITORY") != REPOSITORY:
        raise CloudError("Cloud callback configuration invalid")
    for attempt in range(3 if retry else 1):
        timestamp=str(int(time.time()))
        raw,sign=callback_payload(body,secret,timestamp)
        request=Request(ORIGIN+"/api/cloud-update/internal/"+path,data=raw,method="POST",
                        headers={"Content-Type":"application/json","User-Agent":"Guarly-CI/1.0",
                                 "X-FF-Timestamp":timestamp,"X-FF-Signature":sign})
        try:
            with build_opener(NoRedirect).open(request,timeout=30) as response:
                data=response.read(512_001)
                if response.status!=200 or len(data)>512_000:
                    raise CloudError("Cloud Worker returned invalid response")
                result=json.loads(data)
                if not isinstance(result,dict) or result.get("ok") is not True:
                    raise CloudError("Cloud Worker did not accept operation")
                return result
        except HTTPError as e:
            status=e.code
            e.close()
            if status not in (408,425,429,500,502,503,504) or attempt+1 >= (3 if retry else 1):
                raise CloudError(f"Cloud Worker rejected {path}: HTTP {status}") from None
        except (URLError,TimeoutError):
            if attempt+1 >= (3 if retry else 1):
                raise CloudError(f"Cloud Worker did not confirm {path}") from None
        time.sleep(attempt+1)
    raise CloudError("Cloud callback was not confirmed")


def env_checked(key,pattern):
    from cloud_release import CloudError
    value=os.environ[key]
    if not pattern.fullmatch(value):
        raise CloudError(f"Invalid cloud CI field: {key}")
    return value


def ci_identity():
    from cloud_release import CloudError, REPOSITORY, env_checked
    if os.environ.get("GITHUB_REPOSITORY") != REPOSITORY:
        raise CloudError("Not the official FF repository")
    return int(env_checked("GITHUB_RUN_ID",re.compile(r"[1-9][0-9]{0,15}")))


def number_env(key, minimum, maximum):
    from cloud_release import CloudError

    raw = os.environ[key]
    if (
        not re.fullmatch(r"[0-9]{1,16}", raw)
        or not minimum <= int(raw) <= maximum
    ):
        raise CloudError(f"Invalid cloud CI field: {key}")
    return int(raw)


def job_identity():
    from cloud_release import HEX, SHA, UUID, env_checked, number_env

    return dict(
        id=env_checked("FF_CLOUD_REQUEST_ID", UUID),
        sha=env_checked("FF_CLOUD_SOURCE_SHA", SHA),
        baseBuildId=env_checked("FF_CLOUD_BASE_BUILD_ID", UUID),
        baseApkSha256=env_checked("FF_CLOUD_BASE_APK_SHA256", HEX),
        hostContract=env_checked("FF_CLOUD_HOST_CONTRACT", HEX),
        expectedGeneration=number_env(
            "FF_CLOUD_EXPECTED_GENERATION", 0, 2**53 - 1
        ),
    )


def job_callback(phase,identity,*,modules=None,local_patches=None,apk_catalog=None,download_proof_version=None,live_presentation_version=None,ui_presentation=None,error=None):
    from cloud_release import CloudError, ci_identity, cloud_request
    data=dict(identity,runId=ci_identity(),phase=phase)
    if modules is not None:
        data["modules"]=modules
    if local_patches is not None:
        data["localPatches"]=local_patches
    if apk_catalog is not None:
        data["apkCatalog"]=apk_catalog
    if download_proof_version is not None:
        if (type(download_proof_version) is not int or download_proof_version!=1 or phase!="ready" or
                apk_catalog is None or not modules or not any(item["id"]==catalog.MODULE_ID for item in modules)):
            raise CloudError("Invalid download proof capability in cloud callback")
        data["downloadProofVersion"]=download_proof_version
    if live_presentation_version is not None or ui_presentation is not None:
        if (type(live_presentation_version) is not int or live_presentation_version!=1 or
                download_proof_version!=1 or phase!="ready" or apk_catalog is None or ui_presentation is None):
            raise CloudError("Invalid live presentation capability in cloud callback")
        data["livePresentationVersion"]=live_presentation_version
        data["uiPresentation"]=presentation.validate_descriptor(ui_presentation)
    if error:
        data["error"]=error
    return cloud_request("callback",data,retry=True)
