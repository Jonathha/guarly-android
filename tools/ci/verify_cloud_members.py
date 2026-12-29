"""Audit member linkage of actual cloud and installed DEX files.

This complements the class/type check. It does not emulate ART or prove
device behavior. References resolved only in Android's SDK are reported
separately; a host-defined method/field cannot silently disappear under R8.
"""
from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import argparse
import struct
import zipfile

from verify_cloud_layout import DEX_NAME, platform_classes

PUBLIC = 0x1
PROTECTED = 0x4

@dataclass
class Definition:
    flags: int
    parents: list[str]
    members: dict[tuple, int]


def read_dex(data: bytes):
    u32=lambda n:struct.unpack_from("<I",data,n)[0]
    u16=lambda n:struct.unpack_from("<H",data,n)[0]
    def leb(p):
        result=0
        for i in range(5):
            n=data[p];p+=1;result|=(n&0x7f)<<(7*i)
            if n<128:return result,p
        raise ValueError("Invalid DEX ULEB128")
    nstrings,strings=u32(56),u32(60)
    strings_arr=[]
    for index in range(nstrings):
        p=u32(strings+index*4);_,p=leb(p)
        end=data.index(0,p)
        strings_arr.append(data[p:end].decode("utf-8","replace"))
    types=[strings_arr[u32(u32(68)+i*4)] for i in range(u32(64))]
    def type_list(offset):
        if not offset:return []
        return [types[u16(offset+4+2*i)] for i in range(u32(offset))]
    protos=[]
    for i in range(u32(72)):
        p=u32(76)+12*i
        protos.append("("+''.join(type_list(u32(p+8)))+")"+types[u32(p+4)])
    fields=[]
    for i in range(u32(80)):
        p=u32(84)+8*i
        fields.append((types[u16(p)],"field",strings_arr[u32(p+4)],types[u16(p+2)]))
    methods=[]
    for i in range(u32(88)):
        p=u32(92)+8*i
        methods.append((types[u16(p)],"method",strings_arr[u32(p+4)],protos[u16(p+2)]))
    definitions={}
    for i in range(u32(96)):
        p=u32(100)+32*i
        owner=types[u32(p)];flags=u32(p+4)
        supers=u32(p+8)
        parents=([types[supers]] if supers!=0xffffffff else [])+type_list(u32(p+12))
        members={}
        pos=u32(p+24)
        if pos:
            counts=[]
            for _ in range(4):
                count,pos=leb(pos);counts.append(count)
            for count,table,method in zip(counts,(fields,fields,methods,methods),(False,False,True,True)):
                idx=0
                for _ in range(count):
                    delta,pos=leb(pos);idx+=delta
                    access,pos=leb(pos)
                    if method:_,pos=leb(pos)
                    ref=table[idx]
                    if ref[0]!=owner:raise ValueError("Unexpected DEX member owner")
                    members[ref[1:]]=access
        definitions[owner]=Definition(flags,parents,members)
    return definitions,set(fields+methods)


def read_artifact(path):
    path=Path(path);definitions={};refs=set()
    def add(data):
        classes,targets=read_dex(data)
        if definitions.keys()&classes.keys():raise RuntimeError("Duplicate DEX class")
        definitions.update(classes);refs.update(targets)
    if path.is_dir():
        for p in sorted(path.rglob("*.dex")):
            if DEX_NAME.fullmatch(p.name):add(p.read_bytes())
    else:
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if DEX_NAME.fullmatch(n):add(z.read(n))
    if not definitions:raise RuntimeError("No DEX classes in "+str(path))
    return definitions,refs


def resolve(owner,member,definitions,platform,seen=None):
    seen=set() if seen is None else seen
    if owner in seen:return None,False
    seen.add(owner)
    definition=definitions.get(owner)
    if definition is None:return None,owner in platform or owner.startswith("[")
    flags=definition.members.get(member)
    if flags is not None:return (owner,flags),False
    # Constructors are never inherited.
    if member[0]=="method" and member[1] in ("<init>","<clinit>"):
        return None,False
    platform_possible=False
    for parent in definition.parents:
        found,uninspected=resolve(parent,member,definitions,platform,seen)
        if found:return found,False
        platform_possible|=uninspected
    return None,platform_possible


def audit_members(host_path,module_paths,platform=None):
    host,_=read_artifact(host_path);modules={};targets=set()
    for path in module_paths:
        definitions,refs=read_artifact(path)
        if modules.keys()&definitions.keys() or host.keys()&definitions.keys():
            raise RuntimeError("Module defines a class already provided by another artifact")
        modules.update(definitions);targets.update(refs)
    return audit_observed_members(host,modules,targets,platform)


def audit_observed_members(host,modules,targets,platform=None):
    """Audit DEX definitions/targets already read from verified local artifacts."""
    if host.keys()&modules.keys():
        raise RuntimeError("Module defines a class already provided by the host")
    combined=host|modules
    platform=platform_classes() if platform is None else platform
    issues=[];host_links=0;platform_uninspected=0;protected_links=0
    for owner,*rest in sorted(targets):
        member=tuple(rest)
        if owner not in combined:continue # separately checked by runtime type audit
        if owner in host and not host[owner].flags&PUBLIC:
            issues.append(f"non-public host owner {owner} for {member}")
        found,platform_possible=resolve(owner,member,combined,platform)
        if found:
            declaring,flags=found
            if declaring not in host:continue
            host_links+=1
            if not (flags&PUBLIC or flags&PROTECTED):
                issues.append(f"inaccessible host member {declaring} {member}")
            elif flags&PROTECTED and not flags&PUBLIC:
                protected_links+=1 # ART/call-site subclass access still tested at runtime.
        elif platform_possible:
            # Platform methods are supplied by the system; do not call this
            # a proven host link. A symbolic owner may inherit the SDK member.
            platform_uninspected+=1
            # Most classes inherit Object; only accept SDK candidates whose
            # actual name/signature is confirmed by the SDK index.
            if not sdk_member(owner,member,combined,platform):
                issues.append(f"missing inherited member {owner} {member}")
        else:
            issues.append(f"missing member {owner} {member}")
    if issues:raise RuntimeError("Cloud member ABI mismatch:\n"+"\n".join(issues[:40]))
    return {"hostLinks":host_links,"protectedHostLinks":protected_links,
            "platformInheritedCandidates":platform_uninspected}


def sdk_member(owner,member,definitions,platform):
    # All ordinary reference types inherit these public java.lang.Object
    # methods. Audit other SDK inheritance externally rather than allowing
    # arbitrary missing host methods merely because Object is an ancestor.
    if member[0]=="method" and (member[1],member[2]) in {
        ("toString","()Ljava/lang/String;"),("hashCode","()I"),
        ("equals","(Ljava/lang/Object;)Z"),("getClass","()Ljava/lang/Class;"),
        ("notify","()V"),("notifyAll","()V"),("wait","()V"),
        ("wait","(J)V"),("wait","(JI)V"),("clone","()Ljava/lang/Object;"),
        ("finalize","()V"),
    }:return True
    # Host View/Activity subclasses can legitimately inherit Android methods.
    # Confirm symbol against the current public SDK using class-file metadata.
    from verify_sdk_members import sdk_classes
    return sdk_classes().has_inherited_member(owner,member,definitions)


if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("--host",required=True)
    p.add_argument("--module",action="append",required=True)
    a=p.parse_args()
    print(audit_members(a.host,a.module))
