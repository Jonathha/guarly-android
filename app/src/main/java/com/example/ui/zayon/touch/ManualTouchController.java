package com.example.ui.zayon.touch;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.hardware.input.InputManager;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import com.example.data.logs.AppLogStore;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import rikka.shizuku.Shizuku;

/**
 * Owns exactly one dedicated Shizuku touch service and its worker. An enabled
 * preference alone is not permission to grab: the live gate is checked on
 * every protocol step and independently by ManualTouchSession.
 */
public final class ManualTouchController implements AutoCloseable {
    public interface Gate {
        boolean allowedNow(String packageName, int displayId, int rotation);
    }

    private static final long CONNECT_TIMEOUT_MS = 8000, START_TIMEOUT_MS=12000, KEEP_INTERVAL_MS = 200;
    static final String ACCESS_DENIED = "TOUCH_ACCESS_DENIED";
    static final String UNSUPPORTED_DEVICE = "UNSUPPORTED_DEVICE";
    private static final class TerminalEvidence {
        final long epoch; final IBinder authority; final String state;
        TerminalEvidence(long epoch,IBinder authority,String state) {
            this.epoch=epoch;this.authority=authority;this.state=state;
        }
    }

    // One denial blocks repeated probes within this controller. The shared
    // observer epoch invalidates stale evidence across topology/authority changes.
    private volatile TerminalEvidence terminalEvidence;
    private static final TouchTerminalFailureCache TERMINAL = new TouchTerminalFailureCache();
    private static boolean terminalObserversInstalled;
    private static final InputManager.InputDeviceListener terminalTopologyListener =
            new InputManager.InputDeviceListener() {
                @Override public void onInputDeviceAdded(int id) { TERMINAL.invalidate(); }
                @Override public void onInputDeviceRemoved(int id) { TERMINAL.invalidate(); }
                @Override public void onInputDeviceChanged(int id) { TERMINAL.invalidate(); }
            };
    private static final Shizuku.OnRequestPermissionResultListener terminalPermissionListener =
            (code,result) -> TERMINAL.invalidate();
    private static final Shizuku.OnBinderDeadListener terminalDeadListener = TERMINAL::invalidate;

    private static synchronized boolean observeTerminalInvalidation(Context app, Handler main) {
        if (terminalObserversInstalled) return true;
        InputManager input = app.getSystemService(InputManager.class);
        if (input == null) return false;
        try {
            // Framework metadata events only. No input capture or shell command.
            input.registerInputDeviceListener(terminalTopologyListener, main);
            Shizuku.addRequestPermissionResultListener(terminalPermissionListener);
            Shizuku.addBinderDeadListener(terminalDeadListener);
            terminalObserversInstalled = true;
        } catch (RuntimeException | LinkageError error) {
            try { input.unregisterInputDeviceListener(terminalTopologyListener); }
            catch (RuntimeException | LinkageError ignored) {}
            try { Shizuku.removeRequestPermissionResultListener(terminalPermissionListener); }
            catch (RuntimeException | LinkageError ignored) {}
            try { Shizuku.removeBinderDeadListener(terminalDeadListener); }
            catch (RuntimeException | LinkageError ignored) {}
        }
        return terminalObserversInstalled;
    }

    private volatile boolean cacheTerminalPermissionFailure;

    String terminalState() {
        TerminalEvidence evidence=terminalEvidence;
        return cacheTerminalPermissionFailure && evidence!=null &&
                evidence.authority==ManualTouchSession.currentShizukuBinder() &&
                TERMINAL.blockedAt(evidence.epoch,evidence.authority) ? evidence.state:null;
    }
    boolean unsupportedDevice() { return terminalState()!=null; }

