package com.example.ui.zayon.touch;

import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.RemoteException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.view.InputDevice;
import android.view.MotionEvent;
import androidx.annotation.Keep;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

@Keep
public final class ManualTouchUserService extends Binder {
    static final String DESCRIPTOR = "com.example.ui.zayon.touch.ManualTouchUserService.v2";
    static final int START = IBinder.FIRST_CALL_TRANSACTION;
    static final int VERIFY_DISPLAY = IBinder.FIRST_CALL_TRANSACTION + 1;
    static final int DISCOVER = IBinder.FIRST_CALL_TRANSACTION + 2;
    static final int SHIZUKU_DESTROY = 16777115;
    static final String VERIFY_UNAVAILABLE="display-verification-unavailable";
    static final String VERIFY_TOPOLOGY_CHANGED="input-topology-changed";
    static final String VERIFY_SYNTHETIC_MISSING="synthetic-display-disappeared";
    private final int expectedUid;
    private final Context serviceContext;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile boolean running;
    private volatile TouchSourceSelection.Selection discovered;
    private TouchTopologyFingerprint verifiedTopology;
    private final IBinder.DeathRecipient ownerDeath = () -> System.exit(0);
    @Keep public ManualTouchUserService() { expectedUid = -1; serviceContext = null; }
    @Keep public ManualTouchUserService(Context context) {
        expectedUid = context == null ? -1 : context.getApplicationInfo().uid;
        serviceContext = context;
    }

    @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
            throws RemoteException {
        if (code == INTERFACE_TRANSACTION) {
            if (reply != null) reply.writeString(DESCRIPTOR);
            return true;
        }
        if (code == SHIZUKU_DESTROY) {
            int uid = Binder.getCallingUid();
            if (uid != expectedUid && uid != Process.myUid()) throw new SecurityException("owner required");
            if (reply != null) reply.writeNoException();
            System.exit(0);
            return true;
        }
        if (code != START && code != VERIFY_DISPLAY && code != DISCOVER) return super.onTransact(code, data, reply, flags);
        if (expectedUid < 0 || Binder.getCallingUid() != expectedUid || Process.myUid() != 2000)
            throw new SecurityException("Guarly/Shizuku shell owner required");
        if (reply == null) return false;
        data.enforceInterface(DESCRIPTOR);
        if(code==DISCOVER){
            int display=data.readInt();
            ManualTouchDiscovery.Result source=null;
            String failure="native-unavailable";
            ParcelFileDescriptor archive=null;
            try {
                String token=data.readString(), moduleId=data.readString();
                archive=ParcelFileDescriptor.CREATOR.createFromParcel(data);
                synchronized(this){
                    if (!started.get()) discovered=null;
                    if(display>=0&&data.dataAvail()==0&&!started.get()){
                        TouchNativeTransfer.Result loaded=TouchNativeTransfer.load(serviceContext,archive,token,moduleId);
                        if(loaded==TouchNativeTransfer.Result.READY){
                            source=ManualTouchDiscovery.discover(display,true);
                            discovered=source.selection();
                        }else{
                            discovered=null;
                            if(loaded==TouchNativeTransfer.Result.LOAD_FAILED)failure="native-load-failed";
                        }
                    }
                }
            }catch(RuntimeException|LinkageError rejected){
                synchronized(this){if(!started.get()) discovered=null;}
            }finally{close(archive);}
            reply.writeNoException(); reply.writeString(source==null?null:source.path());
            reply.writeString(source==null?failure:source.reason());
            return true;
        }
        if (code == VERIFY_DISPLAY) {
            int id = data.readInt();
            String name = data.readString();
            int display = data.readInt();
            String failure=data.dataAvail()==0?verifyDisplayFailure(id,name,display):VERIFY_UNAVAILABLE;
            reply.writeNoException(); reply.writeInt(failure==null?1:0);
            reply.writeString(failure);
            return true;
        }
        String moduleToken=data.readString(), moduleId=data.readString();
        IBinder owner = data.readStrongBinder();
        String device = data.readString();
        float gainX = data.readFloat(), gainY = data.readFloat();
        int rotation = data.readInt(), zone=data.readInt();
        float focusX=data.readFloat(),focusY=data.readFloat(),radiusX=data.readFloat(),radiusY=data.readFloat();
        boolean acceleration=data.readInt()!=0;
        ParcelFileDescriptor control = null, status = null;
        boolean accepted = false;
        try {
            control = ParcelFileDescriptor.CREATOR.createFromParcel(data);
            status = ParcelFileDescriptor.CREATOR.createFromParcel(data);
            if (data.dataAvail() == 0 && TouchNativeTransfer.matches(moduleToken,moduleId)) accepted = start(owner,device,gainX,gainY,rotation,zone,focusX,focusY,radiusX,radiusY,acceleration,control,status);
        } finally {
            if (!accepted) { close(control); close(status); }
        }
        reply.writeNoException(); reply.writeInt(accepted ? 1 : 0);
        return true;
    }

