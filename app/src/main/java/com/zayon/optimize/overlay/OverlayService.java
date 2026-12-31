package com.zayon.optimize.overlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;
import android.view.WindowManager;
import com.example.cloud.ui.CloudOverlayEntry;
import com.example.R;
import com.example.license.GameSpaceSession;
import com.example.ui.zayon.ShowTouchesHelper;
import com.example.cloud.ui.CloudOverlaySession;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.ui.zayon.e4;
import com.example.ui.zayon.ee2;
import com.example.ui.zayon.g7;
import com.example.ui.zayon.NotificationBlocker;
import com.example.ui.zayon.OverlayServiceRunnable;
import com.example.ui.zayon.BatterySaver;
import com.example.ui.zayon.SimpleNotificationBuilder;
import com.example.ui.zayon.PrivilegeStateListener;
import com.example.ui.zayon.u40;
import com.example.ui.zayon.NetworkOptimizer;
import com.example.ui.zayon.PrivilegeManager;
import com.example.ui.zayon.GfxProfileApplier;
import com.example.ui.zayon.DisplayResolutionApplier;
import com.example.ui.zayon.OverlayStopLog;
import java.util.Locale;

public class OverlayService extends Service {
    public static volatile boolean p;
    public static volatile boolean q;
    private static volatile boolean recoveryPanelLive;
    public static final Object r = new Object();
    public static PrivilegeStateListener s;
    private PanelAttempt attempt;
    private CloudOverlaySession h;
    private OverlayWindowTracker windows;
    private boolean cleanupFailed;
    private kotlinx.coroutines.Job visualJob;
    private java.util.function.BooleanSupplier visualAccess;
    private boolean dismissed;
    private String lastVisibleTarget;
    private boolean lastVisibleExpanded;
    private long lastVisibleRevision = -1L;
    private boolean postGameReopened;
    private final TerminalExitHandoff terminalExit = new TerminalExitHandoff();

    public String n;
    public final Handler i = new Handler(Looper.getMainLooper());
    private final OverlayServiceRunnable sessionCheck = new OverlayServiceRunnable(this);
    public final g7 o = new g7(6, this);

    public void panelState(CloudOverlaySession owner, String target, long since, boolean visible, boolean expanded) {
        if (owner != h || dismissed || visualJob != null || n != null || terminalExit.heldFor(owner)) return;
        if (visible) {
            lastVisibleTarget = target;
            lastVisibleExpanded = expanded;
            lastVisibleRevision = GameSpaceSession.activityRevision();
            VisualRecovery.remember(this, target, expanded, since);
        }
        else VisualRecovery.forget(this);
    }

    public void dismissPanel(CloudOverlaySession owner) {
        if (owner != h) return;
        dismissed = true;
        lastVisibleTarget = null;
        terminalExit.clear();
        VisualRecovery.forget(this);
    }

    /** Record the existing watcher's proven terminal decision before its
     * optional diagnostic/cleanup. Neither this method nor the recorder
     * queries a game or starts a controller. Only the current owner may note it. */
    public void noteTerminalExitEvidence(CloudOverlaySession owner) {
        if (owner != h || !PostGameVisualRecoveryPolicy.eligible("game_closed",lastVisibleTarget != null,dismissed,postGameReopened) ||
                lastVisibleRevision != GameSpaceSession.activityRevision() || !GameSpaceSession.activityAccess(lastVisibleRevision) ||
                !Settings.canDrawOverlays(this) || visualJob != null) return;
        terminalExit.note(owner, () -> VisualRecovery.rememberConfirmedExit(this,lastVisibleTarget,lastVisibleExpanded));
    }

    /** A resumed target or invalidated watcher disproves its pending handoff. */
    public boolean retractTerminalExitEvidence(CloudOverlaySession owner) {
        if (owner != h || !terminalExit.retract(owner)) return false;
        VisualRecovery.forget(this);
        return true;
    }