    /** Explicit editor-open access query, only off the main thread. A
     * same-binder external revocation may occur without our request callback.
     * It must not be displayed as a valid unsupported-device proof forever. */
    void refreshTerminalAuthorization() {
        TerminalEvidence evidence=terminalEvidence;
        if (evidence==null || terminalState()==null) return;
        if (!ManualTouchSession.shizukuAvailable(evidence.authority))
            TERMINAL.invalidateIfCurrent(evidence.epoch,evidence.authority);
    }
    private static final class Request {
        final String pkg;
        final boolean enabled;
        final float x, y;
        final int display, rotation, zone;
        final float focusX,focusY,radiusX,radiusY;
        final boolean acceleration;
        Request(String pkg, boolean enabled, float x, float y, int display, int rotation, int zone,
                float focusX,float focusY,float radiusX,float radiusY,boolean acceleration) {
            this.pkg=pkg; this.enabled=enabled; this.x=x; this.y=y;
            this.display=display; this.rotation=rotation; this.zone=zone;
            this.focusX=focusX; this.focusY=focusY; this.radiusX=radiusX; this.radiusY=radiusY;
            this.acceleration=acceleration;
        }
        boolean same(Request other) {
            return other!=null&&Objects.equals(pkg,other.pkg)&&enabled==other.enabled
                    &&Float.compare(x,other.x)==0&&Float.compare(y,other.y)==0
                    &&display==other.display&&rotation==other.rotation&&zone==other.zone
                    &&Float.compare(focusX,other.focusX)==0&&Float.compare(focusY,other.focusY)==0
                    &&Float.compare(radiusX,other.radiusX)==0&&Float.compare(radiusY,other.radiusY)==0
                    &&acceleration==other.acceleration;
        }
        boolean eligible() {
            return enabled&&pkg!=null&&!pkg.isEmpty()&&display>=0&&rotation>=0&&rotation<=3
                    &&ManualTouchUserService.validGain(x)&&ManualTouchUserService.validGain(y)
                    &&zone>=0&&zone<=3
                    &&(zone!=3||(Float.isFinite(focusX)&&focusX>=0&&focusX<=1
                        &&Float.isFinite(focusY)&&focusY>=0&&focusY<=1
                        &&Float.isFinite(radiusX)&&radiusX>0&&radiusX<=1
                        &&Float.isFinite(radiusY)&&radiusY>0&&radiusY<=1))
                    &&(x!=1f||y!=1f);
        }
    }

