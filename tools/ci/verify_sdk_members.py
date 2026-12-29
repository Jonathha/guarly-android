"""Minimal public SDK class-file symbol reader for the compiled DEX linkage audit."""
from functools import lru_cache
from pathlib import Path
import os
import struct
import zipfile


class SdkSymbols:
    def __init__(self,path):
        self.archive=zipfile.ZipFile(path)

    @lru_cache(maxsize=None)
    def read(self,owner):
        if not owner.startswith("L") or not owner.endswith(";"):return None
        try: data=self.archive.read(owner[1:-1]+".class")
        except KeyError:return None
        if data[:4]!=b"\xca\xfe\xba\xbe":raise ValueError("Invalid SDK class file")
        u16=lambda n:struct.unpack_from(">H",data,n)[0]
        u32=lambda n:struct.unpack_from(">I",data,n)[0]
        count=u16(8);cp=[None]*count;pos=10;i=1
        while i<count:
            tag=data[pos];pos+=1
            if tag==1:
                size=u16(pos);pos+=2;cp[i]=data[pos:pos+size].decode("utf-8","replace");pos+=size
            elif tag in (3,4):pos+=4
            elif tag in (5,6):pos+=8;i+=1
            elif tag in (7,8,16,19,20):cp[i]=u16(pos);pos+=2
            elif tag in (9,10,11,12,17,18):pos+=4
            elif tag==15:pos+=3
            else:raise ValueError("Unsupported SDK constant-pool tag "+str(tag))
            i+=1
        def class_name(index):
            return "L"+cp[cp[index]]+";" if index else None
        supertype=class_name(u16(pos+4))
        pos+=6
        count=u16(pos);pos+=2
        parents=([supertype] if supertype else [])+[class_name(u16(pos+2*j)) for j in range(count)]
        pos+=2*count
        members={}
        for kind in ("field","method"):
            count=u16(pos);pos+=2
            for _ in range(count):
                flags=u16(pos);name=cp[u16(pos+2)];descriptor=cp[u16(pos+4)]
                attributes=u16(pos+6);pos+=8
                members[kind,name,descriptor]=flags
                for _ in range(attributes):
                    size=u32(pos+2);pos+=6+size
        return parents,members

    def has_inherited_member(self,owner,member,definitions):
        seen=set()
        def visit(name):
            if name in seen:return False
            seen.add(name)
            if name in definitions:
                return any(visit(parent) for parent in definitions[name].parents)
            item=self.read(name)
            if item is None:return False
            parents,members=item
            flags=members.get(member)
            if flags is not None and flags&5:return True
            if member[1] in ("<init>","<clinit>"):return False
            return any(visit(parent) for parent in parents)
        return visit(owner)


@lru_cache(maxsize=1)
def sdk_classes():
    sdk=Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    return SdkSymbols(sdk/"platforms/android-36.1/android.jar")
