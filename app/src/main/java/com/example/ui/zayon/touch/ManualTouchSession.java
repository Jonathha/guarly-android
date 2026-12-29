package com.example.ui.zayon.touch;

import android.content.ComponentName;
import android.content.Context;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.view.InputDevice;
import com.example.cloud.ui.CloudNativeLibraries;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import rikka.shizuku.Shizuku;

public final class ManualTouchSession implements AutoCloseable {
    /** Must check the existing live Game Space session/grant, actual focused game,
     * interactive/unlocked screen, current display/rotation, no modal and fresh evidence. */
    public interface Guard { boolean allowedNow(); }
    private final IBinder remote;
    private final IBinder shizukuServer;
    private final Guard guard;
    private final String moduleToken, moduleId;
    private final Binder owner = new Binder();
    private final Set<Integer> before = new HashSet<>();
    private final ParcelFileDescriptor control, status;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Object stateLock = new Object();
    private final Thread sessionWorker;
    private final IBinder.DeathRecipient death = this::close;
    private volatile boolean active;
    private volatile long watchdogDeadline;
    private volatile boolean startAttempted;
    private volatile String failureReason;
    private String name;
    private int deviceId = -1, display = -1;

    public static Shizuku.UserServiceArgs serviceArgs(Context context,int version) {
        return new Shizuku.UserServiceArgs(new ComponentName(context,ManualTouchUserService.class))
                .tag("guarly_manual_touch_v2").processNameSuffix("manual_touch")
                .daemon(false).debuggable(false).version(version);
    }
    /** Local identity lookup: no permission IPC on the UI thread. */
    static IBinder currentShizukuBinder() {
        try {
            IBinder binder=Shizuku.getBinder();
            return binder!=null&&binder.isBinderAlive()?binder:null;
        } catch (RuntimeException|LinkageError error) { return null; }
    }
    static boolean sameShizukuBinder(IBinder expected) {
        return expected!=null&&expected==currentShizukuBinder();
    }
    public static boolean shizukuAvailable() {
        return shizukuAvailable(currentShizukuBinder());
    }
    static boolean shizukuAvailable(IBinder expected) {
        try {
            if (!sameShizukuBinder(expected) || !Shizuku.pingBinder() || Shizuku.isPreV11()
                    || Shizuku.getVersion()<13 || !sameShizukuBinder(expected)) return false;
            // A grant from a newly connected server never authorizes an older
            // UserService. Check the pinned server before and after its IPC.
            moe.shizuku.server.IShizukuService service=moe.shizuku.server.IShizukuService.Stub.asInterface(expected);
            return service!=null && service.checkSelfPermission() && sameShizukuBinder(expected);
        } catch (RemoteException | RuntimeException | LinkageError e) { return false; }
    }
    private ManualTouchSession(IBinder remote,IBinder shizukuServer,Guard guard,ParcelFileDescriptor control,ParcelFileDescriptor status,
                               String moduleToken,String moduleId) {
        this.remote=remote; this.shizukuServer=shizukuServer; this.guard=guard; this.control=control; this.status=status;
        this.moduleToken=moduleToken; this.moduleId=moduleId;
        this.sessionWorker=Thread.currentThread();
        for(int id: InputDevice.getDeviceIds()) before.add(id);
    }

