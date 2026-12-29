from __future__ import annotations

from pathlib import Path, PurePosixPath
import zipfile


def validate_set_size(items):
    from cloud_release import CloudError, MAX_SET
    sizes={}
    kinds={}
    representations={}
    for item in items:
        sha,size=item["sha256"],item["sizeBytes"]
        if sha in sizes and sizes[sha]!=size:
            raise CloudError("Conflicting sizes for the same artifact digest")
        kind=item.get("kind")
        if sha in kinds and (kinds[sha]!=kind or kind=="native-zip"):
            raise CloudError("Incompatible module kinds or duplicate native artifact digest")
        representation=item.get("encrypted")
        if sha in representations and representations[sha]!=representation:
            raise CloudError("Conflicting encryption representations for the same artifact digest")
        representations[sha]=representation
        kinds[sha]=kind
        sizes[sha]=size
    if sum(sizes.values())>MAX_SET:
        raise CloudError("Cloud module set exceeds total unique artifact size")


def inspect_native_zip(source, abis, module_id=None, output=None, aar=False):
    """Verify paths, expanded bytes and ELF headers; optionally canonicalize.

    Published R2 read-back is always canonical and validated again. Build
    inputs may be compressed because the canonical output is what we sign.
    """
    from cloud_release import (
        CloudError, MAX_ARTIFACT, NATIVE_ENTRY, native_zip_entries, validate_native_elf_header,
        verify_native_zip32,
    )
    if not source.is_file() or source.is_symlink() or not 0 < source.stat().st_size <= MAX_ARTIFACT:
        raise CloudError("The declared task did not produce a native cloud archive")
    if aar and output is None:
        raise CloudError("AAR input must be converted to a standalone native ZIP")
    archive_name=lambda info: "lib/"+info.filename.removeprefix("jni/") if aar else info.filename
    with zipfile.ZipFile(source) as archive:
        infos=native_zip_entries(archive,abis,module_id,canonical=output is None,aar=aar)
        if output is None:
            verify_native_zip32(source,archive,infos)
        clean=zipfile.ZipFile(output,"w",compression=zipfile.ZIP_STORED,allowZip64=False) if output is not None else None
        try:
            for info in sorted(infos,key=archive_name):
                name=archive_name(info)
                abi=NATIVE_ENTRY.fullmatch(name).group(1)
                with archive.open(info) as stream:
                    header=stream.read(64)
                    validate_native_elf_header(header,abi)
                    copied=len(header)
                    target=None
                    if clean is not None:
                        entry=zipfile.ZipInfo(name,date_time=(1980,1,1,0,0,0))
                        entry.compress_type=zipfile.ZIP_STORED
                        entry.external_attr=0o100644<<16
                        entry.create_system=3
                        entry.file_size=info.file_size
                        target=clean.open(entry,"w")
                    try:
                        if target is not None:
                            target.write(header)
                        while chunk:=stream.read(65536):
                            copied+=len(chunk)
                            if copied>info.file_size or copied>MAX_ARTIFACT:
                                raise CloudError("Expanded native library exceeds declared size")
                            if target is not None:
                                target.write(chunk)
                        if copied!=info.file_size:
                            raise CloudError("Native library has incomplete bytes")
                    finally:
                        if target is not None:
                            target.close()
        finally:
            if clean is not None:
                clean.close()
    if output is not None and not 0 < output.stat().st_size <= MAX_ARTIFACT:
        raise CloudError("Canonical native cloud archive size invalid")
    return frozenset(archive_name(entry) for entry in infos)


def verify_native_zip(source, output, abis, module_id=None, aar=False):
    from cloud_release import file_hash, inspect_native_zip
    inspect_native_zip(source,abis,module_id,output,aar=aar)
    return file_hash(output),output.stat().st_size


def inspect_native_host(apk, native_paths):
    """Prove engines are absent and trusted pre-license roots remain installed."""
    from cloud_release import (
        BOOTSTRAP_LIBRARIES,
        CloudError,
        NATIVE_ABIS,
        validate_native_elf_header,
    )

    library_names = {PurePosixPath(path).name for path in native_paths}
    with zipfile.ZipFile(apk) as archive:
        duplicates = {
            entry.filename
            for entry in archive.infolist()
            if entry.filename.startswith("lib/")
            and PurePosixPath(entry.filename).name in library_names
        }
        if duplicates:
            raise CloudError(
                "Protected native engine duplicated in the APK-base: "
                + ", ".join(sorted(duplicates))
            )
        names = set(archive.namelist())
        required = {
            f"lib/{abi}/{lib}"
            for abi in NATIVE_ABIS
            for lib in BOOTSTRAP_LIBRARIES
        }
        if not required.issubset(names):
            raise CloudError(
                "APK-base is missing pre-license native trust roots"
            )
        for path in sorted(required):
            with archive.open(path) as stream:
                validate_native_elf_header(stream.read(64), path.split("/")[1])
