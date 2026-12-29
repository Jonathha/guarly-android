from __future__ import annotations

import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import tempfile
import cloud_encryption as encryption


class R2:
    def __init__(self):
        from cloud_release import CloudError, aws_environment
        explicit=tuple(os.environ.get(name,"") for name in ("FF_CLOUD_R2_ENDPOINT","FF_CLOUD_R2_BUCKET_NAME",
                              "FF_CLOUD_R2_ACCESS_KEY_ID","FF_CLOUD_R2_SECRET_ACCESS_KEY"))
        existing=tuple(os.environ.get(name,"") for name in ("FF_BUILD_R2_ENDPOINT","FF_BUILD_R2_BUCKET_NAME",
                              "FF_BUILD_R2_ACCESS_KEY_ID","FF_BUILD_R2_SECRET_ACCESS_KEY"))
        endpoint,self.bucket,access,secret=explicit if all(explicit) else existing
        if not all((endpoint,self.bucket,access,secret)):
            raise CloudError("Cloud staging bucket credentials are not configured")
        self.environment=aws_environment(access,secret)
        if not re.fullmatch(r"https://[a-f0-9]{32}\.r2\.cloudflarestorage\.com",endpoint) or not re.fullmatch(r"[a-z0-9][a-z0-9-]{1,61}[a-z0-9]",self.bucket):
            raise CloudError("Cloud staging bucket configuration invalid")
        self.aws=["aws","--region","auto","--endpoint-url",endpoint,"--no-cli-pager","s3api"]

    def command(self, op, sha, args=()):
        from cloud_release import CloudError, OBJECT_PREFIX
        if not re.fullmatch(r"[a-f0-9]{64}(?:\.enc1)?",sha):
            raise CloudError("Invalid content object identity")
        return subprocess.run(self.aws+[op,"--bucket",self.bucket,"--key",OBJECT_PREFIX+sha]+list(args),
                              stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,timeout=180,env=self.environment)

    def head(self,sha):
        from cloud_release import CloudError
        completed=self.command("head-object",sha)
        if completed.returncode:
            if re.search(r"\((?:404|NoSuchKey|NotFound)\)",completed.stderr):
                return None
            raise CloudError("Could not verify cloud object presence in R2")
        return json.loads(completed.stdout)

    def readback(self,sha,size,inspect=None,*,encrypted=None):
        from cloud_release import CloudError, HEX, file_hash
        if encrypted is not None and (type(encrypted) is not int or encrypted!=encryption.VERSION):
            raise CloudError("Unsupported cloud module encryption version")
        if not HEX.fullmatch(sha):
            raise CloudError("Invalid content object identity")
        master=encryption.master_key() if encrypted else None
        key=sha+".enc1" if encrypted else sha
        expected=encryption.ciphertext_size(size) if encrypted else size
        with tempfile.TemporaryDirectory() as directory:
            raw=Path(directory)/"artifact.enc" if encrypted else Path(directory)/"artifact.jar"
            completed=self.command("get-object",key,(str(raw),))
            if completed.returncode or not raw.is_file() or raw.stat().st_size!=expected:
                raise CloudError("Cloud artifact read-back did not match size")
            if encrypted:
                copy=Path(directory)/"artifact.jar"
                encryption.decrypt_file(raw,copy,sha,size,master)
            else:
                copy=raw
            if copy.stat().st_size!=size or file_hash(copy)!=sha:
                raise CloudError("Cloud artifact read-back did not match SHA and size")
            if inspect is not None:
                inspect(copy)

    def stage(self,sha,size,artifact=None,inspect=None,content_type="application/java-archive",*,encrypted=None):
        from cloud_release import CloudError, HEX, MissingObject
        if encrypted is not None and (type(encrypted) is not int or encrypted!=encryption.VERSION):
            raise CloudError("Unsupported cloud module encryption version")
        if not HEX.fullmatch(sha):
            raise CloudError("Invalid content object identity")
        # Validate the secret even on the all-reused/no-op path; never fall back
        # to plaintext when encrypted content was requested.
        master=encryption.master_key() if encrypted else None
        key=sha+".enc1" if encrypted else sha
        expected=encryption.ciphertext_size(size) if encrypted else size
        found=self.head(key)
        if found is None:
            if artifact is None:
                raise MissingObject("Previously published cloud artifact is missing")
            with tempfile.TemporaryDirectory() as directory:
                staged=artifact
                if encrypted:
                    staged=Path(directory)/"artifact.enc1"
                    encryption.encrypt_file(artifact,staged,sha,size,master)
                uploaded=self.command("put-object",key,("--body",str(staged),"--if-none-match","*",
                          "--content-type","application/octet-stream" if encrypted else content_type,"--metadata",f"sha256={sha}"))
            if uploaded.returncode and not re.search(r"\((?:412|PreconditionFailed)\)",uploaded.stderr):
                raise CloudError("Cloud artifact upload failed")
        elif found.get("ContentLength") != expected:
            raise CloudError("Existing content object has unexpected size; not overwritten")
        self.readback(sha,size,inspect,**({"encrypted":encrypted} if encrypted else {}))
        return found is None


def gradle_environment():
    # Gradle executes repository build scripts and plugins. It needs the
    # version/host contract and SDK, not callback HMAC, signing or R2 credentials.
    private_names = {
        "FF_CLOUD_CALLBACK_SECRET",
        "FF_BUILD_CALLBACK_SECRET",
        encryption.SECRET,
        "KEYSTORE_PATH",
        "KEYSTORE_BASE64",
        "STORE_PASSWORD",
        "KEY_PASSWORD",
        "KEY_ALIAS",
        "GITHUB_TOKEN",
        "GH_TOKEN",
    }
    private_prefixes = ("AWS_", "FF_CLOUD_R2_", "FF_BUILD_R2_", "ANDROID_KEYSTORE_", "ANDROID_KEY_")
    return {
        key: value
        for key, value in os.environ.items()
        if key not in private_names and not key.startswith(private_prefixes)
    }


def aws_environment(access, secret):
    from cloud_release import gradle_environment

    environment = dict(gradle_environment(), AWS_ACCESS_KEY_ID=access, AWS_SECRET_ACCESS_KEY=secret)
    for name in ("AWS_REQUEST_CHECKSUM_CALCULATION", "AWS_RESPONSE_CHECKSUM_VALIDATION"):
        if name in os.environ:
            environment[name] = os.environ[name]
    return environment
