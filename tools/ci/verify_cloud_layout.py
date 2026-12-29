"""Check real DEX class definitions of the cloud UI and installed host.

A mere string/reference to a module class in the host is not proof the class
is bundled. Android build-tools dexdump validates/parses each actual DEX.
"""
from __future__ import annotations

import argparse
from dataclasses import dataclass, field
import mmap
import struct
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

REQUIRED_UI = frozenset(
    "L"+name+";" for name in (
        "com/example/cloud/features/RealCloudUiEntry",
        "com/example/cloud/features/RealCloudWalletEntry",
        "com/example/cloud/features/RealCloudGameSpaceEntry",
        "com/example/cloud/features/RealCloudGameEffects",
        "com/example/cloud/features/RealCloudGameSpaceLaunchPolicy",
        "com/example/cloud/features/RealCloudGfxPresetPolicy",
        "com/example/cloud/features/RealCloudFrameRatePolicy",
        "com/example/cloud/features/RealCloudDeviceMetricsPolicy",
        "com/example/ui/zayon/gq",
        "com/example/ui/zayon/fq",
        "com/example/cloud/features/RealCloudOverlayEntry",
        "com/example/ui/zayon/OverlayPanelController",
        "com/example/ui/zayon/OverlayPanelView",
        "com/example/ui/zayon/TextureSheet",
        "com/example/ui/zayon/MergedBottomInsetsListener",
        "com/example/ui/zayon/ViewPropertyTweenCallback",
        "com/example/ui/zayon/FloatValueTween",
        "com/example/ui/zayon/x5",
        "com/example/ui/zayon/hd",
        "com/example/ui/zayon/fh3",
        "com/example/ui/zayon/q10",
        "com/example/ui/zayon/j1",
        "com/example/ui/zayon/l1",
        "com/example/ui/zayon/z00",
        "com/example/ui/zayon/q20",
        "com/example/ui/zayon/qm0",
        "com/example/ui/zayon/rc",
        "com/example/ui/zayon/GameCatalogCache",
        "com/example/ui/zayon/ZyBox",
        "com/example/ui/zayon/ZyTextView",
        "com/example/ui/zayon/nav/NavBarView",
        "com/example/data/games/GameLibrary",
        "com/example/data/games/CloudGameCatalog",
        "com/example/ui/zayon/gamespace/CloudGameSpaceScreen",
        "com/zayon/optimize/ui/gamelab/TouchTestController",
        "com/zayon/optimize/ui/gamelab/TouchTestView",
        "com/zayon/optimize/ui/gamelab/TouchTestLayout",
        "com/example/ui/zayon/GameLaunchSheet",
        "com/example/ui/zayon/GameLaunchAction",
        "com/example/ui/zayon/s80",
        "com/example/ui/zayon/modemain/PosterView",
        "com/example/ui/zayon/modemain/HoldButtonView",
        "com/example/ui/zayon/modemain/ChevronsView",
        "com/example/ui/zayon/modemain/GlassPillView",
        "com/example/ui/navigation/AppScreen",
        "com/example/ui/navigation/NavigationStateKt",
        "com/example/ui/viewmodel/MainViewModel",
        "com/example/ui/viewmodel/LogsViewModel",
        "com/example/data/system/DeviceDiagnostics",
        "com/example/data/freefire/FreeFireDetector",
        "com/example/data/logs/ActiveAppsCollector",
        "com/example/data/logs/PingMath",
        "com/example/data/logs/PingSampler",
        "com/example/ui/zayon/TokenBalanceSheet",
        "com/example/ui/zayon/TokenGaugeView",
        "com/example/ui/zayon/TokenSheetBackgroundDrawable",
        "com/example/CloudMainAppKt",
        "com/example/ui/zayon/ZayonHomeScreenKt",
        "com/example/ui/zayon/ZayonProfileScreenKt",
        "com/example/ui/zayon/GuarlyProfileView",
        "com/example/ui/zayon/GuarlyIdentitySheet",
        "com/example/ui/zayon/GuarlyProfileVisuals",
        "com/example/ui/zayon/ZayonSettingsScreenKt",
        "com/example/ui/zayon/ZayonGamePickerSheetKt",
        "com/example/ui/gamelab/GameLabScreenKt",
        "com/example/ui/navigation/GuarlyNavigationKt",
    )
)
REQUIRED_HOST = frozenset(("Lcom/example/MainActivity;","Lcom/example/cloud/ui/CloudUiEntry;",
    "Lcom/example/data/games/PlaytimeCollector;", "Lcom/example/data/games/PlaytimeCollector$ObservedApp;",
    "Lcom/example/cloud/ui/CloudGameSpaceLaunchPolicy;", "Lcom/example/cloud/ui/CloudGameSpaceLaunchPolicy$Probe;",
    "Lcom/example/cloud/ui/CloudGameSpaceLaunchPolicy$Decision;", "Lcom/example/cloud/ui/CloudGfxPresetPolicy;",
    "Lcom/example/cloud/ui/CloudGfxPresetPolicy$Values;",
    "Lcom/example/cloud/ui/CloudFrameRatePolicy;", "Lcom/example/cloud/ui/CloudFrameRatePolicy$Result;",
    "Lcom/example/cloud/ui/CloudDeviceMetricsPolicy;", "Lcom/example/cloud/ui/DeviceMetricMath;",
    "Lcom/example/ui/zayon/CloudGameEffects;"))
