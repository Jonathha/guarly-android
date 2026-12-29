"""Build compatible corrections to explicit local slots, anchored to one signed OB.

The registry is a contract of the installed loader. Only the visual Rust implementation
of key_ui, the two registered fonts, startup presentation and bounded integrity marker data
are replaceable; JNI, dependencies, loader, credentials and integrity logic are not. Descriptions are immutable, complete inventories; baseline bytes are never sent to R2.
"""
from __future__ import annotations

import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
import zipfile

REGISTRY = "cloud/local-patches.json"
TOOL = "tools/ci/native_release.py"
ABI = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40), "x86": (1, 3), "x86_64": (2, 62)}
ABIS = sorted(ABI)
PATHS = ["app/src/main/rust/key_ui/src/ui.rs", "app/src/main/rust/key_ui/src/ui/"]
HOST_PATHS = ["app/src/main/rust/key_ui/src/draw.rs", "app/src/main/rust/key_ui/src/ui/constants.rs"]
KEY_UI_LIBRARY = "libkey_ui.so"
KEY_UI_ID = "key-ui"
KIND = "native-so"
MAX_NATIVE = 250_000_000
MAX_FONT = 4_000_000
FONTS = {"update-body-font":"chakra_petch_semibold.ttf", "update-heading-font":"oxanium_bold.ttf"}
FONT_PATHS = {id:"app/src/main/res/font/"+name for id,name in FONTS.items()}
STARTUP_ID = "startup-presentation"
STARTUP_ENTRY = "assets/guarly-local/startup-presentation.json"
STARTUP_PATH = "app/src/main/" + STARTUP_ENTRY
STARTUP_ARTIFACT = "startup-presentation.json"
MAX_STARTUP = 8192
SIGNALS_ID = "integrity-signals"
SIGNALS_ENTRY = "assets/guarly-local/integrity-signals.json"
SIGNALS_PATH = "app/src/main/" + SIGNALS_ENTRY
SIGNALS_ARTIFACT = "integrity-signals.json"
MAX_SIGNALS = 8192
ROOT_PREFIXES = ("/system/bin/", "/system/xbin/", "/system/app/", "/sbin/", "/vendor/bin/", "/product/bin/", "/data/adb/")
ROOT_PATH_SEGMENT = re.compile(r"[A-Za-z0-9_.-]+")
ROOT_BASELINE = ("/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su", "/product/bin/su",
                 "/system/xbin/daemonsu", "/system/app/Superuser.apk", "/data/adb/magisk", "/data/adb/ksu",
                 "/data/adb/ap", "/sbin/.magisk")
STARTUP_RANGES = {
    "schema": (1,2), "updateWidthDp": (360,560), "updateButtonRadiusDp": (8,24),
    "updateFadeInMs": (80,400), "updateFadeOutMs": (60,250), "updateFadeDelayMs": (0,150),
    "cloudWidthDp": (360,560), "cloudCardRadiusDp": (14,36), "cloudProgressMs": (100,500),
    "cloudEntranceMs": (100,500), "sessionButtonRadiusDp": (8,24), "sessionButtonHeightDp": (48,64),
    "offlinePulseMs": (1000,4000), "offlineWaitingMs": (500,1800),
    "neutralWidthDp": (360,560), "neutralShowFadeMs": (80,400), "neutralHideFadeMs": (60,250),
    "keyWidthDp": (360,560), "keyPhaseFadeMs": (100,500), "keyCardRadiusDp": (14,36),
    "keyButtonRadiusDp": (8,24), "keyButtonHeightDp": (48,64), "keyErrorEnterMs": (80,500),
    "keyErrorExitMs": (80,500),
}
ACCESS_PRESENTATION_RANGES = {
    "accessMaxWidthDp": (360,560),
    "accessCardRadiusDp": (8,24),
    "accessNormalCardHeightDp": (96,120),
    "accessCompactCardHeightDp": (72,85),
    "accessButtonRadiusDp": (8,24),
    "accessButtonHeightDp": (48,64),
    "accessEntranceMs": (100,500),
    "accessSelectionMs": (80,300),
}
STARTUP_V2_RANGES = STARTUP_RANGES | ACCESS_PRESENTATION_RANGES
STARTUP_FIELD = re.compile(rb'[ \t\r\n]*"([A-Za-z][A-Za-z0-9]*)"[ \t\r\n]*:[ \t\r\n]*(0|[1-9][0-9]*)[ \t\r\n]*([,}])')
LEGACY_SLOTS = frozenset({(KEY_UI_ID,abi) for abi in ABIS} | {(id,"any") for id in FONTS})
STARTUP_SLOTS = LEGACY_SLOTS | {(STARTUP_ID,"any")}
SLOTS = STARTUP_SLOTS | {(SIGNALS_ID,"any")}
HEX = re.compile(r"[a-f0-9]{64}")
REQUIRED_SYMBOLS = frozenset("Java_com_example_license_RustKeyUi_native" + token for token in
                             ("Create", "Destroy", "Frame", "SetTheme", "SetState"))
