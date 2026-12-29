package com.example.ui.zayon.touch;

import android.os.Process;
import android.system.Os;
import android.system.StructStat;
import android.system.OsConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import androidx.annotation.Keep;
import java.io.File;
import java.io.FileDescriptor;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Runs only inside the Shizuku Shell UserService. Metadata only; no grabs or event reads. */
@Keep final class ManualTouchDiscovery {
    static final class Result {
        private final TouchSourceSelection.Selection value;
        final TouchTopologyFingerprint topology;
        Result(TouchSourceSelection.Selection v){this(v,null);}
        Result(TouchSourceSelection.Selection v,TouchTopologyFingerprint t){value=v;topology=t;}
        String path(){return value.ok()?value.kernel.path:null;}
        String reason(){return value.reason;}
        TouchSourceSelection.Selection selection(){return value;}
    }
    private static Result fail(String r){return new Result(TouchSourceSelection.fail(r));}
    static Result discover(int displayId){return discover(displayId,false);}
    static Result discover(int displayId,boolean diagnosticAttempt){
        if(Process.myUid()!=2000)return fail("shell-required");
        if(displayId<0)return fail("display-unavailable");
        if(!TouchNativeTransfer.isLoaded())return fail("native-unavailable");
        try{
            TouchTopologyFingerprint beforeTopology=topologyStamp();
            File dir=new File("/dev/input");
            String[] names=dir.list((d,n)->n.matches("event[0-9]{1,5}"));
            if(names==null||names.length==0)return fail("evdev-list-unavailable");
            Arrays.sort(names);
            List<TouchSourceSelection.Kernel> kernels=new ArrayList<>();
            List<NonAbsExclusion> excluded=new ArrayList<>();
            ProcInputMetadata.Read proc=null;
            String firstProcEvent=null;
            byte[] firstProcNative=null;
            for(String name:names){
                String p="/dev/input/"+name;
                byte[] data=nativeProbe(p);
                if(data==null||data.length<=36){
                    TouchSourceSelection.Kernel sysfs=TouchSourceSelection.metadataOnlyFromSysfs(new File("/sys/class/input/"+name+"/device"),p);
                    if(sysfs==null) {
                        // An inaccessible unrelated node is not automatically harmless.
                        // Accept it only as metadata if the kernel reports a complete,
                        // exact event-handler identity. It remains incompatible for routing.
                        if(proc==null){
                            if(diagnosticAttempt){firstProcEvent=name;firstProcNative=data;}
                            proc=readProcInput();
                        }
                        if(proc.metadata==null){
                            // The device remains unknown unless a fresh, full kernel
                            // event-type bitmap positively establishes no EV_ABS.
                            // Neither a failed open nor failed/short ioctl can exclude it.
                            NonAbsExclusion nonTouch=NonAbsExclusion.of(p,nativeNoAbsProof(p));
                            if(nonTouch==null)return metadataFailure(proc.failureCode(),name,data,diagnosticAttempt);
                            excluded.add(nonTouch);
                            continue;
                        }
                        sysfs=proc.metadata.get(name);
                        if(sysfs==null)return metadataFailure("evdev-metadata-unavailable:proc-event-missing",name,data,diagnosticAttempt);
                    }
                    kernels.add(sysfs);
                    continue;
                }
                ByteBuffer b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
                int compat=b.getInt(),vendor=b.getInt(),product=b.getInt();
                long dev=b.getLong(),ino=b.getLong(),rdev=b.getLong();
                byte[] raw=new byte[b.remaining()];b.get(raw);
                String deviceName=new String(raw,StandardCharsets.UTF_8);
                if(deviceName.isEmpty()||!Arrays.equals(raw,deviceName.getBytes(StandardCharsets.UTF_8)))
                    return fail("evdev-name-unavailable");
                kernels.add(new TouchSourceSelection.Kernel(p,deviceName,vendor,product,compat==1,compat==2,dev,ino,rdev));
            }
            Method associated=InputDevice.class.getDeclaredMethod("getAssociatedDisplayId");
            Method generation=InputDevice.class.getDeclaredMethod("getGeneration");
            int[] ids=InputDevice.getDeviceIds();
            Arrays.sort(ids);
            List<TouchSourceSelection.Framework> framework=new ArrayList<>();
            for(int id:ids){
                InputDevice d=InputDevice.getDevice(id);
                if(d==null)return fail("android-device-changed");
                boolean touch=d.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)
                    && validRange(d.getMotionRange(MotionEvent.AXIS_X,InputDevice.SOURCE_TOUCHSCREEN))
                    && validRange(d.getMotionRange(MotionEvent.AXIS_Y,InputDevice.SOURCE_TOUCHSCREEN));
                int display=-1;
                if(touch&&d.isEnabled()&&!d.isVirtual()){
                    Object result=associated.invoke(d);
                    if(!(result instanceof Integer)) return fail("display-association-unavailable");
                    display=(Integer)result;
                    if(display<0&&!d.getName().startsWith("GuarlyTouch-"))return fail("display-association-unavailable");
                }
                framework.add(new TouchSourceSelection.Framework(id,d.getName(),d.getVendorId(),d.getProductId(),
                    touch,d.isEnabled(),d.isVirtual(),display,d.getDescriptor(),(Integer)generation.invoke(d)));
            }
            String[] after=dir.list((d,n)->n.matches("event[0-9]{1,5}"));
            int[] idsAfter=InputDevice.getDeviceIds();
            if(after==null)return fail("evdev-list-unavailable");
            Arrays.sort(after);Arrays.sort(idsAfter);
            if(!Arrays.equals(names,after)||!Arrays.equals(ids,idsAfter))return fail("input-topology-changed");
            TouchTopologyFingerprint afterTopology=topologyStamp();
            if(beforeTopology!=null&&afterTopology!=null&&!beforeTopology.same(afterTopology))
                return fail("input-topology-changed");
            if(proc!=null&&proc.metadata!=null) {
                String error=proc.verifyAgainst(readProcInput(),names,kernels);
                if(error!=null) {
                    if(firstProcEvent!=null&&error.startsWith("evdev-metadata-unavailable"))
                        return metadataFailure(error,firstProcEvent,firstProcNative,diagnosticAttempt);
                    return fail(error);
                }
                // Do not cache a proof that cannot be rechecked from complete
                // native/sysfs identity alone. Every VERIFY must recheck proc.
                afterTopology=null;
            }
            if(!excluded.isEmpty()) {
                // Unknown identity can be omitted only with fresh positive proof
                // and a complete, stable topology. Recheck every omitted node.
                if(beforeTopology==null||afterTopology==null)
                    return fail("evdev-metadata-unavailable:nonabs-topology-unverified");
                for(NonAbsExclusion proof:excluded)
                    if(!proof.boundTo(beforeTopology)||!proof.boundTo(afterTopology)
                            ||!proof.unchanged(nativeNoAbsProof(proof.path)))return fail("input-topology-changed");
                TouchTopologyFingerprint confirmed=topologyStamp();
                if(confirmed==null||!beforeTopology.same(confirmed))
                    return fail("input-topology-changed");
                for(NonAbsExclusion proof:excluded)
                    if(!proof.boundTo(confirmed))return fail("input-topology-changed");
                // Excluded nodes need a fresh proof each START/VERIFY, not a
                // cached identity decision based only on their path metadata.
                afterTopology=null;
            }
            // A null/incomplete stamp does not make an otherwise supported phone
            // unusable; the service will simply repeat full discovery on each check.
            return new Result(TouchSourceSelection.choose(kernels,framework,displayId),
                    beforeTopology!=null&&afterTopology!=null?afterTopology:null);
        }catch(ReflectiveOperationException e){return fail("display-association-unavailable");}
        catch(RuntimeException|LinkageError e){return fail("input-metadata-unavailable");}
    }
    /**
     * Cheap topology identity, with no evdev opens/capability ioctls. The
     * cached full selection is valid only when every entry is identical.
     * Missing metadata means no cache hit (full discovery remains authoritative).
     */
    static TouchTopologyFingerprint topologyStamp(){
        try {
            TouchTopologyFingerprint stamp=new TouchTopologyFingerprint();
            File dir=new File("/dev/input");
            String[] names=dir.list((d,n)->n.matches("event[0-9]{1,5}"));
            if(names==null||names.length==0)return null;
            Arrays.sort(names);
            for(String n:names) {
                StructStat st=Os.lstat("/dev/input/"+n);
                if(!OsConstants.S_ISCHR(st.st_mode))return null;
                stamp.event(n,st.st_dev,st.st_ino,st.st_rdev,st.st_mode,st.st_uid,st.st_gid,st.st_ctime);
            }
            int[] ids=InputDevice.getDeviceIds();
            Arrays.sort(ids);
            Method associated=InputDevice.class.getDeclaredMethod("getAssociatedDisplayId");
            Method generation=InputDevice.class.getDeclaredMethod("getGeneration");
            for(int id:ids) {
                InputDevice d=InputDevice.getDevice(id);
                if(d==null)return null;
                InputDevice.MotionRange x=d.getMotionRange(MotionEvent.AXIS_X,InputDevice.SOURCE_TOUCHSCREEN);
                InputDevice.MotionRange y=d.getMotionRange(MotionEvent.AXIS_Y,InputDevice.SOURCE_TOUCHSCREEN);
                boolean touch=d.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)&&validRange(x)&&validRange(y);
                Object gen=generation.invoke(d);
                if(!(gen instanceof Integer))return null;
                int display=-1;
                if(touch&&d.isEnabled()&&!d.isVirtual()) {
                    Object association=associated.invoke(d);
                    if(!(association instanceof Integer))return null;
                    display=(Integer)association;
                }
                stamp.framework(id,d.getName(),d.getDescriptor(),d.getVendorId(),d.getProductId(),
                        d.getSources(),d.isEnabled(),d.isVirtual(),(Integer)gen,touch,
                        touch?x.getMin():0f,touch?x.getMax():0f,
                        touch?y.getMin():0f,touch?y.getMax():0f,display);
            }
            String[] namesAfter=dir.list((d,n)->n.matches("event[0-9]{1,5}"));
            int[] idsAfter=InputDevice.getDeviceIds();
            if(namesAfter==null)return null;
            Arrays.sort(namesAfter);Arrays.sort(idsAfter);
            return Arrays.equals(names,namesAfter)&&Arrays.equals(ids,idsAfter)?stamp:null;
        }catch(android.system.ErrnoException|ReflectiveOperationException|RuntimeException|LinkageError e){
            return null;
        }
    }
    static boolean pinnedPathUnchanged(TouchSourceSelection.Kernel selected){
        try {
            StructStat st=Os.lstat(selected.path);
            return OsConstants.S_ISCHR(st.st_mode)&&st.st_dev==selected.dev&&st.st_ino==selected.inode&&st.st_rdev==selected.rdev;
        }catch(android.system.ErrnoException|RuntimeException e){return false;}
    }
    // Called only when the initial DISCOVER cannot identify an event.
    // Extra reads are diagnostic, never replacements for the strict selection proof.
    private static Result metadataFailure(String reason,String event,byte[] nativeData,boolean diagnosticAttempt) {
        if(!diagnosticAttempt)return fail(reason);
        String sysfs=diagnoseSysfs(event);
        int[] uinput=null;
        try{uinput=nativeUinputProbe();}catch(RuntimeException|LinkageError ignored){}
        return fail(TouchProbeDiagnostics.terminalMetadata(reason,event,nativeData,sysfs,uinput));
    }
    private static String diagnoseSysfs(String event){
        if(!event.matches("event[0-9]{1,5}"))return "no-detail";
        String[] attrs={"name","id/vendor","id/product"};
        for(String attr:attrs) {
            FileDescriptor fd=null;
            String stage="open";
            try{
                fd=Os.open("/sys/class/input/"+event+"/device/"+attr,
                        OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
                stage="read";
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buffer=new byte[512];
                int count;
                while((count=Os.read(fd,buffer,0,buffer.length))>0){
                    if(out.size()+count>4096)return attr+":too-large";
                    out.write(buffer,0,count);
                }
                if(count<0)return attr+":read-error";
                byte[] raw=out.toByteArray();
                String value=new String(raw,StandardCharsets.UTF_8);
                if(!Arrays.equals(raw,value.getBytes(StandardCharsets.UTF_8))||!value.endsWith("\n"))
                    return attr+":malformed";
                value=value.substring(0,value.length()-1);
                if(value.isEmpty()||value.indexOf('\n')>=0||value.indexOf('\0')>=0
                        ||(!"name".equals(attr)&&!value.matches("[0-9a-fA-F]{1,4}")))return attr+":malformed";
            }catch(android.system.ErrnoException error){
                return attr+":"+stage+":errno="+error.errno;
            }catch(java.io.IOException|RuntimeException error){
                return attr+":"+stage+":error";
            }finally{
                if(fd!=null)try{Os.close(fd);}catch(android.system.ErrnoException ignored){}
            }
        }
        return "reread-ok";
    }

    private static ProcInputMetadata.Read readProcInput(){
        FileDescriptor fd=null;
        try {
            fd=Os.open("/proc/bus/input/devices",OsConstants.O_RDONLY|OsConstants.O_CLOEXEC|OsConstants.O_NOFOLLOW,0);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buffer=new byte[4096];
            int count;
            while((count=Os.read(fd,buffer,0,buffer.length))>0) {
                if(out.size()+count>ProcInputMetadata.MAX_BYTES)
                    return ProcInputMetadata.Read.unavailable("proc-input-too-large");
                out.write(buffer,0,count);
            }
            if(count<0)return ProcInputMetadata.Read.unavailable("proc-input-read-error");
            return ProcInputMetadata.Read.fromBytes(out.toByteArray());
        }catch(android.system.ErrnoException error){
            if(error.errno==OsConstants.EACCES||error.errno==OsConstants.EPERM)
                return ProcInputMetadata.Read.unavailable("proc-input-denied");
            if(error.errno==OsConstants.ENOENT)
                return ProcInputMetadata.Read.unavailable("proc-input-missing");
            return ProcInputMetadata.Read.unavailable("proc-input-read-error");
        }catch(java.io.IOException|RuntimeException error){
            return ProcInputMetadata.Read.unavailable("proc-input-read-error");
        }finally{
            if(fd!=null)try{Os.close(fd);}catch(android.system.ErrnoException ignored){}
        }
    }
    private static boolean validRange(InputDevice.MotionRange r){
        return r!=null&&Float.isFinite(r.getMin())&&Float.isFinite(r.getMax())&&r.getMax()>r.getMin();
    }
    @Keep private static native byte[] nativeProbe(String path);
    @Keep private static native int[] nativeUinputProbe();
    @Keep private static native long[] nativeNoAbsProof(String path);
}