    private final Gate gate;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t=new Thread(r,"guarly-touch-controller");
        t.setDaemon(true); return t;
    });
    // Binder management may block independently of discovery/native protocol.
    // The UI owner only posts state transitions, never performs these IPCs.
    private final ExecutorService binding=Executors.newSingleThreadExecutor(r -> {
        Thread t=new Thread(r,"guarly-touch-binding");t.setDaemon(true);return t;
    });
    private final Context app;
    private final int version;
    private volatile Request desired;
    private volatile Attempt current;
    private volatile boolean closed;
    private final Shizuku.OnBinderDeadListener shizukuDead = () -> {
        Attempt a=current;
        // Death notifications can be delivered after a newer server was
        // connected. Never let an old notification cancel that new attempt.
        if(a!=null) {
            IBinder server=a.serverBinder;
            if(server==null||ManualTouchSession.sameShizukuBinder(server))return;
            signalCancel(a);
        }
        main.post(()->binderDied(a));
    };
    private final Shizuku.OnBinderReceivedListener shizukuReceived = () -> main.post(this::binderReceived);
    private final Shizuku.OnRequestPermissionResultListener shizukuPermission=(code,result)-> {
        if(result==android.content.pm.PackageManager.PERMISSION_GRANTED) {
            IBinder server=ManualTouchSession.currentShizukuBinder();
            if(!closed)try {binding.execute(()-> {
                if(ManualTouchSession.shizukuAvailable(server))
                    main.post(()->{if(ManualTouchSession.sameShizukuBinder(server))binderReceived();});
            });}catch(java.util.concurrent.RejectedExecutionException ignored){}
        } else {
            Attempt a=current;
            IBinder server=a==null?ManualTouchSession.currentShizukuBinder():a.serverBinder;
            // A result callback has no server identity and can be delayed.
            // Confirm denial off the UI thread, against this attempt's server.
            if(!closed)try {binding.execute(()-> {
                if(ManualTouchSession.shizukuAvailable(server))return;
                if(a!=null&&current==a)signalCancel(a);
                main.post(()->permissionDenied(a,server));
            });}catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
    };
    private volatile String resting="IDLE";
    // Main-thread only. A rejected request is not retried in a tight bind/START loop.
    private Request failedRequest;
    private long authorizationEpoch;
    private Request retryRequest;
    private int transientRetries;
    private long retryAfter;
    private boolean retryScheduled;

    static boolean transientFailure(String reason) {
        return "native-session-pending".equals(reason) || "evdev-capability-unavailable".equals(reason)
                || "input-topology-changed".equals(reason) || "source-not-neutral".equals(reason)
                || "source-changed-during-arm".equals(reason)
                || ManualTouchUserService.VERIFY_SYNTHETIC_MISSING.equals(reason);
    }
    static boolean canRetryTransient(boolean transientFailure,int retries) {
        return transientFailure && retries<3;
    }
    static boolean stableActive(long since,long now) {
        return now>=since&&now-since>=START_TIMEOUT_MS;
    }
    static boolean canRecordFailure(long attemptEpoch,long currentEpoch,IBinder attemptServer,IBinder currentServer) {
        return attemptEpoch==currentEpoch&&(currentServer==null||currentServer==attemptServer);
    }
    static boolean deferDisconnectForFailure(String phase,String reason) {
        return ("STARTING".equals(phase)&&transientFailure(reason))
                ||("ACTIVE".equals(phase)&&ManualTouchSession.transientVerificationFailure(reason));
    }
    private boolean listenersRegistered;
    private volatile boolean unbindFailed;
    private volatile IBinder retiredRemote;
    private long retiredDeadline;
    private boolean retirementCheckScheduled;

    public ManualTouchController(Context context, Gate guard) {
        gate=Objects.requireNonNull(guard);
        app=Objects.requireNonNull(context).getApplicationContext();
        try { version=app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionCode; }
        catch (android.content.pm.PackageManager.NameNotFoundException e) {
            throw new IllegalStateException("app version unavailable",e);
        }
        main.post(this::registerListeners);
        // Registration may call system services; run it before bind on the
        // existing binding worker, not on the overlay UI.
        binding.execute(() -> cacheTerminalPermissionFailure=observeTerminalInvalidation(app,main));
    }

    public void update(String pkg,boolean enabled,float x,float y,int displayId,int rotation) {
        update(pkg,enabled,x,y,displayId,rotation,1);
    }
    public void update(String pkg,boolean enabled,float x,float y,int displayId,int rotation,int zone) {
        update(pkg,enabled,x,y,displayId,rotation,zone,.5f,.5f,.25f,.25f,false);
    }
    public void update(String pkg,boolean enabled,float x,float y,int displayId,int rotation,int zone,
                       float focusX,float focusY,float radiusX,float radiusY,boolean acceleration) {
        Request next=new Request(pkg,enabled,x,y,displayId,rotation,zone,focusX,focusY,radiusX,radiusY,acceleration);
        synchronized(this) {
            if(closed)return;
            if(!next.same(desired)) desired=next;
        }
        refresh();
    }

    /** Gate/evidence changed without changing the user's preference. Retains
     * a native failure for an otherwise identical request. */
    public void refresh() {
        Attempt a=current;
        if(a!=null&&(closed||a.request!=desired||!snapshotGate(a.request)))signalCancel(a);
        main.post(this::reconcile);
    }

    /** True only for a current, acknowledged native session with a live guard. */
    public boolean isActive() {
        Attempt a=current;
        ManualTouchSession s=a==null?null:a.session;
        return a!=null&&s!=null&&"ACTIVE".equals(a.phase)&&locallyAllowed(a)&&s.isActive();
    }

    /**
     * Presentation only: a native-acknowledged current lease, without asking
     * Power/Keyguard/Display services from the overlay draw path. Execution
     * still uses allowed(), locallyAllowed(), watchActive() and heartbeat().
     */
    boolean presentationActive() {
        Attempt a=current;
        ManualTouchSession s=a==null?null:a.session;
        if(a==null||s==null||!presentationOwnership(closed,unsupportedDevice(),
                a.request==desired,a.cancelled.get(),a.phase))return false;
        return a.remote!=null&&a.remote.isBinderAlive()
                &&ManualTouchSession.sameShizukuBinder(a.serverBinder)&&s.isActive()
                &&current==a&&presentationOwnership(closed,unsupportedDevice(),
                        a.request==desired,a.cancelled.get(),a.phase);
    }

    static boolean presentationOwnership(boolean closed,boolean unsupported,
                                         boolean sameRequest,boolean cancelled,String phase) {
        return !closed&&!unsupported&&sameRequest&&!cancelled&&"ACTIVE".equals(phase);
    }

    public String state() {
        if(closed)return "CLOSED";
        String terminal=terminalState();
        if(terminal!=null)return terminal;
        Attempt a=current;
        if(a==null)return ACCESS_DENIED.equals(resting)||UNSUPPORTED_DEVICE.equals(resting)?"IDLE":resting;
        if(a.cancelled.get()||a.request!=desired||"STOPPING".equals(a.phase))
            return a.stopStarted>0&&SystemClock.elapsedRealtime()-a.stopStarted>1800?"UNAVAILABLE":"STOPPING";
        if("ACTIVE".equals(a.phase)&&!isActive())return "STOPPING";
        return a.phase;
    }

    /** Old service/worker no longer owns the touch path. */
    public boolean isQuiescent() {
        Request r=desired;
        if(current!=null||(!closed&&r!=null&&r.eligible()))return false;
        IBinder old=retiredRemote;
        return current==null&&(old==null||!old.isBinderAlive());
    }

    @Override public void close() {
        synchronized(this) {
            if(closed)return;
            closed=true; desired=null;
        }
        Attempt previous=current;
        if(previous!=null)signalCancel(previous);
        main.post(() -> {
            unregisterListeners();
            Attempt a=current;
            if(a!=null) cancel(a);
            else shutdownExecutors();
        });
    }

    private void registerListeners() {
        if(closed||listenersRegistered)return;
        try {
            Shizuku.addBinderDeadListener(shizukuDead);
            Shizuku.addBinderReceivedListener(shizukuReceived);
            Shizuku.addRequestPermissionResultListener(shizukuPermission);
            listenersRegistered=true;
        } catch(RuntimeException|LinkageError ignored) {
            unregisterListeners();
        }
    }
    private void unregisterListeners() {
        try {Shizuku.removeBinderDeadListener(shizukuDead);}catch(RuntimeException|LinkageError ignored){}
        try {Shizuku.removeBinderReceivedListener(shizukuReceived);}catch(RuntimeException|LinkageError ignored){}
        try {Shizuku.removeRequestPermissionResultListener(shizukuPermission);}catch(RuntimeException|LinkageError ignored){}
        listenersRegistered=false;
    }
    private void binderDied(Attempt a) {
        if(a!=null&&current==a) {
            // If a different server is already live, do not re-latch the
            // failed request after a newer binderReceived cleared it.
            if(ManualTouchSession.currentShizukuBinder()==null)latchFailure(a);
            cancel(a);
        } else if(current==null&&ManualTouchSession.currentShizukuBinder()==null) resting="UNAVAILABLE";
    }
    private void permissionDenied(Attempt a,IBinder server) {
        if(closed)return;
        if(a!=null&&current==a) {
            if(ManualTouchSession.sameShizukuBinder(server)||ManualTouchSession.currentShizukuBinder()==null)
                latchFailure(a);
            cancel(a);
        } else if(a==null&&current==null
                &&(ManualTouchSession.sameShizukuBinder(server)||ManualTouchSession.currentShizukuBinder()==null)) {
            failedRequest=desired;resting="UNAVAILABLE";
        }
    }
    private void binderReceived() {
        if(closed)return;
        authorizationEpoch++;
        failedRequest=null;
        retryRequest=null;transientRetries=0;retryAfter=0;
        unbindFailed=false;
        Attempt a=current;
        if(a!=null&&a.serverBinder!=null&&!ManualTouchSession.sameShizukuBinder(a.serverBinder)) {
            cancel(a);
            return;
        }
        reconcile();
    }

    private boolean snapshotGate(Request request) {
        try {return !unsupportedDevice()&&request!=null&&request.eligible()
                &&gate.allowedNow(request.pkg,request.display,request.rotation);}
        catch(RuntimeException|LinkageError e){return false;}
    }
    private boolean currentIntent(Attempt a) {
        return !closed&&current==a&&desired==a.request&&!a.cancelled.get()&&snapshotGate(a.request);
    }
    private boolean sameAuthorityIntent(Attempt a) {
        return currentIntent(a)&&ManualTouchSession.sameShizukuBinder(a.serverBinder);
    }
    private boolean locallyAllowed(Attempt a) {
        return sameAuthorityIntent(a)&&a.remote!=null&&a.remote.isBinderAlive();
    }
    private void latchFailure(Attempt a) {
        IBinder serverNow=ManualTouchSession.currentShizukuBinder();
        if(current==a&&canRecordFailure(a.authorizationEpoch,authorizationEpoch,a.serverBinder,serverNow))
            failedRequest=a.request;
    }
    private boolean allowed(Attempt a) {
        return locallyAllowed(a)&&ManualTouchSession.shizukuAvailable(a.serverBinder);
    }

    private void reconcile() {
        Request r=desired;
        Attempt a=current;
        if(a!=null) {
            if(closed||a.request!=r||a.cancelled.get()||!snapshotGate(r)
                    ||unsupportedDevice()
                    ||(a.serverBinder!=null&&!ManualTouchSession.sameShizukuBinder(a.serverBinder)))cancel(a);
            return;
        }
        if(closed) {shutdownExecutors(); return;}
        if(retryRequest!=r){retryRequest=r;transientRetries=0;retryAfter=0;}
        if(r==null||!r.eligible()) {
            failedRequest=null; resting=r!=null&&r.enabled&&(r.x!=1f||r.y!=1f)?"UNAVAILABLE":"IDLE";
            return;
        }
        String terminal=terminalState();
        if(terminal!=null) {resting=terminal;return;}
        if(!snapshotGate(r)) {resting=failedRequest==r?"UNAVAILABLE":"IDLE";return;}
        if(unbindFailed&&(retiredRemote==null||!retiredRemote.isBinderAlive()))unbindFailed=false;
        if(failedRequest==r||unbindFailed) {resting="UNAVAILABLE";return;}
        long wait=retryAfter-SystemClock.elapsedRealtime();
        if(wait>0){
            resting="IDLE";
            if(!retryScheduled){retryScheduled=true;main.postDelayed(()->{retryScheduled=false;reconcile();},wait);}
            return;
        }
        // Never send START to a remnant of the previous bound service.
        if(retiredRemote!=null&&retiredRemote.isBinderAlive()) {
            resting="STOPPING";
            if(SystemClock.elapsedRealtime()>=retiredDeadline) {resting="UNAVAILABLE";return;}
            if(!retirementCheckScheduled) {
                retirementCheckScheduled=true;
                main.postDelayed(() -> {retirementCheckScheduled=false;reconcile();},100);
            }
            return;
        }
        retiredRemote=null;
        a=new Attempt(r);
        current=a;
        final Attempt attempt=a;
        main.postDelayed(a.timeout,CONNECT_TIMEOUT_MS);
        binding.execute(()->bind(attempt));
    }

    private void bind(Attempt a) {
        if(a.cancelled.get()||closed||desired!=a.request)return;
        try {
            a.serverBinder=ManualTouchSession.currentShizukuBinder();
            if(!ManualTouchSession.shizukuAvailable(a.serverBinder))throw new IllegalStateException("Shizuku indisponível");
            if(a.cancelled.get()||closed||desired!=a.request)return;
            if(!ManualTouchSession.sameShizukuBinder(a.serverBinder))throw new IllegalStateException("Shizuku alterado");
            a.bindCalled=true;
            Shizuku.bindUserService(a.args,a);
            if(!ManualTouchSession.sameShizukuBinder(a.serverBinder))main.post(()->reconcile());
        } catch(RuntimeException|LinkageError e) {
            main.post(()-> {
                if(current!=a)return;
                if(!a.cancelled.get()) {
                    AppLogStore.warn("touch","Shizuku: falha ao conectar serviço");
                    latchFailure(a);
                }
                cancel(a);
            });
        }
    }

    private final class Attempt implements ServiceConnection {
        final Request request;
        final long authorizationEpoch;
        final AtomicBoolean cancelled = new AtomicBoolean();
        final AtomicBoolean cancelDispatched = new AtomicBoolean();
        final AtomicBoolean workerFinished = new AtomicBoolean();
        volatile IBinder remote;
        volatile IBinder serverBinder;
        volatile ManualTouchSession session;
        volatile String phase="BINDING";
        volatile long stopStarted;
        volatile long activeSince;
        volatile boolean transientFailure;
        final Shizuku.UserServiceArgs args;
        // Binding executor owns bindCalled; main thread owns remaining flags.
        boolean bindCalled,unbindDispatched,unbindDone,workerStarted,completionRequested,completionFailed;
        boolean stabilized,deferredActiveFailure;
        final Runnable timeout,startTimeout,activeWatch;
        Attempt(Request request){
            this.request=request;
            this.authorizationEpoch=ManualTouchController.this.authorizationEpoch;
            // Distinct registrations avoid delayed Shizuku service callbacks
            // or an old remove call ever attaching to a new attempt.
            args=ManualTouchSession.serviceArgs(app,version).tag("guarly_manual_touch_"+UUID.randomUUID());
            timeout=() -> {
                if(current==this&&!workerStarted&&!cancelled.get()) {
                    AppLogStore.warn("touch","Shizuku: tempo de conexão expirado");
                    latchFailure(this); cancel(this);
                }
            };
            startTimeout=() -> {
                if(current==this&&!cancelled.get()&&!workerFinished.get()&&!"ACTIVE".equals(phase)) {
                    AppLogStore.warn("touch","Tempo de ativação expirado");
                    latchFailure(this); cancel(this);
                }
            };
            activeWatch=() -> watchActive(this);
        }
        @Override public void onServiceConnected(ComponentName name,IBinder binder) {
            main.post(() -> connected(this,binder));
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            main.post(() -> disconnected(this));
        }
        @Override public void onBindingDied(ComponentName name) {
            main.post(() -> disconnected(this));
        }
        @Override public void onNullBinding(ComponentName name) {
            main.post(() -> disconnected(this));
        }
    }

    private void connected(Attempt a,IBinder binder) {
        if(current!=a||a.cancelled.get()) {
            // A timed-out or replaced registration can deliver a late service
            // callback even after unbind failed. Its unique tag is retired;
            // destroy only that binder, never one belonging to a live attempt.
            Attempt now=current;
            if(binder!=null&&(now==null||now==a||binder!=now.remote))
                ManualTouchSession.destroyDedicatedService(binder);
            return;
        }
        if(a.workerStarted)return;
        if(binder==null||!binder.isBinderAlive()) {
            AppLogStore.warn("touch","Shizuku: serviço indisponível");
            latchFailure(a); cancel(a); return;
        }
        main.removeCallbacks(a.timeout);
        a.remote=binder;
        if(!locallyAllowed(a)){cancel(a);return;}
        a.workerStarted=true;
        main.postDelayed(a.startTimeout,START_TIMEOUT_MS);
        worker.execute(() -> start(a));
    }
    private void disconnected(Attempt a) {
        if(current!=a||a.cancelled.get()||a.workerFinished.get()||a.completionRequested)return;
        // ARM may have already received a transient native FAIL and closed its
        // dedicated service. Let the worker publish that result rather than
        // converting its own cleanup callback into an external cancellation.
        if(sameAuthorityIntent(a)&&a.session!=null&&deferDisconnectForFailure(a.phase,a.session.failureReason()))return;
        latchFailure(a);
        cancel(a);
    }

    private void watchActive(Attempt a) {
        if(current!=a||a.cancelled.get()||a.workerFinished.get()||!"ACTIVE".equals(a.phase))return;
        boolean gateNow=locallyAllowed(a);
        if(!gateNow||a.session==null||!a.session.isActive()) {
            // The worker owns a proved transient failure; its own cleanup can
            // make the lease inactive before the result reaches the main thread.
            if(!a.deferredActiveFailure&&sameAuthorityIntent(a)&&a.session!=null
                    &&deferDisconnectForFailure(a.phase,a.session.failureReason())){
                a.deferredActiveFailure=true;
                main.postDelayed(a.activeWatch,250);return;
            }
            if(sameAuthorityIntent(a))latchFailure(a);
            cancel(a);
            return;
        }
        // Do not reset the retry budget on every short-lived ARM ACK.
        // A stable active interval (the existing startup budget) permits
        // recovery from a later, independent topology change.
        if(!a.stabilized&&stableActive(a.activeSince,SystemClock.elapsedRealtime())){
            a.stabilized=true;transientRetries=0;retryAfter=0;
        }
        main.postDelayed(a.activeWatch,250);
    }

    private void start(Attempt a) {
        try {
            if(!allowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            if(unsupportedDevice()){finishWorker(a,false);return;}
            a.phase="DISCOVERING";
            long epoch=TERMINAL.epoch();
            ManualTouchSession.Discovery discovered=ManualTouchSession.discoverWithReason(a.remote,a.request.display);
            String path=discovered.path;
            if(!allowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            TouchTerminalFailureCache.Verdict verdict=TouchTerminalFailureCache.classify(discovered.reason);
            if(path==null && verdict!=null && cacheTerminalPermissionFailure && TERMINAL.remember(epoch,a.serverBinder,
                    ManualTouchSession.currentShizukuBinder(),discovered.reason)){
                terminalEvidence=new TerminalEvidence(epoch,a.serverBinder,
                        verdict==TouchTerminalFailureCache.Verdict.INCOMPATIBLE?UNSUPPORTED_DEVICE:ACCESS_DENIED);
                // This is independent of the slider or foreground proof. No
                // native touch session was created; a later request can avoid
                // repeating the same denied discovery.
                AppLogStore.warn("touch","Dispositivo físico de toque não identificado: "+discovered.reason);
                finishWorker(a,false);
                return;
            }
            if(path==null){
                AppLogStore.warn("touch","Dispositivo físico de toque não identificado: "+discovered.reason);
                a.transientFailure=transientFailure(discovered.reason);finishWorker(a,true);return;
            }
            a.phase="STARTING";
            Request r=a.request;
            a.session=ManualTouchSession.probe(a.remote,()->locallyAllowed(a),path,r.x,r.y,r.rotation,r.zone,r.focusX,r.focusY,r.radiusX,r.radiusY,r.acceleration);
            if(!allowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            if(!a.session.arm(r.display)) {
                String reason=a.session.failureReason();
                a.transientFailure=transientFailure(reason);
                AppLogStore.warn("touch","Motor de toque não confirmou a ativação"+(reason==null?"":": "+reason));
                finishWorker(a,sameAuthorityIntent(a));return;
            }
            if(!allowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            a.activeSince=SystemClock.elapsedRealtime();
            a.phase="ACTIVE";
            main.post(()-> {
                main.removeCallbacks(a.startTimeout);
                watchActive(a);
            });
            AppLogStore.milestone("touch","Motor de toque confirmou ativação");
            worker.schedule(()->heartbeat(a),KEEP_INTERVAL_MS,TimeUnit.MILLISECONDS);
        } catch(Exception | LinkageError e) {
            AppLogStore.warn("touch","Falha na inicialização: "+e.getClass().getSimpleName());
            finishWorker(a,sameAuthorityIntent(a));
        }
    }
    private void heartbeat(Attempt a) {
        if(a.workerFinished.get())return;
        try {
            if(!locallyAllowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            if(a.session==null||!a.session.keep()) {
                String reason=a.session==null?null:a.session.failureReason();
                a.transientFailure=ManualTouchSession.transientVerificationFailure(reason);
                AppLogStore.warn("touch","Motor de toque perdeu confirmação de atividade"+(reason==null?"":": "+reason));
                finishWorker(a,sameAuthorityIntent(a));return;
            }
            if(!locallyAllowed(a)){finishWorker(a,sameAuthorityIntent(a));return;}
            worker.schedule(()->heartbeat(a),KEEP_INTERVAL_MS,TimeUnit.MILLISECONDS);
        } catch(RuntimeException|LinkageError e){finishWorker(a,sameAuthorityIntent(a));}
    }
    private void finishWorker(Attempt a,boolean failed) {
        if(!a.workerFinished.compareAndSet(false,true)) return;
        if(a.stopStarted==0)a.stopStarted=SystemClock.elapsedRealtime();
        a.phase="STOPPING";
        ManualTouchSession session=a.session;
        if(session!=null) {
            try {session.stopAndConfirm();}
            catch(RuntimeException|LinkageError ignored) {}
            finally {session.close();}
        }
        main.post(()->complete(a,failed));
    }
    private void signalCancel(Attempt a) {
        if(a.cancelled.compareAndSet(false,true))a.stopStarted=SystemClock.elapsedRealtime();
        a.phase="STOPPING";
        ManualTouchSession session=a.session;
        if(session!=null)session.close();
    }
    private void cancel(Attempt a) {
        if(!a.cancelDispatched.compareAndSet(false,true))return;
        signalCancel(a);
        main.removeCallbacks(a.timeout);
        main.removeCallbacks(a.startTimeout);
        main.removeCallbacks(a.activeWatch);
        // A blocked binder transaction cannot prevent cancellation of an accepted
        // native session. close writes STOP, closes the lease pipes and destroys
        // its isolated service; the native lease also has a bounded watchdog.
        unbind(a);
        if(!a.workerStarted) complete(a,false);
        else worker.execute(()->finishWorker(a,false));
    }
    private void unbind(Attempt a) {
        if(a.unbindDispatched)return;
        a.unbindDispatched=true;
        binding.execute(()-> {
            boolean error=false;
            try {if(a.bindCalled)Shizuku.unbindUserService(a.args,a,true);}
            catch(RuntimeException|LinkageError e){error=true;}
            final boolean failed=error;
            main.post(()-> {
                a.unbindDone=true;
                if(failed)unbindFailed=true;
                finishIfReady(a);
            });
        });
    }
    private void complete(Attempt a,boolean failed) {
        if(current!=a)return;
        main.removeCallbacks(a.timeout);
        main.removeCallbacks(a.startTimeout);
        main.removeCallbacks(a.activeWatch);
        a.completionRequested=true;
        a.completionFailed|=failed;
        unbind(a);
        finishIfReady(a);
    }
    private void finishIfReady(Attempt a) {
        if(current!=a||!a.completionRequested||!a.unbindDone)return;
        if(a.remote!=null) {
            retiredRemote=a.remote;
            retiredDeadline=SystemClock.elapsedRealtime()+1800;
        }
        current=null;
        IBinder serverNow=ManualTouchSession.currentShizukuBinder();
        if(a.completionFailed&&desired==a.request&&!a.cancelled.get()
                &&canRecordFailure(a.authorizationEpoch,authorizationEpoch,a.serverBinder,serverNow)){
            // A cancelled/replaced attempt cannot re-latch its old failure
            // after binderReceived cleared it for a new authorization.
            // The finger used to close the panel or rediscovery may briefly prevent ARM.
            // Retry only a missing lease snapshot or a proved transient failure, never a denied grab/device.
            if(!closed&&serverNow!=null&&canRetryTransient(a.transientFailure,transientRetries)){
                transientRetries++;retryAfter=SystemClock.elapsedRealtime()+600;failedRequest=null;
            }else failedRequest=a.request;
        }
        resting=failedRequest==desired?"UNAVAILABLE":"IDLE";
        if(closed)shutdownExecutors();
        else reconcile();
    }
    private void shutdownExecutors(){worker.shutdown();binding.shutdown();}
}