DESCRIPTOR_KEYS = {"id", "kind", "abi", "baseSha256", "sha256", "sizeBytes"}
LEGACY_REGISTRY = {"schemaVersion": 1, "slots": [
    {"id": KEY_UI_ID, "kind": KIND, "artifact": KEY_UI_LIBRARY, "abis": ABIS, "sourcePaths": PATHS, "task":":app:stripReleaseDebugSymbols", "apkEntry":"lib/{abi}/libkey_ui.so", "hostPaths":HOST_PATHS}
] + [{"id":id,"kind":"data","artifact":name,"abis":["any"],"sourcePaths":[FONT_PATHS[id]],"task":None,"apkEntry":"font/"+name[:-4],"hostPaths":[]}
     for id,name in sorted(FONTS.items())]}
STARTUP_REGISTRY = {"schemaVersion": 1, "slots": LEGACY_REGISTRY["slots"] + [
    {"id":STARTUP_ID,"kind":"data","artifact":STARTUP_ARTIFACT,"abis":["any"],"sourcePaths":[STARTUP_PATH],
     "task":None,"apkEntry":STARTUP_ENTRY,"hostPaths":[]}
]}
EXPECTED_REGISTRY = {"schemaVersion": 1, "slots": STARTUP_REGISTRY["slots"] + [
    {"id":SIGNALS_ID,"kind":"data","artifact":SIGNALS_ARTIFACT,"abis":["any"],"sourcePaths":[SIGNALS_PATH],
     "task":None,"apkEntry":SIGNALS_ENTRY,"hostPaths":[]}
]}


class NativePatchError(RuntimeError):
    pass


def registered_slots(tree):
    """Recognize only exact installed registries, including previous six/seven-slot contracts."""
    if REGISTRY not in tree.files:
        return None
    try:
        from cloud_release import run_git
        definition = json.loads(run_git(tree.root, "show", f"{tree.commit}:{REGISTRY}"))
    except (ValueError, subprocess.SubprocessError) as exc:
        raise NativePatchError("Local patch registry is invalid") from exc
    if definition not in (LEGACY_REGISTRY, STARTUP_REGISTRY, EXPECTED_REGISTRY):
        raise NativePatchError("Unsupported installed local patch registry; a new loader contract is required")
    if tree.files[REGISTRY][0] != "100644":
        raise NativePatchError("Local patch registry is not an ordinary file")
    return SLOTS if definition == EXPECTED_REGISTRY else STARTUP_SLOTS if definition == STARTUP_REGISTRY else LEGACY_SLOTS


def enabled(tree):
    return registered_slots(tree) is not None


def startup_registered(tree):
    # Contract hashing still diagnoses unsupported registry edits as host changes;
    # only an exact known startup registry may exclude the startup asset itself.
    try:
        return (STARTUP_ID,"any") in (registered_slots(tree) or ())
    except NativePatchError:
        return False


def signals_registered(tree):
    try:
        return (SIGNALS_ID,"any") in (registered_slots(tree) or ())
    except NativePatchError:
        return False


def eligible_source(path, startup_slot=False, signals_slot=False):
    return (signals_slot and path == SIGNALS_PATH) or (startup_slot and path == STARTUP_PATH) or path in FONT_PATHS.values() or (path not in HOST_PATHS and any(path == p or (p.endswith("/") and path.startswith(p)) for p in PATHS))