    public static ManualTouchSession probe(IBinder remote,Guard gate,String physicalPath,
                                           float x,float y,int rotation) throws IOException {
        return probe(remote,gate,physicalPath,x,y,rotation,1);
    }
    public static ManualTouchSession probe(IBinder remote,Guard gate,String physicalPath,
                                           float x,float y,int rotation,int zone) throws IOException {
        return probe(remote,gate,physicalPath,x,y,rotation,zone,.5f,.5f,.25f,.25f,false);
    }
    public static ManualTouchSession probe(IBinder remote,Guard gate,String physicalPath,
                                           float x,float y,int rotation,int zone,float focusX,float focusY,
                                           float radiusX,float radiusY,boolean acceleration) throws IOException {
        worker();
        final IBinder server=currentShizukuBinder();
        if (gate==null || !safeGate(gate) || !shizukuAvailable(server) || remote==null
                || !remote.isBinderAlive() || physicalPath==null || !physicalPath.matches("/dev/input/event[0-9]{1,5}")
                || !ManualTouchUserService.validGain(x)||!ManualTouchUserService.validGain(y)
                || rotation<0||rotation>3) throw new IOException("touch unavailable");
        String token=CloudNativeLibraries.verifiedModuleTokenOrNull();
        String module=CloudNativeLibraries.moduleIdOrNull(TouchNativeTransfer.LIBRARY);
        if(token==null||module==null||token.length()>TouchNativeTransfer.MAX_TOKEN_CHARS)
            throw new IOException("native module unauthorized");
        ParcelFileDescriptor[] c=null,s=null; ManualTouchSession result=null;
        boolean success=false;
        try {
            c=ParcelFileDescriptor.createPipe(); s=ParcelFileDescriptor.createPipe();
            result=new ManualTouchSession(remote,server,gate,c[1],s[0],token,module);
            setNonBlocking(c[1]); setNonBlocking(s[0]);
            remote.linkToDeath(result.death,0);
            if (!result.allowed() || !result.start(physicalPath,x,y,rotation,zone,focusX,focusY,radiusX,radiusY,acceleration,c[0],s[1]))
                throw new IOException("probe rejected");
            if(!result.allowed()) throw new IOException("touch no longer authorized");
            result.watchdogDeadline=SystemClock.elapsedRealtime()+9000;
            result.startWatchdog();
            success=true; return result;
        } catch (RemoteException | ErrnoException | RuntimeException | LinkageError exception) {
            throw new IOException("probe failed",exception);
        } finally {
            if(c!=null) ManualTouchUserService.close(c[0]);
            if(s!=null) ManualTouchUserService.close(s[1]);
            if(!success) {
                if(result!=null) result.close();
                else { if(c!=null) ManualTouchUserService.close(c[1]); if(s!=null) ManualTouchUserService.close(s[0]); }
            }
        }
    }
    static boolean moduleReady() {
        return CloudNativeLibraries.verifiedModuleTokenOrNull() != null
                && CloudNativeLibraries.moduleIdOrNull(TouchNativeTransfer.LIBRARY) != null;
    }
    public static final class Discovery {
        public final String path, reason;
        private Discovery(String p,String r){path=p;reason=r;}
    }
    public static Discovery discoverWithReason(IBinder remote,int displayId) throws RemoteException {
        worker();
        if(remote==null||!remote.isBinderAlive()||displayId<0)return new Discovery(null,"discovery-unavailable");
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        ParcelFileDescriptor source=null;
        try{
            String token=CloudNativeLibraries.verifiedModuleTokenOrNull();
            if(token==null)return new Discovery(null,"native-session-pending");
            String moduleId=CloudNativeLibraries.moduleIdOrNull(TouchNativeTransfer.LIBRARY);
            File archive=CloudNativeLibraries.moduleArchiveOrNull(TouchNativeTransfer.LIBRARY);
            if(token.length()>TouchNativeTransfer.MAX_TOKEN_CHARS||moduleId==null
                    ||archive==null||!archive.isFile()||archive.canWrite())
                return new Discovery(null,"native-unavailable");
            source=ParcelFileDescriptor.open(archive,ParcelFileDescriptor.MODE_READ_ONLY);
            // No transfer after the current cloud lease is withdrawn.
            if(!token.equals(CloudNativeLibraries.verifiedModuleTokenOrNull()))
                return new Discovery(null,"native-session-pending");
            data.writeInterfaceToken(ManualTouchUserService.DESCRIPTOR);data.writeInt(displayId);
            data.writeString(token);data.writeString(moduleId);source.writeToParcel(data,0);
            if(!remote.transact(ManualTouchUserService.DISCOVER,data,reply,0))return new Discovery(null,"discovery-unavailable");
            reply.readException();
            Discovery result=new Discovery(reply.readString(),reply.readString());
            if("native-load-failed".equals(result.reason))CloudNativeLibraries.reportLoadFailure(TouchNativeTransfer.LIBRARY);
            return result;
        }catch(IOException|RuntimeException|LinkageError unavailable){
            return new Discovery(null,"native-unavailable");
        }finally{ManualTouchUserService.close(source);data.recycle();reply.recycle();}
    }
    public static String discover(IBinder remote,int displayId) throws RemoteException {
        return discoverWithReason(remote,displayId).path;
    }
    private boolean start(String path,float x,float y,int rotation,int zone,float focusX,float focusY,float radiusX,float radiusY,boolean acceleration,ParcelFileDescriptor c,ParcelFileDescriptor s)
            throws RemoteException {
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        try {
            data.writeInterfaceToken(ManualTouchUserService.DESCRIPTOR); data.writeString(moduleToken); data.writeString(moduleId); data.writeStrongBinder(owner);
            data.writeString(path); data.writeFloat(x); data.writeFloat(y); data.writeInt(rotation);data.writeInt(zone);
            data.writeFloat(focusX);data.writeFloat(focusY);data.writeFloat(radiusX);data.writeFloat(radiusY);data.writeInt(acceleration?1:0);
            c.writeToParcel(data,0); s.writeToParcel(data,0);
            synchronized(stateLock) {
                if(closed.get())return false;
                // A lost START reply is not proof the dedicated native worker
                // never started. Cleanup must retire that service too.
                startAttempted=true;
            }
            if(!allowed()||!remote.transact(ManualTouchUserService.START,data,reply,0)) return false;
            reply.readException(); return reply.readInt()==1;
        } finally { data.recycle(); reply.recycle(); }
    }
    private boolean remoteDisplay(int id,String name,int display) throws RemoteException {
        Parcel data=Parcel.obtain(),reply=Parcel.obtain();
        try {
            data.writeInterfaceToken(ManualTouchUserService.DESCRIPTOR); data.writeInt(id);
            data.writeString(name); data.writeInt(display);
            if(!remote.transact(ManualTouchUserService.VERIFY_DISPLAY,data,reply,0)) {
                failureReason=ManualTouchUserService.VERIFY_UNAVAILABLE;return false;
            }
            reply.readException();
            boolean ok=reply.readInt()==1;
            failureReason=ok?null:verificationReason(reply.dataAvail()>0?reply.readString():null);
            return ok;
        } finally { data.recycle(); reply.recycle(); }
    }

