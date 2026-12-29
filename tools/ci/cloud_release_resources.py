from __future__ import annotations

import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import tempfile
import shutil
import zipfile


def verify_resource_pack(data):
    """Check the real AAPT2 resource table; this archive is never installed.
    Its bytes are authenticated by the outer signed cloud artifact manifest.
    """
    from cloud_release import CloudError, MAX_ARTIFACT, RESOURCE_PACKAGE

    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        infos = archive.infolist()
        names = [item.filename for item in infos]
        if not {"AndroidManifest.xml", "resources.arsc"}.issubset(names) or len(
            names
        ) != len(set(names)):
            raise CloudError("Invalid compiled cloud resource table")
        if sum(item.file_size for item in infos) > MAX_ARTIFACT:
            raise CloudError("Expanded cloud resources exceed artifact budget")
        for item in infos:
            name = item.filename
            if (item.external_attr >> 16) & 0o170000 == 0o120000:
                raise CloudError("Cloud resources cannot contain symbolic links")
            if name in ("AndroidManifest.xml", "resources.arsc"):
                continue
            # Allow actual Android resources only. There is no classloader or
            # installer entry in this nested resource table.
            if (
                not re.fullmatch(r"res/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)+", name)
                or any(part in (".", "..") for part in PurePosixPath(name).parts)
                or name.lower().endswith((".dex", ".so", ".jar", ".apk", ".class"))
            ):
                raise CloudError("Non-resource payload in cloud resource archive")
        if archive.testzip() is not None:
            raise CloudError("Cloud resource archive failed CRC verification")
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    aapt = sdk / "build-tools/36.1.0/aapt2"
    with tempfile.TemporaryDirectory() as directory:
        file = Path(directory) / "resources.apk"
        file.write_bytes(data)
        manifest = subprocess.run(
            [str(aapt), "dump", "xmltree", str(file), "--file", "AndroidManifest.xml"],
            check=True,
            stdout=subprocess.PIPE,
            text=True,
        ).stdout
        elements = set(re.findall(r"^\s*E: ([A-Za-z-]+)", manifest, re.M))
        if (
            not re.search(r'A: package="' + re.escape(RESOURCE_PACKAGE) + r'"', manifest)
            or not re.search(r"hasCode\(0x[0-9a-fA-F]+\)=false", manifest)
            or elements - {"manifest", "uses-sdk", "application"}
        ):
            raise CloudError("Cloud resources must have a resource-only manifest")
        subprocess.run(
            [str(aapt), "dump", "resources", str(file)],
            check=True,
            stdout=subprocess.DEVNULL,
        )


def verify_jar(source, output):
    """Canonicalize compiled DEX, declarative JSON and the compiled UI resource table."""
    from cloud_release import (
        CloudError, DATA_ENTRY, DEX_ENTRY, MAX_ARTIFACT, RESOURCE_ENTRY, file_hash,
        verify_resource_pack,
    )
    if not source.is_file() or source.is_symlink() or not 0 < source.stat().st_size <= MAX_ARTIFACT:
        raise CloudError("The declared Gradle task did not produce a valid module artifact")
    with zipfile.ZipFile(source) as jar:
        infos = jar.infolist()
        names = [info.filename for info in infos]
        if "classes.dex" not in names or len(set(names)) != len(names) or not names:
            raise CloudError("Invalid or duplicate module DEX entries")
        dex_names=[name for name in names if DEX_ENTRY.fullmatch(name)]
        if any(not (DEX_ENTRY.fullmatch(name) or DATA_ENTRY.fullmatch(name) or name==RESOURCE_ENTRY) for name in names):
            raise CloudError("Cloud module must contain compiled DEX and supported resources, not source or native payloads")
        if any((info.external_attr>>16)&0o170000 == 0o120000 for info in infos):
            raise CloudError("Cloud module cannot contain symbolic link entries")
        if sum(info.file_size for info in infos) > MAX_ARTIFACT:
            raise CloudError("Compiled cloud module exceeds size budget")
        indexes = [1 if n == "classes.dex" else int(n[7:-4]) for n in dex_names]
        if sorted(indexes) != list(range(1,len(indexes)+1)):
            raise CloudError("Module DEX entries are not contiguous")
        with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_STORED) as clean:
            for name in sorted(names):
                entry = zipfile.ZipInfo(name,date_time=(1980,1,1,0,0,0))
                entry.compress_type=zipfile.ZIP_STORED
                entry.external_attr=0o100644<<16
                entry.create_system=3
                entry.file_size=jar.getinfo(name).file_size
                with jar.open(name) as f, clean.open(entry,"w") as target:
                    if DEX_ENTRY.fullmatch(name):
                        header=f.read(112)
                        if len(header)<112 or not re.fullmatch(rb"dex\n0[0-9]{2}\0",header[:8]):
                            raise CloudError("Gradle produced invalid DEX data")
                        target.write(header)
                        shutil.copyfileobj(f,target,65536)
                    elif name==RESOURCE_ENTRY:
                        data=f.read()
                        verify_resource_pack(data)
                        target.write(data)
                    else:
                        # JSON is declarative module-owned data loaded through
                        # the classloader; exact bytes are retained.
                        data=f.read()
                        try:
                            def invalid_constant(_):
                                raise ValueError("Non-standard JSON constant")
                            json.loads(data.decode("utf-8"),parse_constant=invalid_constant)
                        except (UnicodeDecodeError,ValueError,RecursionError) as error:
                            raise CloudError("Invalid declarative module JSON: "+name) from error
                        target.write(data)
    if not 0 < output.stat().st_size <= MAX_ARTIFACT:
        raise CloudError("Canonical module size invalid")
    return file_hash(output),output.stat().st_size