def source_fingerprints(tree):
    from cloud_release import fingerprint
    slots=registered_slots(tree)
    if slots is None:
        return None
    sources=[(KEY_UI_ID,PATHS),*((id,[path]) for id,path in FONT_PATHS.items())]
    if (STARTUP_ID,"any") in slots:
        sources.append((STARTUP_ID,[STARTUP_PATH]))
    if (SIGNALS_ID,"any") in slots:
        sources.append((SIGNALS_ID,[SIGNALS_PATH]))
    return {id:fingerprint({"registry": tree.files[REGISTRY], "inputs": [row for row in tree.inputs(paths)
                            if eligible_source(row[0], (STARTUP_ID,"any") in slots, (SIGNALS_ID,"any") in slots)],
                            "tool": tree.files.get(TOOL)})
            for id,paths in sources}


def digest_file(path):
    with Path(path).open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def descriptor(id, abi, base_sha, sha, size):
    return {"id": id, "kind": KIND if id==KEY_UI_ID else "data", "abi": abi, "baseSha256": base_sha,
            "sha256": sha, "sizeBytes": size}


def validate_inventory(value, baseline=None, expected_slots=None):
    # Do not infer support from received descriptors: only the pinned registry
    # or immutable baseline selects whether each explicit data slot is present.
    slots = set(baseline) if baseline is not None else (SLOTS if expected_slots is None else expected_slots)
    if slots not in (LEGACY_SLOTS,STARTUP_SLOTS,SLOTS) or (expected_slots is not None and slots != expected_slots):
        raise NativePatchError("Invalid local patch inventory contract")
    if not isinstance(value,list) or len(value)!=len(slots):
        raise NativePatchError("Local patch inventory omitted or incomplete")
    result={}
    for item in value:
        if not isinstance(item,dict) or set(item)!=DESCRIPTOR_KEYS:
            raise NativePatchError("Unexpected local patch descriptor")
        id,abi=item["id"],item["abi"]
        if not isinstance(id,str) or not isinstance(abi,str):
            raise NativePatchError("Invalid local slot identity")
        key=id,abi
        expected_kind=KIND if id==KEY_UI_ID else "data"
        maximum=MAX_NATIVE if id==KEY_UI_ID else MAX_STARTUP if id==STARTUP_ID else MAX_SIGNALS if id==SIGNALS_ID else MAX_FONT
        minimum=64 if id==KEY_UI_ID else 20
        if (key not in slots or key in result or item["kind"]!=expected_kind
            or any(not isinstance(item[k],str) or not HEX.fullmatch(item[k]) for k in ("baseSha256","sha256"))
            or type(item["sizeBytes"]) is not int or not minimum<=item["sizeBytes"]<=maximum):
            raise NativePatchError("Invalid local patch identity, ABI, hash, or size")
        if baseline is None:
            if item["baseSha256"]!=item["sha256"]:
                raise NativePatchError("Baseline must contain hashes of the installed files")
        elif (key not in baseline or item["baseSha256"]!=baseline[key]["sha256"] or
              (item["sha256"]==item["baseSha256"] and item["sizeBytes"]!=baseline[key]["sizeBytes"])):
            raise NativePatchError("Local patch changed its immutable OB anchor")
        result[key]=item
    sizes={}
    hashes={}
    for item in result.values():
        sha,size=item["sha256"],item["sizeBytes"]
        if sha in sizes and sizes[sha]!=size:
            raise NativePatchError("Conflicting local patch size for the same artifact digest")
        if sha in hashes and not (item["id"] in FONTS and hashes[sha] in FONTS):
            raise NativePatchError("Local patch digest reused across incompatible slots or ABIs")
        sizes[sha]=size
        hashes[sha]=item["id"]
    if sum(sizes.values())>500_000_000:
        raise NativePatchError("Local patch set exceeds total unique artifact size")
    return result


def ordered(inventory):
    return [inventory[key] for key in sorted(inventory)]