# These are actual Guarly feature layout resources, never bootstrap layouts.
# Inspect the compiled APK resource table, not only res/ ZIP entry paths.
FEATURE_LAYOUTS = frozenset((
    "activity_ff_game_lab",
    "activity_game_space",
    "activity_touch_test",
    "fragment_game_lab",
    "fragment_home",
    "fragment_profile",
    "gl_fix_content",
    "gs_page_batt",
    "gs_page_gfx",
    "gs_page_perf",
    "gs_restart",
    "gs_tex_panel",
    "gs_tex_premium_tag",
    "gs_tex_toggle",
    "island_content",
    "island_top",
    "item_bt_cell",
    "item_bt_stat",
    "item_gf_game",
    "item_gl_chip",
    "item_gl_spec",
    "item_gl_tapcell",
    "item_gl_test",
    "item_gs_card",
    "item_gs_stat",
    "item_home_game",
    "item_island_app",
    "item_island_empty",
    "item_island_header",
    "item_map_action",
    "item_map_profile",
    "item_pf_app",
    "item_pf_chip",
    "item_pusat_step",
    "mode_main_sheet",
    "mode_main_toast",
    "perm_sheet",
    "settings_sheet",
    "zayon_nav_bar",
))
FORBIDDEN_MODULE_PREFIXES = ("Landroidx/","Lkotlin/","Lkotlinx/","Lcom/example/cloud/ui/")
DEX_NAME = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex")
DESCRIPTOR = re.compile(r"^\s*Class descriptor\s*:\s*'([^']+)'\s*$")
DEX_TYPE = re.compile(r"\[*L[^;\s<>:()=,\[\]{}]+;")
TYPE_INSTRUCTION = re.compile(r"//\s*type@[0-9a-fA-F]+")
CATCH_TYPE = re.compile(r"^\s+L[^;\s]+;\s*->\s*0x[0-9a-fA-F]+")

@dataclass(frozen=True)
class DexLayout:
    classes: set[str]
    references: set[str]
    resources: set[str] = field(default_factory=set)


def normalized_type(descriptor):
    value=descriptor.lstrip("[")
    return value if value.startswith("L") and value.endswith(";") else None