    private boolean pipePairValid(ParcelFileDescriptor read,ParcelFileDescriptor write) {
        if(read==null||write==null)return false;
        try {
            StructStat a=Os.fstat(read.getFileDescriptor()),b=Os.fstat(write.getFileDescriptor());
            if(!OsConstants.S_ISFIFO(a.st_mode)||!OsConstants.S_ISFIFO(b.st_mode)
                    || (a.st_dev==b.st_dev&&a.st_ino==b.st_ino))return false;
            return (Os.fcntlInt(read.getFileDescriptor(),OsConstants.F_GETFL,0)&OsConstants.O_ACCMODE)==OsConstants.O_RDONLY
                && (Os.fcntlInt(write.getFileDescriptor(),OsConstants.F_GETFL,0)&OsConstants.O_ACCMODE)==OsConstants.O_WRONLY;
        }catch(android.system.ErrnoException|RuntimeException e){return false;}
    }
    private synchronized boolean start(IBinder owner,String device,float x,float y,int rotation,int zone,float focusX,float focusY,float radiusX,float radiusY,boolean acceleration,
                          ParcelFileDescriptor control,ParcelFileDescriptor status) {
        if (owner == null || !owner.isBinderAlive() || device == null
                || !device.matches("/dev/input/event[0-9]{1,5}")
                || !validGain(x) || !validGain(y) || rotation < 0 || rotation > 3
                || !pipePairValid(control,status)) return false;
        final TouchSourceSelection.Selection pinned=discovered;
        if(pinned==null||!pinned.ok()||!device.equals(pinned.kernel.path)
                ||!pinned.same(ManualTouchDiscovery.discover(pinned.framework.display).selection())
                ||!started.compareAndSet(false,true))return false;
        try {
            if(!TouchNativeTransfer.isLoaded())return false;
            owner.linkToDeath(ownerDeath, 0);
        } catch (LinkageError | RemoteException | RuntimeException e) {
            return false;
        }
        running = true;
        try {
            new Thread(() -> {
                int ci=-1, so=-1;
                try {
                    ci=control.detachFd(); so=status.detachFd();
                    nativeRun(device,pinned.kernel.name,pinned.kernel.vendor,pinned.kernel.product,
                        pinned.kernel.dev,pinned.kernel.inode,pinned.kernel.rdev,x,y,rotation,zone,focusX,focusY,radiusX,radiusY,acceleration,ci,so);
                } catch (UnsatisfiedLinkError e) {
                    closeDetached(ci); closeDetached(so);
                } catch (RuntimeException e) {
                    // A Java-side fd detach failure is terminal; the process exits below.
                } finally {
                    close(control); close(status);
                    running=false;
                    try {owner.unlinkToDeath(ownerDeath,0);} catch(RuntimeException ignored){}
                    System.exit(0);
                }
            },"guarly-manual-touch-native").start();
            return true;
        } catch (RuntimeException | Error e) {
            running=false;
            try {owner.unlinkToDeath(ownerDeath,0);} catch(RuntimeException ignored){}
            return false;
        }
    }