def verify_font(data):
    """Reject malformed, overlong and ambiguous SFNT tables before packaging."""
    if not 12<=len(data)<=MAX_FONT or data[:4]!=b"\x00\x01\x00\x00":
        raise NativePatchError("Local font is not a supported TrueType SFNT")
    count=struct.unpack_from(">H",data,4)[0]
    table_end=12+16*count
    if not 1<=count<=256 or table_end>len(data):
        raise NativePatchError("Invalid font table directory")
    tables={}
    for index in range(count):
        name,_,offset,length=struct.unpack_from(">4sIII",data,12+16*index)
        if name in tables or offset<table_end or offset%4 or offset+length>len(data):
            raise NativePatchError("Invalid or duplicate font table")
        tables[name]=(offset,length)
    required={b"cmap",b"head",b"hhea",b"hmtx",b"maxp",b"name",b"glyf",b"loca"}
    if not required.issubset(tables) or tables[b"head"][1]<54 or tables[b"maxp"][1]<6:
        raise NativePatchError("Missing required TrueType font tables")
    intervals=sorted((o,o+n) for o,n in tables.values() if n)
    if any(a[1]>b[0] for a,b in zip(intervals,intervals[1:])):
        raise NativePatchError("Overlapping font tables")


def verify_startup(data):
    """Same strict flat integer grammar and ranges as the installed Android parser."""
    if not 20<=len(data)<=MAX_STARTUP:
        raise NativePatchError("Startup presentation size invalid")
    data=data.strip(b" \t\r\n")
    if not data.startswith(b"{"):
        raise NativePatchError("Startup presentation must be a flat settings object")
    values={}
    pos=1
    while True:
        member=STARTUP_FIELD.match(data,pos)
        if member is None:
            raise NativePatchError("Invalid startup presentation field grammar")
        name=member[1].decode("ascii")
        if name in values or name not in STARTUP_V2_RANGES or len(member[2])>4:
            raise NativePatchError("Unknown, duplicate or oversized startup presentation field")
        value=int(member[2])
        low,high=STARTUP_V2_RANGES[name]
        if not low<=value<=high:
            raise NativePatchError("Startup presentation field outside installed range: "+name)
        values[name]=value
        pos=member.end()
        if member[3]==b"}":
            break
    expected=STARTUP_RANGES if values.get("schema")==1 else STARTUP_V2_RANGES
    if pos!=len(data) or set(values)!=set(expected):
        raise NativePatchError("Incomplete or trailing startup presentation content")
    return values


def verify_signals(data):
    """Strict declarative root marker paths, not executable configuration."""
    if not 20<=len(data)<=MAX_SIGNALS or b"\\" in data or any(
            byte not in (9,10,13) and not 32<=byte<=126 for byte in data):
        raise NativePatchError("Integrity marker data size or ASCII grammar invalid")
    def reject_duplicate(pairs):
        result={}
        for key,value in pairs:
            if key in result:
                raise NativePatchError("Repeated integrity marker field")
            result[key]=value
        return result
    def invalid_constant(_):
        raise NativePatchError("Invalid integrity marker constant")
    try:
        value=json.loads(data.decode("ascii"),object_pairs_hook=reject_duplicate,parse_constant=invalid_constant)
    except (ValueError,RecursionError) as exc:
        raise NativePatchError("Invalid integrity marker JSON") from exc
    if (not isinstance(value,dict) or set(value)!={"schema","rootArtifacts"} or
            type(value["schema"]) is not int or value["schema"]!=1 or
            not isinstance(value["rootArtifacts"],list) or not 1<=len(value["rootArtifacts"])<=64):
        raise NativePatchError("Invalid integrity marker schema or inventory")
    found=set()
    for path in value["rootArtifacts"]:
        if not isinstance(path,str) or not 1<=len(path)<=192 or not path.startswith(ROOT_PREFIXES):
            raise NativePatchError("Integrity marker path is outside the allowed directories")
        segments=path[1:].split("/")
        if (not 1<=len(segments)<=8 or any(p in (".","..") or not ROOT_PATH_SEGMENT.fullmatch(p) for p in segments)
                or path in found):
            raise NativePatchError("Invalid or duplicate integrity marker path")
        found.add(path)
    return value


def tree_data(tree,id):
    if id in FONTS:
        return tree_font(tree,id)
    entries={STARTUP_ID:(STARTUP_PATH,verify_startup),SIGNALS_ID:(SIGNALS_PATH,verify_signals)}
    if id not in entries:
        raise NativePatchError("Unknown local data slot")
    from cloud_release import run_git
    path,verify=entries[id]
    rows=tree.inputs([path])
    if len(rows)!=1 or rows[0][0]!=path:
        raise NativePatchError("Local data source not in pinned tree: "+id)
    data=run_git(tree.root,"show",f"{tree.commit}:{path}")
    verify(data)
    return data