def structural_references(path):
    """Runtime symbolic types from class hierarchy and method/field signatures.

    DEX type_ids also contain annotation-only metadata, e.g. compile-only
    nullability annotations. Do not mark *all* type_ids as runtime requirements.
    The module disassembly adds types used by actual instructions below.
    """
    with Path(path).open("rb") as stream,mmap.mmap(stream.fileno(),0,access=mmap.ACCESS_READ) as data:
        if len(data)<112 or data[40:44]!=b"\x78\x56\x34\x12":
            raise RuntimeError("Unsupported DEX endian/header")
        u32=lambda p: struct.unpack_from("<I",data,p)[0]
        u16=lambda p: struct.unpack_from("<H",data,p)[0]
        strings,string_off=u32(56),u32(60)
        types,type_off=u32(64),u32(68)
        protos,proto_off=u32(72),u32(76)
        fields,field_off=u32(80),u32(84)
        methods,method_off=u32(88),u32(92)
        classes,class_off=u32(96),u32(100)
        for count,off,width in ((strings,string_off,4),(types,type_off,4),(protos,proto_off,12),
                                 (fields,field_off,8),(methods,method_off,8),(classes,class_off,32)):
            if count and (off<112 or off+count*width>len(data)):
                raise RuntimeError("Malformed DEX index table")
        descriptors=[]
        for idx in range(types):
            string_idx=u32(type_off+4*idx)
            if string_idx>=strings:
                raise RuntimeError("Invalid DEX type index")
            pos=u32(string_off+4*string_idx)
            # Skip the ULEB128 encoded UTF-16 length.
            for _ in range(5):
                if pos>=len(data):
                    raise RuntimeError("Invalid DEX string offset")
                byte=data[pos];pos+=1
                if byte<128:
                    break
            else:
                raise RuntimeError("Invalid DEX string length")
            end=data.find(b"\0",pos)
            if end<0:
                raise RuntimeError("Invalid DEX string termination")
            descriptors.append(data[pos:end].decode("utf-8","surrogatepass"))
        required=set()
        def add(idx):
            if idx==0xffffffff:
                return
            if idx>=len(descriptors):
                raise RuntimeError("Invalid DEX type reference")
            value=normalized_type(descriptors[idx])
            if value:
                required.add(value)
        def type_list(offset):
            if not offset:
                return
            if offset+4>len(data):
                raise RuntimeError("Invalid DEX interface/parameter list")
            size=u32(offset)
            if offset+4+size*2>len(data):
                raise RuntimeError("Invalid DEX interface/parameter list size")
            for i in range(size):
                add(u16(offset+4+i*2))
        for i in range(classes):
            pos=class_off+32*i
            add(u32(pos+8));type_list(u32(pos+12))
        for i in range(fields):
            pos=field_off+8*i
            add(u16(pos));add(u16(pos+2))
        for i in range(methods):
            pos=method_off+8*i
            add(u16(pos))
        for i in range(protos):
            pos=proto_off+12*i
            add(u32(pos+4));type_list(u32(pos+8))
        return required


def dexdump_path():
    sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    tool=sdk/"build-tools/36.1.0/dexdump"
    if not tool.is_file():
        raise RuntimeError("Android build-tools 36.1.0 dexdump missing")
    return tool


def classes_in_dex(path,tool,with_references=False):
    result=set()
    references=set()
    with tempfile.TemporaryFile() as stderr:
        args=[str(tool),"-n"]
        if with_references:
            args.append("-d")
        proc=subprocess.Popen(args+[str(path)],stdout=subprocess.PIPE,stderr=stderr,text=True,
                              encoding="utf-8",errors="replace")
        with proc.stdout:
            for line in proc.stdout:
                match=DESCRIPTOR.match(line)
                if match:
                    item=match.group(1)
                    if item in result:
                        proc.kill()
                        proc.wait()
                        raise RuntimeError("Duplicate DEX class definition")
                    result.add(item)
                elif with_references and (TYPE_INSTRUCTION.search(line) or CATCH_TYPE.match(line)):
                    # Actual type-reference instruction/catch target; member
                    # references are parsed structurally by exact DEX indexes,
                    # never guessed from a printed method/field name.
                    for ref in DEX_TYPE.findall(line):
                        value=normalized_type(ref)
                        if value:
                            references.add(value)
        if proc.wait()!=0:
            raise RuntimeError("Android dexdump could not validate the artifact")
    if with_references:
        references.update(structural_references(path))
    return DexLayout(result,references)