    private void cancelRecovery() {
        terminalExit.clear();
        VisualRecovery.forget(this);
        lastVisibleTarget = null;
        if (visualJob != null) visualJob.cancel(null);
        visualJob = null;
        visualAccess = null;
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (h != null && level >= TRIM_MEMORY_RUNNING_LOW && level != TRIM_MEMORY_UI_HIDDEN) {
            h.trimVisualCache();
        }
    }

    // The original controller already supplies a terminal, verified reason.
    // No new privileged process query or launch is made by the visual handoff.
    private boolean reopenVisualAfterExit(String reason) {
        if (!PostGameVisualRecoveryPolicy.eligible(reason,lastVisibleTarget != null,dismissed,postGameReopened) ||
                lastVisibleRevision != GameSpaceSession.activityRevision() || !GameSpaceSession.activityAccess(lastVisibleRevision) ||
                !Settings.canDrawOverlays(this) || visualJob != null) return false;
        final boolean expanded = lastVisibleExpanded;
        final long revision = lastVisibleRevision;
        // Old modules may not have recorded the STOP decision before calling us.
        // Still record it before cleanup; a crash between cleanup and storage
        // must not lose already-established evidence.
        noteTerminalExitEvidence(h);
        postGameReopened = true;
        dismissed = true;
        lastVisibleTarget = null;
        if (!terminalExit.heldFor(h)) VisualRecovery.forget(this);
        terminalExit.clear(); // The durable marker now owns the one-shot handoff.
        sessionCheck.cancel();
        try { closeCurrent(false); }
        catch (RuntimeException | LinkageError failure) {
            cleanupFailed = true;
            VisualRecovery.forget(this);
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao encerrar painel anterior",failure);
            return false;
        }
        if(cleanupFailed || h != null || windows != null) {
            VisualRecovery.forget(this);
            return false;
        }
        if(attempt != null) attempt.stopped(this,reason);
        attempt = null;
        p = q = false;
        n = reason;
        visualJob = VisualRecovery.beginAfterGameExit(this,expanded,revision);
        return true;
    }

    boolean visualAllowed() {
        return visualAccess != null && visualAccess.getAsBoolean();
    }

    void attachVisual(boolean expanded, java.util.function.BooleanSupplier access) {
        if (visualJob == null || !visualJob.isActive() || h != null || windows != null || !access.getAsBoolean())
            throw new IllegalStateException("Recuperação visual inativa");
        visualAccess = access;
        OverlayWindowTracker current = new OverlayWindowTracker((WindowManager) getSystemService(WINDOW_SERVICE));
        windows = current;
        h = createOverlayEntry().visual(this, current, expanded, () -> {
            if (windows == current) {
                cancelRecovery();
                n = "user_off";
                stopSelf();
            }
        });
        h.start(view -> { if (windows == current) p = true; });
    }

    void finishVisual() {
        visualAccess = null;
        n = "visual_recovery_end";
        stopSelf();
    }

    // A verified panel admission supplies an opaque host-owned scope for
    // background resolution operations. Old/replaced controllers cannot reuse it.
    private static final java.util.concurrent.atomic.AtomicReference<GameResolutionAccess> CURRENT_RESOLUTION_ACCESS =
            new java.util.concurrent.atomic.AtomicReference<>();
    private GameResolutionAccess gameResolutionAccess;
    private static final class GameResolutionAccess {
        final String target;
        final long revision;
        GameResolutionAccess(String target, long revision) { this.target = target; this.revision = revision; }
    }

    public static Object captureGameResolutionAccess(String target) {
        GameResolutionAccess access = CURRENT_RESOLUTION_ACCESS.get();
        return gameResolutionAccessAllowed(target, access) ? access : null;
    }

    public static boolean gameResolutionAccessAllowed(String target, Object token) {
        GameResolutionAccess access = CURRENT_RESOLUTION_ACCESS.get();
        return access != null && access == token && access.target.equals(target)
                && GameSpaceSession.activityAccess(access.revision)
                && CURRENT_RESOLUTION_ACCESS.get() == access;
    }