def tree_font(tree,id):
    from cloud_release import run_git
    # Resolve the bytes of the pinned immutable source, not a moving worktree.
    rows=tree.inputs([FONT_PATHS[id]])
    if len(rows)!=1:
        raise NativePatchError("Local font source not in pinned tree")
    data=run_git(tree.root,"show",f"{tree.commit}:{FONT_PATHS[id]}")
    verify_font(data)
    return data


def aapt2_path():
    sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or "/nonexistent")
    for version in ("36.0.0","36.1.0"):
        candidate=sdk/"build-tools"/version/"aapt2"
        if candidate.is_file():
            return str(candidate)
    raise NativePatchError("Cannot inspect signed APK font resource table; AAPT2 not found")


def font_resource_entries(apk,reader=None):
    try:
        dump=subprocess.check_output([reader or aapt2_path(),"dump","resources",str(apk)],
                                     stderr=subprocess.PIPE,text=True,timeout=60)
    except (OSError,subprocess.SubprocessError) as exc:
        raise NativePatchError("Cannot inspect signed APK font resource table") from exc
    expected={name[:-4]:id for id,name in FONTS.items()}
    found={id:set() for id in FONTS}
    current=None
    for line in dump.splitlines():
        match=re.match(r"\s*resource\s+0x[0-9a-f]+\s+(?:[^\s:]+:)?font/([A-Za-z0-9_]+)(?:\s|$)",line)
        if re.match(r"\s*resource\s+",line):
            current=expected.get(match[1]) if match else None
        if current:
            file=re.search(r"\(file\)\s+(res/[^\s]+)",line)
            if file:
                found[current].add(file[1])
    if any(len(names)!=1 for names in found.values()):
        raise NativePatchError("Font resource table did not identify each exact packaged local font")
    entries={id:next(iter(names)) for id,names in found.items()}
    if len(set(entries.values()))!=len(entries):
        raise NativePatchError("Local font resource entries overlap")
    return entries


def elf_header(path, abi):
    """Reject mismatched/truncated ELF, non-dynamic objects and sub-16 KiB LOAD alignment."""
    expected_class, expected_machine = ABI[abi]
    size = Path(path).stat().st_size
    with Path(path).open("rb") as file:
        header = file.read(64)
        if (len(header) < (64 if expected_class == 2 else 52) or header[:4] != b"\x7fELF"
                or header[4] != expected_class or header[5:7] != b"\x01\x01"):
            raise NativePatchError("Invalid or incompatible local ELF")
        kind, machine, version = struct.unpack_from("<HHI", header, 16)
        if (kind, machine, version) != (3, expected_machine, 1):
            raise NativePatchError("Local patch ELF type, machine or version mismatch")
        if expected_class == 2:
            offset = struct.unpack_from("<Q", header, 32)[0]
            entry_size, count = struct.unpack_from("<HH", header, 54)
            minimum = 56
        else:
            offset = struct.unpack_from("<I", header, 28)[0]
            entry_size, count = struct.unpack_from("<HH", header, 42)
            minimum = 32
        if (entry_size != minimum or not 1 <= count <= 512 or offset < minimum
                or offset + entry_size * count > size):
            raise NativePatchError("Invalid program header table")
        file.seek(offset)
        loads = dynamic = 0
        notes=[]
        for _ in range(count):
            program = file.read(entry_size)
            if len(program) != entry_size:
                raise NativePatchError("Truncated ELF program header")
            if expected_class == 2:
                ptype, flags, pos, virtual, _, file_size, memory_size, align = struct.unpack("<IIQQQQQQ", program)
            else:
                ptype, pos, virtual, _, file_size, memory_size, flags, align = struct.unpack("<IIIIIIII", program)
            if ptype == 1: # PT_LOAD
                if (pos + file_size > size or file_size > memory_size or align < 16384 or
                        align & (align - 1) or pos % align != virtual % align or flags & 3 == 3):
                    raise NativePatchError("Local ELF LOAD segment is invalid, W+X or 16 KiB incompatible")
                loads += 1
            elif ptype == 2: # PT_DYNAMIC
                if pos + file_size > size or not file_size:
                    raise NativePatchError("Local ELF dynamic table is invalid")
                dynamic += 1
            elif ptype == 4: # PT_NOTE
                if pos+file_size>size:
                    raise NativePatchError("Invalid ELF note segment")
                notes.append((pos,file_size))
        if not loads or dynamic != 1:
            raise NativePatchError("Local ELF must have LOAD and one DYNAMIC segment")
        android_apis=set()
        for pos,note_size in notes:
            # ELF note layout: namesz, descsz, type; name and desc are padded
            # to 4-byte boundaries. NDK crt emits owner Android, NT_VERSION,
            # and a little-endian SDK level as its first descriptor word.
            end=pos+note_size
            while pos<end:
                if end-pos<12:
                    raise NativePatchError("Truncated ELF note")
                file.seek(pos)
                header=file.read(12)
                namesz,descsz,ntype=struct.unpack("<III",header)
                name_pos=pos+12
                desc_pos=name_pos+(namesz+3&~3)
                next_pos=desc_pos+(descsz+3&~3)
                if next_pos>end:
                    raise NativePatchError("Invalid ELF note bounds")
                if namesz==8 and ntype==1:
                    file.seek(name_pos)
                    if file.read(8)==b"Android\0":
                        if descsz<4:
                            raise NativePatchError("Invalid Android native API note")
                        file.seek(desc_pos)
                        android_apis.add(struct.unpack("<I",file.read(4))[0])
                pos=next_pos
        if android_apis!={24}:
            raise NativePatchError("Local ELF was not linked for the installed Android API 24 ABI")