def layout_in_package(path,with_references=False):
    tool=dexdump_path()
    result=set()
    references=set()
    resources=set()
    path=Path(path)
    with tempfile.TemporaryDirectory() as tmp:
        if path.is_dir():
            dex_paths=sorted(p for p in path.rglob("*.dex") if DEX_NAME.fullmatch(p.name))
        else:
            with zipfile.ZipFile(path) as archive:
                for info in archive.infolist():
                    if not info.is_dir() and info.filename.startswith("guarly-cloud/"):
                        if info.filename in resources:
                            raise RuntimeError("Duplicate module resource")
                        resources.add(info.filename)
                entries=[info for info in archive.infolist() if DEX_NAME.fullmatch(info.filename)]
                if len(entries)!=len({info.filename for info in entries}):
                    raise RuntimeError("Duplicate DEX archive entry")
                dex_paths=[]
                for info in entries:
                    target=Path(tmp)/info.filename
                    with archive.open(info) as source,target.open("wb") as output:
                        shutil.copyfileobj(source,output,65536)
                    dex_paths.append(target)
        if not dex_paths:
            raise RuntimeError("Artifact has no DEX files")
        for item in dex_paths:
            found=classes_in_dex(item,tool,with_references)
            if result.intersection(found.classes):
                raise RuntimeError("Class duplicated between DEX files")
            result.update(found.classes)
            references.update(found.references)
    if not result:
        raise RuntimeError("Artifact has no actual class definitions")
    return DexLayout(result,references,resources)


def classes_in_package(path):
    return layout_in_package(path).classes


def inspect_module(path,module_id):
    layout=layout_in_package(path,True)
    classes=layout.classes
    if module_id=="ui-shell":
        if any(item.startswith(FORBIDDEN_MODULE_PREFIXES) for item in classes):
            raise RuntimeError("UI shell must use the host/shared Android runtime, not bundle a copy")
        missing=REQUIRED_UI-classes
        if missing:
            raise RuntimeError("Cloud DEX is missing real Guarly UI classes: "+", ".join(sorted(missing)))
    return layout


def platform_classes():
    sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    jar=sdk/"platforms/android-36.1/android.jar"
    with zipfile.ZipFile(jar) as archive:
        return {"L"+name[:-6]+";" for name in archive.namelist() if name.endswith(".class")}


def validate_links(references,module_classes,host_classes,system_classes):
    missing=set(references)-set(module_classes)-set(host_classes)-set(system_classes)
    if missing:
        raise RuntimeError("Cloud DEX references missing runtime classes; include compiled dependencies or use compatible host: "+
                           ", ".join(sorted(missing)[:20]))


def class_collisions(module_classes,host_classes,system_classes):
    return set(module_classes).intersection(set(host_classes)|set(system_classes))


def inspect_host_resources(path):
    path=Path(path)
    if not path.is_file() or path.suffix.lower()!=".apk":
        return # A release DEX-directory check cannot inspect resources.
    sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    aapt=sdk/"build-tools/36.1.0/aapt2"
    dump=subprocess.run([str(aapt),"dump","resources",str(path)],check=True,
                        text=True,stdout=subprocess.PIPE).stdout
    layouts=set(re.findall(r"^\s*resource 0x[0-9A-Fa-f]+ (?:[^ :]+:)?layout/([^\s]+)",dump,re.M))
    duplicates=FEATURE_LAYOUTS&layouts
    if duplicates:
        raise RuntimeError("Installed base still includes cloud feature layouts: "+", ".join(sorted(duplicates)))


def inspect_host(path,ui_classes=None,references=None):
    classes=classes_in_package(path)
    inspect_host_resources(path)
    platform=platform_classes()
    missing=REQUIRED_HOST-classes
    duplicate=class_collisions(ui_classes or REQUIRED_UI,classes,platform)
    if missing or duplicate:
        raise RuntimeError("Host packaging verification failed; missing ABI: "+", ".join(sorted(missing))+
                           "; bundled UI classes: "+", ".join(sorted(duplicate)[:12]))
    if references is not None:
        validate_links(references,ui_classes,classes,platform)
    return classes


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--module")
    parser.add_argument("--host",action="append",default=[])
    args=parser.parse_args()
    if not args.module and not args.host:
        parser.error("Provide a module or host")
    ui=inspect_module(args.module,"ui-shell") if args.module else DexLayout(set(REQUIRED_UI),set())
    if args.module:
        print(f"Verified real cloud UI DEX: {len(ui.classes)} class definitions, {len(ui.references)} runtime type references")
    for path in args.host:
        classes=inspect_host(path,ui.classes,ui.references if args.module else None)
        print(f"Verified host DEX without duplicate UI: {Path(path).name}, {len(classes)} class definitions")


if __name__=="__main__":
    main()
