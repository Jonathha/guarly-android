package com.example.ui.zayon.touch;

import java.util.List;
import java.util.Arrays;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Metadata-only join: does not read MotionEvent or raw evdev events. */
final class TouchSourceSelection {
    static final class Kernel {
        final String path,name;
        final int vendor,product;
        final boolean compatible,confirmedIncompatible;
        final long dev,inode,rdev;
        Kernel(String p,String n,int v,int pr,boolean c,long d,long i,long r) {
            this(p,n,v,pr,c,false,d,i,r);
        }
        Kernel(String p,String n,int v,int pr,boolean c,boolean incompatible,long d,long i,long r) {
            path=p;name=n;vendor=v;product=pr;compatible=c;confirmedIncompatible=!c&&incompatible;
            dev=d;inode=i;rdev=r;
        }
    }
    static final class Framework {
        final int id,vendor,product,display,generation;
        final String name,descriptor;
        final boolean touchscreen,enabled,virtual;
        Framework(int i,String n,int v,int p,boolean t,boolean e,boolean vir,int d,String desc,int g) {
            id=i;name=n;vendor=v;product=p;touchscreen=t;enabled=e;virtual=vir;display=d;descriptor=desc;generation=g;
        }
    }
    static final class Selection {
        final Kernel kernel;
        final Framework framework;
        final String reason;
        Selection(Kernel k,Framework f,String r) {kernel=k;framework=f;reason=r;}
        boolean ok(){return kernel!=null && framework!=null;}
        boolean same(Selection other){
            if(other==null||!ok()||!other.ok())return false;
            Kernel b=other.kernel; Framework f=other.framework;
            return kernel.path.equals(b.path)&&kernel.name.equals(b.name)&&kernel.vendor==b.vendor
                &&kernel.product==b.product&&kernel.dev==b.dev&&kernel.inode==b.inode&&kernel.rdev==b.rdev
                &&framework.id==f.id&&framework.generation==f.generation&&framework.display==f.display
                &&framework.descriptor.equals(f.descriptor);
        }
    }
    static Selection fail(String r){return new Selection(null,null,r);}
    private static boolean same(Kernel k,Framework f){
        return k.name.equals(f.name)&&k.vendor==f.vendor&&k.product==f.product;
    }
    static Selection choose(List<Kernel> kernels,List<Framework> framework,int targetDisplay){
        if(targetDisplay<0)return fail("display-unavailable");
        Framework target=null;
        for(Framework f:framework)if(f.touchscreen&&f.enabled&&!f.virtual
                &&!f.name.startsWith("GuarlyTouch-")&&f.display==targetDisplay){
            if(target!=null)return fail("display-touchscreen-ambiguous");
            target=f;
        }
        if(target==null)return fail("display-touchscreen-unavailable");
        int count=0;
        // Count incompatible / non-touchscreen rows too: identical metadata is ambiguous.
        for(Framework f:framework)if(f.name.equals(target.name)&&f.vendor==target.vendor
                &&f.product==target.product)count++;
        if(count!=1)return fail("android-identity-ambiguous");
        Kernel source=null;
        for(Kernel k:kernels){
            // EventHub on Android may truncate names to about 79 bytes.
            // A longer matching prefix with the same IDs cannot prove identity.
            if(k.vendor==target.vendor&&k.product==target.product
                    &&target.name.getBytes(StandardCharsets.UTF_8).length>=78
                    &&!k.name.equals(target.name)&&k.name.startsWith(target.name))
                return fail("evdev-name-truncated");
            if(same(k,target)){
                if(source!=null)return fail("evdev-identity-ambiguous");
                source=k;
            }
        }
        if(source==null)return fail("evdev-identity-unmatched");
        if(!source.compatible)return fail(source.confirmedIncompatible
                ? "evdev-direct-type-b-incompatible" : "evdev-capability-unavailable");
        return new Selection(source,target,"ok");
    }
    // OEM may deny opening an unrelated event node; sysfs metadata can disambiguate it.
    // A sysfs-only node is never eligible for physical event routing.
    static TouchSourceSelection.Kernel metadataOnlyFromSysfs(File base,String path){
        try{
            String n=readAttribute(new File(base,"name"));
            String v=readAttribute(new File(base,"id/vendor")),p=readAttribute(new File(base,"id/product"));
            if(n.isEmpty()||!v.matches("[0-9a-fA-F]{1,4}")||!p.matches("[0-9a-fA-F]{1,4}"))return null;
            return new TouchSourceSelection.Kernel(path,n,Integer.parseInt(v,16),Integer.parseInt(p,16),false,0,0,0);
        }catch(IOException|RuntimeException e){return null;}
    }
    private static String readAttribute(File path)throws IOException{
        byte[] b=new byte[512];
        try(FileInputStream stream=new FileInputStream(path); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            int n;
            while((n=stream.read(b))!=-1){
                if(n==0||out.size()+n>4096)throw new IOException("invalid attribute");
                out.write(b,0,n);
            }
            byte[] raw=out.toByteArray();String s=new String(raw,StandardCharsets.UTF_8);
            if(!Arrays.equals(raw,s.getBytes(StandardCharsets.UTF_8))||!s.endsWith("\n"))
                throw new IOException("invalid attribute");
            s=s.substring(0,s.length()-1);
            if(s.indexOf('\n')>=0||s.indexOf('\0')>=0)throw new IOException("invalid attribute");
            return s;
        }
    }
}