def elf_contract(path, abi, reader="readelf"):
    """JNI ABI is fixed in host source. Verify actual exports and link dependencies too."""
    elf_header(path, abi)
    environment=dict(os.environ, LC_ALL="C")
    try:
        dynamic = subprocess.check_output([reader, "--dynamic", "--wide", str(path)], text=True,
                                          stderr=subprocess.PIPE, env=environment, timeout=30)
        symbols = subprocess.check_output([reader, "--dyn-syms", "--wide", str(path)], text=True,
                                          stderr=subprocess.PIPE, env=environment, timeout=30)
    except (OSError, subprocess.SubprocessError) as exc:
        raise NativePatchError("Could not inspect native ELF dynamic ABI") from exc
    needed = re.findall(r"\(NEEDED\).*?\[([^\]]+)\]", dynamic)
    soname = re.findall(r"\(SONAME\).*?\[([^\]]+)\]", dynamic)
    if (not needed or len(set(needed)) != len(needed) or len(soname) > 1 or
            (soname and soname[0] != KEY_UI_LIBRARY) or any("/" in item or "\\" in item for item in needed) or
            re.search(r"\((?:RPATH|RUNPATH|TEXTREL)\)|\bTEXTREL\b", dynamic)):
        raise NativePatchError("Unexpected native ELF dependencies or embedded search path")
    # GNU readelf uses: Num Value Size Type Bind Vis Ndx Name. Undefined imports
    # and local symbols are excluded; exactly the bridge methods must be exported.
    exports = set()
    for line in symbols.splitlines():
        columns = line.split()
        if len(columns) >= 8 and columns[0].endswith(":") and columns[0][:-1].isdigit():
            _, _, _, typ, binding, visibility, section, name, *_ = columns
            if section != "UND" and binding in ("GLOBAL","WEAK") and visibility in ("DEFAULT","PROTECTED") and name.startswith("Java_"):
                if typ != "FUNC":
                    raise NativePatchError("JNI export is not a function")
                exports.add(name)
    if exports != REQUIRED_SYMBOLS:
        raise NativePatchError("Native patch JNI exports differ from the installed bridge")
    return {"needed": sorted(needed), "soname": soname, "exports": sorted(exports)}