    static String verificationReason(String reason) {
        if(ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED.equals(reason)
                ||ManualTouchUserService.VERIFY_SYNTHETIC_MISSING.equals(reason))return reason;
        return ManualTouchUserService.VERIFY_UNAVAILABLE;
    }
    static boolean transientVerificationFailure(String reason) {
        return ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED.equals(reason)
                ||ManualTouchUserService.VERIFY_SYNTHETIC_MISSING.equals(reason);
    }
    public String failureReason() { return failureReason; }

    private String statusLine(String line) {
        if(line!=null && line.matches("FAIL [a-z0-9-]{1,64}")) failureReason=line.substring(5);
        return line;
    }

    public boolean arm(int targetDisplay) {
        requireSessionWorker();
        if(closed.get()||active||name!=null||targetDisplay<0||!allowed()) { close(); return false; }
        boolean ok=false;
        try {
            long deadline=SystemClock.elapsedRealtime()+5000;
            String line=statusLine(readLine(deadline,true));
            if(line==null||!line.matches("READY GuarlyTouch-[0-9]{1,10}-[0-9]{1,19}")) return false;
            name=line.substring(6); display=targetDisplay;
            while(allowed()&&SystemClock.elapsedRealtime()<deadline) {
                int id=findNewUnique(name,false);
                boolean verified=id>=0&&remoteDisplay(id,name,targetDisplay);
                if(id>=0&&!verified&&transientVerificationFailure(failureReason))return false;
                if(verified && allowed()
                        && SystemClock.elapsedRealtime()<deadline) {
                    deviceId=id;
                    long sent=SystemClock.elapsedRealtime();
                    synchronized(stateLock){
                        if(closed.get())return false;
                        watchdogDeadline=sent+1500;
                    }
                    if(!write("ARM "+name)) return false;
                    String ack=statusLine(readLine(SystemClock.elapsedRealtime()+1200,true));
                    if(("ACTIVE "+name).equals(ack) && allowed() && currentDevice()
                            && remoteDisplay(deviceId,name,display) && allowed() && leaseFresh()) {
                        synchronized(stateLock){
                            if(!leaseFresh())return false;
                            active=true;
                        }
                        ok=isActive();
                        return ok;
                    }
                    return false;
                }
                SystemClock.sleep(40);
            }
            return false;
        } catch (IOException | RemoteException | RuntimeException | LinkageError e) { return false; }
        finally { if(!ok) close(); }
    }
    private int findNewUnique(String expected,boolean previouslyKnown) {
        int count=0,id=-1;
        boolean complete=true,expectedIdListed=false;
        for(int candidate:InputDevice.getDeviceIds()) {
            if(candidate==deviceId)expectedIdListed=true;
            InputDevice d=InputDevice.getDevice(candidate);
            if(d==null){complete=false;continue;}
            if(expected.equals(d.getName())) {
                count++; if(!before.contains(candidate)&&ManualTouchUserService.matches(d,expected)) id=candidate;
            }
        }
        if(previouslyKnown&&ManualTouchUserService.syntheticMissing(complete,expectedIdListed,count))
            failureReason=ManualTouchUserService.VERIFY_SYNTHETIC_MISSING;
        return ManualTouchUserService.uniqueSynthetic(complete,count)?id:-1;
    }
    private boolean currentDevice() {
        return deviceId>=0 && name!=null && findNewUnique(name,true)==deviceId;
    }
    private boolean leaseFresh(){return !closed.get()&&SystemClock.elapsedRealtime()<watchdogDeadline;}
    public boolean keep() {
        requireSessionWorker();
        failureReason=null;
        try {
            if(active&&leaseFresh()&&allowed()&&currentDevice()&&remoteDisplay(deviceId,name,display)
                    &&leaseFresh()&&allowed()) {
                long sent=SystemClock.elapsedRealtime();
                if(!write("KEEP")) {close();return false;}
                String ack=statusLine(readLine(Math.min(sent+400,watchdogDeadline),true));
                if(("ALIVE "+name).equals(ack)&&allowed()&&currentDevice()&&leaseFresh()){
                    synchronized(stateLock){
                        if(!leaseFresh())return false;
                        watchdogDeadline=sent+1500;
                    }
                    return isActive();
                }
            }
        }catch(IOException | RemoteException | RuntimeException | LinkageError ignored){}
        close(); return false;
    }
    private void startWatchdog(){
        Thread t=new Thread(() -> {
            while(!closed.get()){
                if(!nativeAuthorizationCurrent()){close();return;}
                if(expireIfDue())return;
                SystemClock.sleep(100);
            }
        },"guarly-touch-watchdog");
        t.setDaemon(true);t.start();
    }
    public boolean isActive() { return active&&leaseFresh()&&sameShizukuBinder(shizukuServer)&&nativeAuthorizationCurrent(); }
    public boolean stopAndConfirm() {
        requireSessionWorker();
        boolean ok=false;
        try {
            if(!closed.get()&&write("STOP")) {
                String ack=readLine(SystemClock.elapsedRealtime()+800,false);
                ok="STOPPED".equals(ack);
            }
        }catch(IOException | RuntimeException ignored){}
        finally { close(); }
        return ok;
    }
    private boolean expireIfDue(){
        synchronized(stateLock){
            if(closed.get())return true;
            if(SystemClock.elapsedRealtime()<watchdogDeadline)return false;
            if(!closed.compareAndSet(false,true))return true;
            active=false;
        }
        cleanup();
        return true;
    }
    @Override public void close() {
        synchronized(stateLock){
            if(!closed.compareAndSet(false,true)) return;
            active=false;
        }
        cleanup();
    }
    private void cleanup(){
        write("STOP"); ManualTouchUserService.close(control); ManualTouchUserService.close(status);
        try{remote.unlinkToDeath(death,0);}catch(RuntimeException ignored){}
        if(startAttempted)destroyDedicatedService(remote);
    }
    static void destroyDedicatedService(IBinder remote) {
        if(remote==null||!remote.isBinderAlive())return;
        // Dedicated user service: if the native loop is stalled, do not depend on its pipe.
        // Target the captured service binder, never the current Shizuku server.
        Thread terminate=new Thread(() -> {
            Parcel data=Parcel.obtain();
            try{remote.transact(ManualTouchUserService.SHIZUKU_DESTROY,data,null,IBinder.FLAG_ONEWAY);}
            catch(RemoteException|RuntimeException|LinkageError ignored){}
            finally{data.recycle();}
        },"guarly-touch-terminate");
        terminate.setDaemon(true);terminate.start();
    }
    private boolean nativeAuthorizationCurrent() {
        try {
            return moduleToken.equals(CloudNativeLibraries.verifiedModuleTokenOrNull())
                    &&moduleId.equals(CloudNativeLibraries.moduleIdOrNull(TouchNativeTransfer.LIBRARY));
        } catch(RuntimeException|LinkageError rejected) { return false; }
    }
    private boolean allowed() { return !closed.get()&&remote.isBinderAlive()
            &&nativeAuthorizationCurrent()&&shizukuAvailable(shizukuServer)&&safeGate(guard); }
    private static boolean safeGate(Guard g) { try{return g.allowedNow();}catch(RuntimeException|LinkageError e){return false;} }
    private void requireSessionWorker(){
        worker();
        if(Thread.currentThread()!=sessionWorker)throw new IllegalStateException("single session worker required");
    }
    private static void worker() {
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("touch worker required");
    }
    private static void setNonBlocking(ParcelFileDescriptor fd)throws ErrnoException {
        int old=Os.fcntlInt(fd.getFileDescriptor(),OsConstants.F_GETFL,0);
        Os.fcntlInt(fd.getFileDescriptor(),OsConstants.F_SETFL,old|OsConstants.O_NONBLOCK);
    }
    private boolean write(String text) {
        byte[] bytes=(text+"\n").getBytes(StandardCharsets.US_ASCII);
        try{return Os.write(control.getFileDescriptor(),bytes,0,bytes.length)==bytes.length;}
        catch(ErrnoException | java.io.IOException | RuntimeException e){return false;}
    }
    private String readLine(long deadline,boolean checkGuard)throws IOException {
        ByteArrayOutputStream line=new ByteArrayOutputStream(); byte[] b=new byte[1];
        StructPollfd p=new StructPollfd(); p.fd=status.getFileDescriptor();
        p.events=(short)(OsConstants.POLLIN|OsConstants.POLLHUP|OsConstants.POLLERR);
        // Verify live server grant at ARM/KEEP boundaries, not for every byte of a bounded ACK.
        // During polling, continue checking local state, owner service liveness and the watchdog.
        while(!closed.get()&&(!checkGuard||(remote.isBinderAlive()
                &&sameShizukuBinder(shizukuServer)&&safeGate(guard)))) {
            long left=deadline-SystemClock.elapsedRealtime(); if(left<=0)return null;
            try {
                if(Os.poll(new StructPollfd[]{p},(int)Math.min(100,left))==0)continue;
                if((p.revents&OsConstants.POLLIN)==0)return null;
                if(Os.read(p.fd,b,0,1)!=1)return null;
                if(b[0]=='\n')return new String(line.toByteArray(),StandardCharsets.US_ASCII);
                if(b[0]<32||b[0]>126||line.size()>=127)throw new IOException("bad status");
                line.write(b[0]);
            }catch(ErrnoException e){if(e.errno!=OsConstants.EINTR&&e.errno!=OsConstants.EAGAIN)throw new IOException(e);}
        }
        return null;
    }
}
