"""Stage an FF APK under a request-specific immutable key; never promote."""
from hashlib import file_digest
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, build_opener, HTTPRedirectHandler
import json
import os
import re
import subprocess
import sys
import tempfile
import time

from release_ob import normalized_ob, verify_apk_ob
from cloud_release import callback_payload, cloud_ready_fields

ORIGIN = "https://ff-access.primeonmax.workers.dev"
ID = r"[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}"

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

def digest(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()

def callback_error(error):
    ray = error.headers.get("CF-Ray", "")
    ray_info = f"; Ray ID {ray}" if re.fullmatch(r"[0-9a-fA-F]{16}(?:-[A-Z]{3})?", ray) else ""
    reason = "unclassified response"
    if error.code == 403:
        if error.headers.get("CF-Mitigated", "").lower() == "challenge":
            reason = "Cloudflare challenge"
        elif error.headers.get("Content-Type", "").split(";", 1)[0].strip().lower() == "application/json":
            try:
                body = error.read(4097)
                decoded = json.loads(body) if len(body) <= 4096 else None
                if isinstance(decoded, dict) and set(decoded) == {"ok"} and decoded["ok"] is False:
                    reason = "JSON rejection matching the FF Worker response"
            except (OSError, ValueError, RecursionError):
                pass
    return RuntimeError(f"FF callback HTTP {error.code}: {reason}{ray_info}")


def main(phase):
    identity = os.environ["BUILD_ID"]
    run_id = os.environ["GITHUB_RUN_ID"]
    revision = os.environ["GITHUB_SHA"]
    secret = os.environ["FF_BUILD_CALLBACK_SECRET"].encode()
    if (
        phase not in ("ready", "failed", "running")
        or not re.fullmatch(ID, identity)
        or not re.fullmatch(r"[1-9][0-9]{0,15}", run_id)
        or not re.fullmatch(r"[a-f0-9]{40}", revision)
        or len(secret) < 32
        or os.environ["GITHUB_REPOSITORY"] != "Jonathha/guarly-android"
    ):
        raise ValueError("Invalid build callback configuration")
    version = int(os.environ["RELEASE_VERSION_CODE"])
    name = os.environ["RELEASE_VERSION_NAME"]
    if not (702 < version <= 2100000000 and re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9.+_-]{0,63}", name)):
        raise ValueError("Invalid FF release version")
    body = dict(id=identity, runId=int(run_id), sha=revision, phase=phase, code=version, name=name)

    if phase == "ready":
        apk = Path(os.environ["APK_PATH"])
        ob = verify_apk_ob(apk, normalized_ob(os.environ.get("RELEASE_OB_NAME", "")))
        apk_sha = os.environ["APK_SHA256"]
        cert = os.environ["APK_CERT_SHA256"]
        size = apk.stat().st_size
        if not re.fullmatch(r"[a-f0-9]{64}", apk_sha) or not re.fullmatch(r"[a-f0-9]{64}", cert) or digest(apk) != apk_sha or not 0 < size <= 250_000_000:
            raise ValueError("Invalid APK staging metadata")
        # New cloud-capable builds submit the complete, verified baseline
        # descriptor atomically with the official APK ready callback. Legacy
        # builds without a host marker retain the existing protocol.
        body.update(cloud_ready_fields(Path.cwd()))
        endpoint = os.environ["AWS_ENDPOINT_URL_S3"]
        if not re.fullmatch(r"https://[a-f0-9]{32}\.r2\.cloudflarestorage\.com", endpoint):
            raise ValueError("Invalid R2 endpoint")
        bucket = os.environ["R2_APK_BUCKET_NAME"]
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]{1,61}[a-z0-9]", bucket):
            raise ValueError("Invalid R2 bucket")
        key = f"builds/ff/{version}/{identity}/{apk_sha}.apk"
        aws = ["aws", "--region", "auto", "--endpoint-url", endpoint, "--no-cli-pager", "s3api"]
        args = ["--bucket", bucket, "--key", key]
        upload = subprocess.run(aws + ["put-object"] + args + [
            "--body", str(apk), "--if-none-match", "*",
            "--content-type", "application/vnd.android.package-archive",
            "--metadata", f"sha256={apk_sha}",
        ], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, text=True)
        if upload.returncode and "PreconditionFailed" not in upload.stderr:
            raise RuntimeError("R2 refused the staged APK")
        with tempfile.TemporaryDirectory() as temp:
            copy = Path(temp) / "staged.apk"
            subprocess.run(aws + ["get-object"] + args + [str(copy)], stdout=subprocess.DEVNULL, check=True)
            if copy.stat().st_size != size or digest(copy) != apk_sha:
                raise RuntimeError("R2 read-back does not match the APK")
        body.update(updater=1, apkSha256=apk_sha, certSha256=cert, appId="com.jonathha.ffgameoptimizer", size=size, ob=ob)


    # Only the modular ready callback gets bounded retries. Same signed
    # request/body is idempotent at Worker; no duplicate build or release is
    # requested, and a lost response cannot strand a ready-without-baseline.
    attempts = 3 if phase=="ready" and body.get("cloudHostContract") else 1
    for attempt in range(attempts):
        timestamp = str(int(time.time()))
        payload, signature = callback_payload(body, secret, timestamp, "ff-build-v1")
        try:
            response = build_opener(NoRedirect).open(Request(
                ORIGIN + "/api/internal/ff-builds", data=payload, method="POST",
                headers={"User-Agent": "FF-Optimizer-CI/1.0", "Content-Type": "application/json", "X-Ff-Timestamp": timestamp, "X-Ff-Signature": signature},
            ), timeout=90 if attempts>1 else 20)
            with response:
                if response.status != 200 or not json.loads(response.read(4096)).get("ok"):
                    raise RuntimeError("Staging confirmation rejected by panel")
            break
        except HTTPError as error:
            with error:
                if error.code not in (408,425,429,500,502,503,504) or attempt+1>=attempts:
                    raise callback_error(error) from None
        except (URLError, TimeoutError):
            if attempt+1>=attempts:
                raise RuntimeError("FF callback response not confirmed") from None
        time.sleep(attempt+1)
    print(f"FF APK build state recorded: {phase}")

if __name__ == "__main__":
    main(sys.argv[1])