def extract_baseline(apk, expected_apk_sha, destination, tree, reader=None):
    """Only inspect the actual signed/reserved APK bytes, not a rebuilt baseline."""
    apk,destination=Path(apk),Path(destination)
    if not apk.is_file() or digest_file(apk) != expected_apk_sha:
        raise NativePatchError("Installed OB APK differs from reserved identity")
    result,contracts={},{}
    slots=registered_slots(tree)
    font_entries=font_resource_entries(apk,reader)
    with zipfile.ZipFile(apk) as archive:
        names=archive.namelist()
        expected_names={f"lib/{abi}/{KEY_UI_LIBRARY}" for abi in ABIS}
        found=[name for name in names if name.startswith("lib/") and name.endswith("/"+KEY_UI_LIBRARY)]
        if set(found)!=expected_names or len(found)!=len(expected_names):
            raise NativePatchError("Signed OB does not package exactly the supported key_ui ABIs")
        for abi in ABIS:
            info=archive.getinfo(f"lib/{abi}/{KEY_UI_LIBRARY}")
            if not 0 < info.file_size <= MAX_NATIVE:
                raise NativePatchError("Local baseline ELF exceeds artifact limit")
            path=destination/abi/KEY_UI_LIBRARY
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(archive.read(info))
            contracts[abi]=elf_contract(path,abi)
            sha=digest_file(path)
            result[(KEY_UI_ID,abi)]=descriptor(KEY_UI_ID,abi,sha,sha,path.stat().st_size)
        for id,entry in font_entries.items():
            if names.count(entry)!=1:
                raise NativePatchError("Signed OB font entry absent or duplicated")
            resource=archive.getinfo(entry)
            if not 0<resource.file_size<=MAX_FONT:
                raise NativePatchError("Installed local font exceeds size limit")
            data=archive.read(resource)
            source=tree_font(tree,id)
            if data!=source:
                raise NativePatchError("Signed OB font bytes differ from pinned source: "+id)
            sha=hashlib.sha256(data).hexdigest()
            result[(id,"any")]=descriptor(id,"any",sha,sha,len(data))
        for id,entry,maximum,verify in (
                (STARTUP_ID,STARTUP_ENTRY,MAX_STARTUP,verify_startup),
                (SIGNALS_ID,SIGNALS_ENTRY,MAX_SIGNALS,verify_signals)):
            if (id,"any") not in slots:
                continue
            if names.count(entry)!=1:
                raise NativePatchError("Signed OB local data entry absent or duplicated: "+id)
            resource=archive.getinfo(entry)
            if not 20<=resource.file_size<=maximum:
                raise NativePatchError("Installed local data size invalid: "+id)
            data=archive.read(resource)
            verify(data)
            if data!=tree_data(tree,id):
                raise NativePatchError("Signed OB local data bytes differ from pinned source: "+id)
            sha=hashlib.sha256(data).hexdigest()
            result[(id,"any")]=descriptor(id,"any",sha,sha,len(data))
    return result,contracts


def baseline_inventory(apk,expected_apk_sha,tree):
    with tempfile.TemporaryDirectory() as directory:
        result,_=extract_baseline(apk,expected_apk_sha,directory,tree)
        return ordered(result)


def candidate_artifact(root, abi):
    # The exact AGP task used in the APK release pipeline. Its stripped output
    # is what packageRelease uses, unlike raw cargo output.
    relative=Path("app/build/intermediates/stripped_native_libs/release/stripReleaseDebugSymbols/out/lib")/abi/KEY_UI_LIBRARY
    root,path=Path(root).resolve(),Path(root)/relative
    if path.is_symlink() or not path.is_file() or not path.resolve().is_relative_to(root):
        raise NativePatchError(f"Missing official stripped native output for {abi}")
    return path


def run_native_build(root,gradle,build_env):
    subprocess.run(["cargo","test","--locked","--manifest-path",str(root/"app/src/main/rust/key_ui/Cargo.toml")],
                   cwd=root,env=build_env,check=True)
    subprocess.run([gradle,"--no-daemon",":app:stripReleaseDebugSymbols"],cwd=root,env=build_env,check=True)


