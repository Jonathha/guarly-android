#!/usr/bin/env python3
"""Link standalone compiled cloud presentation resources, preserving shared host IDs."""
import argparse, pathlib, re, shutil, subprocess, tempfile, xml.etree.ElementTree as ET

PACKAGE = 'com.example.guarly.cloud.resources'
def run(*args):
    return subprocess.run([str(a) for a in args], check=True, text=True, stdout=subprocess.PIPE).stdout

def symbols(aapt, apk):
    # AAPT2 reports original resource names, not R.java's underscore-normalized style names.
    output=run(aapt,'dump','resources',apk)
    mapping={}
    for line in output.splitlines():
        match=re.match(r'\s*resource (0x[0-9a-fA-F]+) ([^\s]+)',line)
        if not match:continue
        number,name=match.groups()
        name=name.split(':')[-1]
        if '/' in name and int(number,16)>>24==0x7f:
            if name in mapping and mapping[name]!=number:
                raise RuntimeError(f'Host resource name collision: {name}')
            mapping[name]=number
    if not mapping:
        raise RuntimeError('No linked host resource symbols found')
    return mapping

def resource_key(element):
    if not element.get('name'): return None
    typ=element.get('type') if element.tag in ('item','public') else element.tag
    if typ in ('string-array','integer-array'): typ='array'
    return typ,element.get('name')

def xml_refs(text):
    return {(m[2],m[3]) for m in re.finditer(r'@\+?(?:([\w.]+):)?([\w-]+)/([\w.]+)',text)
            if m[1] in (None,'com.example','com.example.guarly.cloud.resources','com.jonathha.ffgameoptimizer')}

def source_refs(text):
    return {(m[1],m[2]) for m in re.finditer(r'(?<!android\.)\bR\.([A-Za-z_]+)\.([A-Za-z0-9_]+)',text)}