    // Distinguish a proved topology race from missing permission, invalid
    // association, ambiguity or any unknown verification result. Only the
    // former can be retried, always after the old service is retired.
    static String selectionFailure(TouchSourceSelection.Selection pinned,
                                   TouchSourceSelection.Selection observed) {
        if(pinned==null||!pinned.ok()||observed==null)return VERIFY_UNAVAILABLE;
        if(pinned.same(observed))return null;
        if(observed.ok()||VERIFY_TOPOLOGY_CHANGED.equals(observed.reason)
                ||"android-device-changed".equals(observed.reason))return VERIFY_TOPOLOGY_CHANGED;
        return VERIFY_UNAVAILABLE;
    }
    static boolean syntheticMissing(boolean complete,boolean expectedIdListed,int matchingNames) {
        return complete&&!expectedIdListed&&matchingNames==0;
    }
    static boolean uniqueSynthetic(boolean complete,int matchingNames) {
        return complete&&matchingNames==1;
    }
    static boolean uniqueSyntheticId(boolean complete,int matchingNames,int matchingId,int expectedId) {
        return uniqueSynthetic(complete,matchingNames)&&expectedId>=0&&matchingId==expectedId;
    }
    private synchronized String verifyDisplayFailure(int id,String name,int displayId) {
        if (!running || id < 0 || displayId < 0 || name==null
                || !name.matches("GuarlyTouch-"+Process.myPid()+"-[0-9]{1,19}")) return VERIFY_UNAVAILABLE;
        try {
            TouchSourceSelection.Selection pinned=discovered;
            if(pinned==null||!pinned.ok()||pinned.framework.display!=displayId)return VERIFY_UNAVAILABLE;
            TouchTopologyFingerprint currentTopology=ManualTouchDiscovery.topologyStamp();
            if(currentTopology==null||!currentTopology.same(verifiedTopology)
                    ||!ManualTouchDiscovery.pinnedPathUnchanged(pinned.kernel)) {
                ManualTouchDiscovery.Result result=ManualTouchDiscovery.discover(displayId);
                String failure=selectionFailure(pinned,result.selection());
                if(failure!=null)return failure;
                verifiedTopology=result.topology;
            }
            InputDevice d=null;
            int count=0,matchingId=-1;
            boolean complete=true,expectedIdListed=false;
            for (int other : InputDevice.getDeviceIds()) {
                if(other==id)expectedIdListed=true;
                InputDevice item=InputDevice.getDevice(other);
                if(item==null){complete=false;continue;}
                if(other==id)d=item;
                if(name.equals(item.getName())){count++;matchingId=other;}
            }
            if(syntheticMissing(complete,expectedIdListed,count))return VERIFY_SYNTHETIC_MISSING;
            // Use the same enumerated object and its exact ID for association,
            // rather than a stale pre-enumeration lookup of the old device.
            if(!uniqueSyntheticId(complete,count,matchingId,id)||!matches(d,name))return VERIFY_UNAVAILABLE;
            Method m=InputDevice.class.getDeclaredMethod("getAssociatedDisplayId");
            Object result=m.invoke(d);
            return result instanceof Integer&&(Integer)result==displayId?null:VERIFY_UNAVAILABLE;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return VERIFY_UNAVAILABLE;
        }
    }
    static boolean matches(InputDevice d,String name) {
        if (d==null || !name.equals(d.getName()) || !d.isEnabled()
                || !d.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)) return false;
        return validRange(d.getMotionRange(MotionEvent.AXIS_X,InputDevice.SOURCE_TOUCHSCREEN))
                && validRange(d.getMotionRange(MotionEvent.AXIS_Y,InputDevice.SOURCE_TOUCHSCREEN));
    }
    private static boolean validRange(InputDevice.MotionRange range) {
        return range!=null && Float.isFinite(range.getMin()) && Float.isFinite(range.getMax())
                && range.getMax()>range.getMin();
    }
    static boolean validGain(float g) { return Float.isFinite(g)&&g>=1f&&g<=5f; }
    static void close(ParcelFileDescriptor fd) { if(fd!=null) try {fd.close();}catch(java.io.IOException ignored){} }
    private static void closeDetached(int fd) { if(fd>=0)close(ParcelFileDescriptor.adoptFd(fd)); }
    @Keep private static native int nativeRun(String device,String expectedName,int expectedVendor,int expectedProduct,
        long dev,long inode,long rdev,float x,float y,int rotation,int zone,float focusX,float focusY,
        float radiusX,float radiusY,boolean acceleration,int controlFd,int statusFd);
}
