from __future__ import annotations

import struct
import zipfile
import apk_catalog as catalog


def validate_native_elf_header(header, abi):
    """Check dynamic ELF type/class/machine without changing opaque legacy libraries.

    Not a claim about runtime linker compatibility; exact Android API/load and
    JNI compatibility are verified independently on the real artifacts/device.
    """
    from cloud_release import CloudError, NATIVE_ABI

    cls, machine = NATIVE_ABI[abi]
    if (
        len(header) < (64 if cls == 2 else 52)
        or header[:4] != b"\x7fELF"
        or header[4:7] != bytes((cls, 1, 1))
        or struct.unpack_from("<HHI", header, 16)
        != (3, machine, 1)
        or struct.unpack_from(
            "<H", header, 52 if cls == 2 else 40
        )[0]
        != (64 if cls == 2 else 52)
    ):
        raise CloudError(
            "Native cloud library ELF type, class, machine or version mismatch"
        )


def native_zip_entries(archive, abis, module_id=None, canonical=False, aar=False):
    """Return validated native file inventory; names alone are never trusted."""
    from cloud_release import (
        ARM64_FEATURE_LIBRARIES, BOOTSTRAP_LIBRARIES, CloudError, MAX_ARTIFACT, NATIVE_ABI,
        NATIVE_ABIS, NATIVE_ENTRY, NATIVE_MAX_ENTRIES, REQUIRED_FEATURE_LIBRARIES,
    )
    if (not isinstance(abis, list) or not abis or any(a not in NATIVE_ABI for a in abis) or
            len(abis) != len(set(abis))):
        raise CloudError("Invalid native cloud ABI inventory")
    infos=archive.infolist()
    # AAR producer adds standard build metadata, resources and directory
    # records. The distribution archive is strictly native-only.
    if aar:
        infos=[entry for entry in infos if entry.filename.startswith("jni/")]
        dirs={"jni/"}|{f"jni/{a}/" for a in abis}
        for entry in infos:
            if entry.is_dir() and (entry.filename not in dirs or entry.file_size or
                    (entry.external_attr>>16 & 0o170000) not in (0,0o040000)):
                raise CloudError("Unexpected native AAR directory")
        infos=[entry for entry in infos if not entry.is_dir()]
    archive_name=lambda info: "lib/"+info.filename.removeprefix("jni/") if aar else info.filename
    names=[archive_name(entry) for entry in infos]
    if not 1 <= len(names) <= NATIVE_MAX_ENTRIES or len(names)!=len(set(names)):
        raise CloudError("Empty or duplicate native cloud entries")
    if canonical and (names != sorted(names) or any(info.compress_type != zipfile.ZIP_STORED for info in infos)):
        raise CloudError("Published native cloud archive must be canonical and uncompressed")
    if sum(entry.file_size for entry in infos) > MAX_ARTIFACT:
        raise CloudError("Expanded native cloud archive exceeds size budget")
    observed=set()
    for entry in infos:
        name=archive_name(entry)
        match=NATIVE_ENTRY.fullmatch(name)
        mode=entry.external_attr>>16 & 0o170000
        if (not match or len(name)>256 or entry.external_attr&0x10 or entry.is_dir() or mode not in (0,0o100000) or entry.flag_bits&1 or
                entry.orig_filename!=entry.filename or (canonical and
                (entry.flag_bits not in (0,0x800) or entry.extra or entry.comment or entry.compress_size!=entry.file_size))):
            raise CloudError("Invalid native cloud archive entry")
        abi,lib=match.groups()
        if abi not in abis or len(lib[3:-3])>128 or lib in BOOTSTRAP_LIBRARIES or entry.file_size < (64 if NATIVE_ABI[abi][0]==2 else 52):
            raise CloudError("Unexpected ABI, bootstrap or truncated library in native cloud archive")
        observed.add(abi)
    if observed!=set(abis):
        raise CloudError("Native cloud archive missing declared ABI")
    if module_id==catalog.MODULE_ID and set(names)!={f"lib/{abi}/libguarly_security.so" for abi in NATIVE_ABIS}:
        raise CloudError("Security engine must contain exactly its four ABI libraries")
    if module_id!=catalog.MODULE_ID and any(name.endswith("/libguarly_security.so") for name in names):
        raise CloudError("Security engine library must reside in its own cloud module")
    if module_id=="native-features":
        if set(abis)=={"arm64-v8a"}:
            if set(names)!={f"lib/arm64-v8a/{lib}" for lib in ARM64_FEATURE_LIBRARIES}:
                raise CloudError("Retired touch engine must not appear in the ARM64 feature archive")
        elif (not REQUIRED_FEATURE_LIBRARIES.issubset(names) or
              any(f"lib/{abi}/{lib}" in names for abi in abis if abi!="arm64-v8a" for lib in ARM64_FEATURE_LIBRARIES)):
            raise CloudError("Protected native feature engine output is incomplete or has unsupported ARM64-only libraries")
    return infos


def verify_native_zip32(source, archive, infos):
    """Require the strict, single-disk ZIP32 format accepted by the Worker."""
    from cloud_release import CloudError
    if archive.comment:
        raise CloudError("Native ZIP comments are forbidden")
    with source.open("rb") as raw:
        pos=0
        for entry in infos:
            raw.seek(pos)
            header=raw.read(30)
            if len(header)!=30 or entry.header_offset!=pos:
                raise CloudError("Native ZIP local entry layout mismatch")
            sig,ver,flags,method,_,_,crc,comp,size,nlen,xlen=struct.unpack("<IHHHHHIIIHH",header)
            name=entry.filename.encode("ascii")
            if (sig!=0x04034b50 or ver>20 or flags!=entry.flag_bits or method!=0 or
                crc!=entry.CRC or comp!=size or size!=entry.file_size or nlen!=len(name) or
                xlen!=0 or raw.read(nlen)!=name):
                raise CloudError("Native ZIP local/central header mismatch")
            pos+=30+nlen+size
        start=pos
        if archive.start_dir!=start:
            raise CloudError("Native ZIP central directory offset mismatch")
        for entry in infos:
            raw.seek(pos)
            header=raw.read(46)
            if len(header)!=46:
                raise CloudError("Truncated native ZIP central directory")
            sig,_,ver,flags,method,_,_,crc,comp,size,nlen,xlen,clen,disk,_,_,offset=struct.unpack("<IHHHHHHIIIHHHHHII",header)
            name=entry.filename.encode("ascii")
            if (sig!=0x02014b50 or ver>20 or flags!=entry.flag_bits or method!=0 or crc!=entry.CRC or
                comp!=size or size!=entry.file_size or nlen!=len(name) or xlen or clen or disk or
                offset!=entry.header_offset or raw.read(nlen)!=name):
                raise CloudError("Native ZIP central record mismatch")
            pos+=46+nlen
        raw.seek(pos)
        tail=raw.read(22)
        if (len(tail)!=22 or struct.unpack("<IHHHHIIH",tail)!=
                (0x06054b50,0,0,len(infos),len(infos),pos-start,start,0) or raw.read(1)):
            raise CloudError("Native ZIP32 end record mismatch")