    private void clearGameResolutionAccess() {
        GameResolutionAccess access = gameResolutionAccess;
        gameResolutionAccess = null;
        if (access != null) {
            CURRENT_RESOLUTION_ACCESS.compareAndSet(access, null);
            DisplayResolutionApplier.endHostGameSession(this, access);
        }
    }

    public static boolean b(Context context) {
        return context.getSharedPreferences("zayon_notif_block", 0).contains("restore_to") || context.getSharedPreferences("zayon_hemat_baterai", 0).getBoolean("applied", false) || context.getSharedPreferences("zayon_network", 0).getBoolean("dns_applied", false) || context.getApplicationContext().getSharedPreferences("zayon_scan_guard", 0).getBoolean("saved", false) || context.getSharedPreferences("zayon_show_touches", 0).getBoolean("applied", false);
    }

    public static boolean c() {
        return p || q;
    }

    /** Recovery-only; this does not change admission or request privileges. */
    public static boolean recoveryBusy() {
        return c() || recoveryPanelLive || com.example.ui.zayon.gamespace.GameSpaceActivity.launchingOverlay;
    }

    public static boolean hasPendingRecovery(Context context) {
        return b(context) || GfxProfileApplier.b(context)
                || context.getSharedPreferences("zayon_show_touches", 0).contains("orig");
    }

    /** Cold-start/reconnect recovery never waits for access or starts a protected motor. */
    public static void recoverPending(Context context) {
        Context app = context.getApplicationContext();
        if (!recoveryBusy() && hasPendingRecovery(app)) e(app);
    }

    public static void d(Context context) {
        Context applicationContext = context.getApplicationContext();
        synchronized (r) {
            try {
                if (recoveryBusy()) {
                    return;
                }
                new NotificationBlocker(applicationContext).restoreNotifications();
                PrivilegeManager v1VarE = PrivilegeManager.e(applicationContext);
                for (int i = 0; i < 20 && v1VarE.n() == null && !recoveryBusy(); i++) {
                    SystemClock.sleep(500L);
                }
                if (v1VarE.n() == null) {
                    if (recoveryBusy() || !hasPendingRecovery(applicationContext)) return;
                    f(applicationContext);
                    return;
                }
                synchronized (r) {
                    try {
                        if (recoveryBusy()) {
                            return;
                        }
                        new BatterySaver(applicationContext).disableBatterySaver();
                        if (recoveryBusy()) {
                            return;
                        }
                        new ShowTouchesHelper(applicationContext).restoreShowTouches();
                        if (recoveryBusy()) {
                            return;
                        }
                        NetworkOptimizer networkOptimizer = new NetworkOptimizer(applicationContext, new u40(16));
                        networkOptimizer.destroyed = true;
                        networkOptimizer.active = false;
                        networkOptimizer.sync();
                        networkOptimizer.workerExecutor.shutdown();
                        if (recoveryBusy()) {
                            return;
                        }
                        if (GfxProfileApplier.b(applicationContext)) {
                            GfxProfileApplier.s(applicationContext, OverlayService::recoveryBusy);
                        }
                    } catch (Throwable th) {
                        throw th;
                    }
                }
            } catch (Throwable th2) {
                throw th2;
            }
        }
    }