def compile_inventory(root, baseline, prior, base_tree, prior_tree, head_tree, r2, apk_provider, gradle="gradle",
                      build_env=None):
    """Reuse current/base descriptors unless eligible source differs; stage only changed bytes."""
    slots=registered_slots(base_tree)
    if slots is None or registered_slots(prior_tree)!=slots or registered_slots(head_tree)!=slots:
        raise NativePatchError("Local patch slot inventory differs across pinned revisions")
    base=validate_inventory(baseline,expected_slots=slots)
    previous=validate_inventory(prior,base)
    base_fp,prior_fp,head_fp=map(source_fingerprints,(base_tree,prior_tree,head_tree))
    if None in (base_fp,prior_fp,head_fp):
        raise NativePatchError("Local patch contract not present on all pinned revisions")
    selected={}
    repairs={}
    changed=set()
    for id in head_fp:
        keys=[key for key in slots if key[0]==id]
        if head_fp[id]==prior_fp[id]:
            selected.update({key:previous[key] for key in keys})
        elif head_fp[id]==base_fp[id]:
            selected.update({key:base[key] for key in keys})
        else:
            changed.add(id)
    # Reused non-baseline objects must still exist and match byte-for-byte
    # during an explicit admin publication. This is not a client no-op check.
    # If an object vanished, rebuild only that slot from pinned source and
    # reject any repair that does not reconstruct the exact published hash.
    from cloud_release import MissingObject
    checked=set()
    for key,item in list(selected.items()):
        if item["sha256"]==item["baseSha256"] or item["sha256"] in checked:
            continue
        try:
            if key[0]==SIGNALS_ID:
                r2.stage(item["sha256"],item["sizeBytes"],inspect=lambda copy:verify_signals(copy.read_bytes()),
                         content_type="application/octet-stream")
            else:
                r2.stage(item["sha256"],item["sizeBytes"],content_type="application/octet-stream")
            checked.add(item["sha256"])
        except MissingObject:
            repairs[key]=item
            changed.add(key[0])
    if not changed:
        return ordered(selected)
    root=Path(root)
    # No native compilation or APK retrieval on data-only updates.
    if KEY_UI_ID in changed:
        run_native_build(root,gradle,build_env)
    with tempfile.TemporaryDirectory() as directory:
        artifacts={}
        if KEY_UI_ID in changed:
            apk,apk_sha=apk_provider()
            actual,contracts=extract_baseline(apk,apk_sha,Path(directory)/"baseline",base_tree)
            if actual!=base:
                raise NativePatchError("Worker local baseline inventory differs from the signed OB")
            for abi in ABIS:
                key=KEY_UI_ID,abi
                path=candidate_artifact(root,abi)
                size=path.stat().st_size
                if not 0<size<=MAX_NATIVE or elf_contract(path,abi)!=contracts[abi]:
                    raise NativePatchError("Native candidate ABI differs from the installed OB")
                sha=digest_file(path)
                selected[key]=descriptor(KEY_UI_ID,abi,base[key]["sha256"],sha,size)
                if key in repairs and selected[key]!=repairs[key]:
                    raise NativePatchError("Rebuilt native patch does not match its published digest")
                if sha!=base[key]["sha256"] and sha not in checked:
                    artifacts.setdefault(sha,(size,path,"application/octet-stream"))
        for id in sorted(changed - {KEY_UI_ID}):
            key=id,"any"
            original=tree_data(base_tree,id)
            if (hashlib.sha256(original).hexdigest()!=base[key]["sha256"] or
                    len(original)!=base[key]["sizeBytes"]):
                raise NativePatchError("Worker data baseline does not match original OB source: "+id)
            data=tree_data(head_tree,id)
            if id==STARTUP_ID and verify_startup(original)["schema"]!=verify_startup(data)["schema"]:
                raise NativePatchError("Presentation schema differs from the signed OB; new bootstrap required")
            sha=hashlib.sha256(data).hexdigest()
            selected[key]=descriptor(id,"any",base[key]["sha256"],sha,len(data))
            if key in repairs and selected[key]!=repairs[key]:
                raise NativePatchError("Rebuilt data patch does not match its published digest")
            if sha!=base[key]["sha256"] and sha not in checked:
                path=Path(directory)/(STARTUP_ARTIFACT if id==STARTUP_ID else SIGNALS_ARTIFACT if id==SIGNALS_ID else FONTS[id])
                path.write_bytes(data)
                artifacts.setdefault(sha,(len(data),path,"application/octet-stream"))
        validated=ordered(validate_inventory(ordered(selected),base))
        for sha,(size,path,content_type) in artifacts.items():
            if path.name==SIGNALS_ARTIFACT:
                r2.stage(sha,size,path,inspect=lambda copy:verify_signals(copy.read_bytes()),content_type=content_type)
            else:
                r2.stage(sha,size,path,content_type=content_type)
        return validated