def shared_closure(host_res,cloud_res,cloud_source,host_source):
    """Host resources are linked only if consumed by module UI or a host API
    receiving its scoped context. Install-only icons/themes/recovery strings
    and ADB/OTG singleton application-context resources stay base-only."""
    needed={('color','zy_bg_root'),('color','zy_text_hi'),('color','zy_accent'),('font','chakra_petch_regular')}
    for file in cloud_source.rglob('*'):
        if file.suffix in ('.java','.kt'): needed |= source_refs(file.read_text(encoding='utf-8'))
    for file in cloud_res.rglob('*.xml'):
        needed |= xml_refs(file.read_text(encoding='utf-8'))
    # These installed bridges explicitly consume a module context for
    # overlay resolution/notification and mappings. Playtime formatting belongs
    # to the module; the installed usage-stat collectors have no resource IDs.
    for relative in ('com/example/ui/zayon/ed0.java',
                     'com/example/ui/zayon/DisplayResolutionApplier.java'):
        file=host_source/relative
        if file.is_file(): needed |= source_refs(file.read_text(encoding='utf-8'))
    available=set(); dependencies={}
    for file in host_res.rglob('*'):
        if not file.is_file():continue
        typ=file.parent.name.split('-',1)[0]
        if typ=='values':
            for element in ET.parse(file).getroot():
                key=resource_key(element)
                if key is None:continue
                available.add(key)
                deps=xml_refs(ET.tostring(element,encoding='unicode'))
                if element.tag=='style':
                    parent=element.get('parent','')
                    if not parent and '.' in key[1]:deps.add(('style',key[1].rsplit('.',1)[0]))
                    elif parent and not parent.startswith(('@','android:')):deps.add(('style',parent))
                dependencies.setdefault(key,set()).update(deps)
        else:
            key=(typ,file.name.split('.',1)[0]);available.add(key)
            if file.suffix=='.xml':
                dependencies.setdefault(key,set()).update(xml_refs(file.read_text(encoding='utf-8')))
    # Java R style fields normalize dots to underscores.
    needed |= {k for k in available if k[0]=='style' and ('style',k[1].replace('.','_')) in needed}
    keep=needed & available
    while True:
        expanded=keep | (set().union(*(dependencies.get(k,set()) for k in keep)) & available)
        if expanded==keep: return keep
        keep=expanded

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--aapt2',type=pathlib.Path,required=True);p.add_argument('--android-jar',type=pathlib.Path,required=True)
    p.add_argument('--host-res',type=pathlib.Path,required=True);p.add_argument('--cloud-res',type=pathlib.Path,required=True)
    p.add_argument('--host-source',type=pathlib.Path,required=True);p.add_argument('--cloud-source',type=pathlib.Path,required=True)
    p.add_argument('--host-linked-res',type=pathlib.Path,required=True);p.add_argument('--output',type=pathlib.Path,required=True)
    p.add_argument('--java-output',type=pathlib.Path,required=True)
    a=p.parse_args(); a.output.parent.mkdir(parents=True,exist_ok=True);a.java_output.mkdir(parents=True,exist_ok=True)
    host_symbols=symbols(a.aapt2,a.host_linked_res)
    shared=shared_closure(a.host_res,a.cloud_res,a.cloud_source,a.host_source)
    print("Shared resource sources: "+", ".join(f"{t}/{n}" for t,n in sorted(shared)))
    with tempfile.TemporaryDirectory(dir=a.output.parent) as tmp:
        work=pathlib.Path(tmp); res=work/'res';res.mkdir()
        # Shared resource sources stay in host, feature-only sources stay in cloud; merge
        # only as generated build staging. Never package actual UI XML in the base APK.
        for origin,is_host in [(a.host_res,True),(a.cloud_res,False)]:
            for file in sorted(origin.rglob('*')):
                if not file.is_file():continue
                relative=file.relative_to(origin); folder=relative.parts[0]
                selected=None
                if is_host:
                    if folder.startswith('values'):
                        tree=ET.parse(file);elements=list(tree.getroot())
                        retained=[element for element in elements if resource_key(element) in shared]
                        if not retained:continue
                        if len(retained)!=len(elements):
                            selected=ET.Element('resources')
                            for element in retained:selected.append(element)
                    elif (folder.split('-',1)[0],file.name.split('.',1)[0]) not in shared:
                        continue
                destination=res/relative
                destination.parent.mkdir(parents=True,exist_ok=True)
                if destination.exists():
                    if not folder.startswith('values'):
                        raise RuntimeError(f'Duplicate cloud resource source: {relative}')
                    # Values XML was split by resource name, not duplicated. AAPT2
                    # will reject duplicate symbol definitions in a configuration.
                    destination=destination.with_name('cloud_'+destination.name)
                if selected is None:shutil.copyfile(file,destination)
                else:
                    ET.indent(selected,space='    ')
                    ET.ElementTree(selected).write(destination,encoding='utf-8',xml_declaration=True)
        theme=res/'values/cloud_resource_theme.xml'
        theme.write_text('''<resources><style name="CloudResourceTheme" parent="android:style/Theme.DeviceDefault.NoActionBar"><item name="android:windowBackground">@color/zy_bg_root</item><item name="android:textColorPrimary">@color/zy_text_hi</item><item name="android:fontFamily">@font/chakra_petch_regular</item><item name="android:windowLightStatusBar">false</item><item name="android:colorAccent">@color/zy_accent</item></style></resources>''',encoding='utf-8')
        manifest=work/'AndroidManifest.xml'
        manifest.write_text(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{PACKAGE}"><uses-sdk android:minSdkVersion="24" android:targetSdkVersion="36"/><application android:hasCode="false"/></manifest>''',encoding='utf-8')
        stable=work/'stable.txt'
        stable.write_text(''.join(f'{PACKAGE}:{name} = {number}\n' for name,number in sorted(host_symbols.items())))
        compiled=work/'compiled.zip'
        run(a.aapt2,'compile','--dir',res,'-o',compiled)
        run(a.aapt2,'link','-I',a.android_jar,'--manifest',manifest,'--java',a.java_output,
            '--stable-ids',stable,'--custom-package',PACKAGE,'-o',a.output,compiled)
        actual=symbols(a.aapt2,a.output)
        mismatches={name:(host_symbols[name],actual[name]) for name in host_symbols.keys()&actual.keys() if host_symbols[name]!=actual[name]}
        if mismatches:raise RuntimeError(f'Shared host resource IDs differ: {mismatches}')
        print(f'Cloud resource archive: {len(actual)} resources, {len(host_symbols.keys()&actual.keys())} shared host IDs verified; {a.output.stat().st_size} bytes')
if __name__=='__main__':main()