    public static void e(Context context) {
        synchronized (r) {
            try {
                if (recoveryBusy()) {
                    return;
                }
                new NotificationBlocker(context).restoreNotifications();
                if (recoveryBusy()) return;
                if (PrivilegeManager.e(context).n() == null) {
                    if (!recoveryBusy() && hasPendingRecovery(context)) f(context);
                    return;
                }
                new BatterySaver(context).disableBatterySaver();
                if (recoveryBusy()) {
                    return;
                }
                new ShowTouchesHelper(context).restoreShowTouches();
                if (recoveryBusy()) {
                    return;
                }
                NetworkOptimizer networkOptimizer = new NetworkOptimizer(context, new u40(16));
                networkOptimizer.destroyed = true;
                networkOptimizer.active = false;
                networkOptimizer.sync();
                networkOptimizer.workerExecutor.shutdown();
                if (recoveryBusy()) {
                    return;
                }
                if (!recoveryBusy() && GfxProfileApplier.b(context)) {
                    GfxProfileApplier.s(context, OverlayService::recoveryBusy);
                }
            } catch (Throwable th) {
                throw th;
            }
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r2v0, types: [ll0, u1] */
    public static synchronized void f(final Context context) {
        if (s != null) {
            return;
        }
        final PrivilegeManager v1VarE = PrivilegeManager.e(context);
        PrivilegeStateListener r2 = new PrivilegeStateListener() {
            @Override // defpackage.PrivilegeStateListener
            public final void a() {
                PrivilegeManager v1Var = v1VarE;
                Context context2 = context;
                synchronized (OverlayService.class) {
                    if (OverlayService.s == this && v1Var.n() != null && !OverlayService.recoveryBusy()) {
                        v1Var.i(this);
                        OverlayService.s = null;
                        if (OverlayService.hasPendingRecovery(context2)) {
                            new Thread(new e4(context2, 7), "zayon-restore").start();
                        }
                    }
                }
            }
        };
        s = r2;
        v1VarE.b(r2);
        // Close transport-registration race.
        r2.a();
    }

    // The signed start ticket is checked on attach. The current Guarly grant
    // controls the lifetime of an already admitted panel, including renewals.
    public final void a() {
        if (this.h == null || visualJob != null) return;
        long remaining = GameSpaceSession.remainingMs();
        if (remaining > 0) {
            sessionCheck.schedule(remaining);
            return;
        }
        terminalExit.clear();
        VisualRecovery.forget(this);
        this.n = "session_expired";
        clearGameResolutionAccess();
        try {
            if (this.h.isVisible()) Toast.makeText(this, getString(R.string.mo_space_expired), Toast.LENGTH_LONG).show();
        } catch (RuntimeException | LinkageError failure) {
            cleanupFailed = true;
            com.example.data.logs.AppLogStore.error("overlay", "OverlayService: falha ao consultar painel vencido", failure);
        } finally {
            com.example.data.logs.AppLogStore.warn("overlay", "OverlayService: sessão do Guarly encerrada");
            stopSelf();
        }
    }

    @Override // android.app.Service, android.content.ContextWrapper
    public final void attachBaseContext(Context context) {
        Context contextN = ee2.n(context);
        Configuration configuration = new Configuration();
        configuration.uiMode = 32;
        if (Build.VERSION.SDK_INT < 33) {
            configuration.setLocales(contextN.getResources().getConfiguration().getLocales());
        }
        super.attachBaseContext(contextN.createConfigurationContext(configuration));
    }

    @Override // android.app.Service
    public final IBinder onBind(Intent intent) {
        return null;
    }

    @Override // android.app.Service, android.content.ComponentCallbacks
    public final void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        CloudOverlaySession dl0Var = this.h;
        if (dl0Var != null) {
            try {
                dl0Var.configurationChanged(configuration);
            } catch (RuntimeException | LinkageError failure) {
                cleanupFailed = true;
                this.n = "panel_configuration_failed";
                com.example.data.logs.AppLogStore.error("overlay", "OverlayService: falha ao ajustar configuração", failure);
                stopSelf();
            }
        }
    }

    @Override // android.app.Service
    public final void onDestroy() {
        cancelRecovery();
        clearGameResolutionAccess();
        String str = this.n != null ? this.n : "service_stopped";
        if (attempt != null) attempt.stopped(this, str);
        sessionCheck.cancel();
        try {
            unregisterReceiver(this.o);
        } catch (IllegalArgumentException unused) {
        }
        boolean hadSession = this.h != null;
        try { closeCurrent(false); }
        catch (RuntimeException | LinkageError failure) {
            com.example.data.logs.AppLogStore.error("overlay", "OverlayService: falha ao encerrar o painel", failure);
        }
        boolean z = cleanupFailed || (!hadSession && !q && GfxProfileApplier.b(this));
        p = false;
        recoveryPanelLive = false;
        OverlayStopLog.g(this, str);
        Context applicationContext = getApplicationContext();
        if (z) {
            new Thread(new e4(applicationContext, 8), "zayon-restore").start();
        } else {
            new Handler(Looper.getMainLooper()).postDelayed(new e4(applicationContext, 9), 15000L);
        }
        super.onDestroy();
    }

    @Override // android.app.Service
    public final int onStartCommand(Intent intent, int i, int i2) {
        if (intent == null && (visualJob != null || h != null || windows != null)) {
            return visualJob == null ? START_STICKY : START_NOT_STICKY;
        }
        if (intent != null) cancelRecovery();
        if (intent != null && "com.zayon.optimize.overlay.STOP".equals(intent.getAction())) {
            q = false;
            this.n = "game_launch_failed";
            stopSelf();
            return 2;
        }
        // Controller may attach before p/q are set.
        recoveryPanelLive = true;
        attempt = PanelAttempt.from(intent);
        try {
            return startPanel(intent);
        } catch (Exception | LinkageError failure) {
            cleanupFailed = true;
            android.util.Log.e("Guarly", "Falha ao iniciar o painel", failure);
            com.example.data.logs.AppLogStore.error("overlay", "OverlayService.startPanel: falha ao iniciar o painel", failure);
            if (attempt != null) attempt.failed(this, "OverlayService.startPanel: " + failure.getClass().getSimpleName());
            // No live Game Space message slot belongs to an orphan service request.
            // The exact startup failure above remains logged; stop as before.
            p = q = false;
            clearGameResolutionAccess();
            this.n = "panel_start_failed";
            sessionCheck.cancel();
            stopSelf(i2);
            return START_NOT_STICKY;
        } finally {
            if (attempt != null) com.example.ui.zayon.gamespace.GameSpaceActivity.launchingOverlay = false;
        }
    }

    private boolean listening;
    private int startPanel(Intent intent) {
        if (!listening) {
            registerReceiver(this.o, new IntentFilter("android.intent.action.SCREEN_ON"));
            listening = true;
        }
        NotificationManager notificationManager = (NotificationManager) getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && notificationManager != null) {
            notificationManager.createNotificationChannel(new NotificationChannel("zayon_overlay", getString(R.string.mo_fgs_channel), 2));
        }
        SimpleNotificationBuilder pi0Var = new SimpleNotificationBuilder(this, "zayon_overlay");
        pi0Var.u.icon = R.drawable.ic_zayon_mark;
        pi0Var.e = SimpleNotificationBuilder.c(getString(R.string.mo_fgs_title));
        pi0Var.d(2, true);
        pi0Var.v = true;
        Notification notificationB = pi0Var.b();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(4201, notificationB, 1073741824);
        } else {
            startForeground(4201, notificationB);
        }
        if (intent == null) {
            visualJob = VisualRecovery.begin(this);
            return START_NOT_STICKY;
        }
        // Only the independently enabled overlay can start without a Game Space admission.
        if (attempt == null &&
                (intent.hasExtra(PanelAttempt.EXTRA) || !OverlayLauncher.INSTANCE.isEnabled(this))) {
            q = false;
            this.n = "invalid_attempt";
            com.example.data.logs.AppLogStore.warn("overlay", "OverlayService: tentativa ausente ou desatualizada");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (attempt != null) {
            attempt.serviceStarted = true;
            if (!attempt.canAttach()) {
                q = false;
                this.n = "session_expired";
                stopSelf();
                return START_NOT_STICKY;
            }
        }
        if (!Settings.canDrawOverlays(this)) {
            q = false;
            this.n = "no_overlay_perm";
            stopSelf();
            return 2;
        }
        long remaining = GameSpaceSession.remainingMs();
        if (remaining <= 0) {
            q = false;
            this.n = "session_expired";
            stopSelf();
            return START_NOT_STICKY;
        }
        GameSpaceSession.onGrantChanged = sessionCheck;
        sessionCheck.schedule(remaining);
        String stringExtra = intent.getStringExtra("com.zayon.optimize.overlay.PACKAGE");
        if (this.h != null || this.windows != null) {
            closeCurrent(true);
            OverlayStopLog.g(this, "relaunch");
        }
        p = false;
        q = false;
        this.n = null;
        dismissed = false;
        postGameReopened = false;
        terminalExit.clear();
        lastVisibleTarget = null;
        lastVisibleRevision = -1L;
        OverlayWindowTracker current = new OverlayWindowTracker((WindowManager) getSystemService(WINDOW_SERVICE));
        this.windows = current;
        CloudOverlayEntry entry = createOverlayEntry();
        final long resolutionRevision = GameSpaceSession.activityRevision();
        if (stringExtra != null && GameSpaceSession.activityAccess(resolutionRevision)
                && (attempt != null ? attempt.canAttach() : OverlayLauncher.INSTANCE.isEnabled(this))) {
            gameResolutionAccess = new GameResolutionAccess(stringExtra, resolutionRevision);
            GameResolutionAccess replaced = CURRENT_RESOLUTION_ACCESS.getAndSet(gameResolutionAccess);
            if (replaced != null) DisplayResolutionApplier.endHostGameSession(this, replaced);
        }
        this.h = entry.create(this, current, stringExtra, reason -> {
            if (this.windows != current) return;
            clearGameResolutionAccess();
            if (reopenVisualAfterExit(reason)) return;
            dismissPanel(h);
            this.n = reason;
            stopSelf();
        }, attempt != null ? attempt.requestedAt : System.currentTimeMillis());
        h.start(ball -> {
            if (this.windows != current) return;
            if (attempt != null) attempt.watch(ball);
            p = true;
        });
        synchronized (OverlayStopLog.class) {
            SharedPreferences.Editor editorPutLong = getApplicationContext().getSharedPreferences("zayon_stop_log", 0).edit().putLong("live_at", System.currentTimeMillis());
            String strA = PrivilegeManager.e(this).a();
            editorPutLong.putString("path", strA == null ? "none" : strA.toLowerCase(Locale.ROOT)).remove("hidden").commit();
        }
        return Build.VERSION.SDK_INT >= 30 && stringExtra != null ? START_STICKY : START_NOT_STICKY;
    }

    protected CloudOverlayEntry createOverlayEntry() {
        return CloudUiRuntime.createFeature(
                "com.example.cloud.features.RealCloudOverlayEntry", CloudOverlayEntry.class);
    }

    private void closeCurrent(boolean relaunch) {
        clearGameResolutionAccess();
        CloudOverlaySession session = this.h;
        OverlayWindowTracker current = this.windows;
        this.h = null;
        this.windows = null;
        try {
            if (session != null) session.close(relaunch);
        } catch (RuntimeException | LinkageError failure) {
            cleanupFailed = true;
            throw failure;
        } finally {
            if (current != null) {
                try {
                    if (!current.closeAll()) {
                        cleanupFailed = true;
                        new Handler(Looper.getMainLooper()).post(current::closeAll);
                    }
                } catch (RuntimeException | LinkageError failure) {
                    cleanupFailed = true;
                    com.example.data.logs.AppLogStore.error("overlay", "OverlayService: falha ao restaurar janelas", failure);
                }
            }
        }
    }

    @Override // android.app.Service
    public final void onTaskRemoved(Intent intent) {
        cancelRecovery();
        clearGameResolutionAccess();
        this.n = "task_removed";
        stopSelf();
        super.onTaskRemoved(intent);
    }
}
