package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import com.example.guarly.cloud.resources.R;
import com.zayon.optimize.overlay.OverlayService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shared storage for the controller; public fields remain accessible to the existing reflection consumers. */
public abstract class OverlayPanelControllerState {
    public WindowManager.LayoutParams A, U0, v, x;
    public qt0 A0;
    public boolean B, D0, E0, F0, J0, K0, P0, Q0, T, U, V, Y, Z, a0, b1, e, e1, h1, i1, j1, o0;
    public rt0 B0;
    public float C, D, F, G, L, R, S;
    public tt0 C0;
    public String E;
    public long G0, W, f1, g, h;
    public final float[] H;
    public final dk0 H0, I0, N, P, f0, g0;
    public ValueAnimator I;
    public final ArrayList J;
    public int K, v0, v1, w1, x1;
    public Boolean L0;
    public volatile boolean M, m1, t1, u1, f;
    public vc M0;
    public ai0 N0;
    public final vk0 O;
    public NetworkPingMonitor O0;
    public final HashSet Q;
    public RamCleanResult R0;
    public RamCleanEffectView S0;
    public OverlayResolutionView T0;
    public OverlayToastView X;
    public final OverlayPanelTicker Y0, n1, o1, p1, z1;
    public final Context a;
    public final String b;
    public Uri b0;
    public final java.util.function.Consumer<String> c;
    public fw0 c0;
    public final OverlayEventReceiver c1;
    public View d0;
    public final xk0 d1;
    public Bitmap e0, n0;
    public ForegroundAppWatcher g1;
    public t00 h0;
    public final WindowManager i;
    public v10 i0;
    public final OverlayTheme j;
    public yf0 j0;
    public final gp3 k;
    public ok k0;
    public final PrivilegeStateListener k1;
    public final Handler l;
    public mk l0;
    public final ExecutorService l1, m, q1;
    public nk m0;
    public final NotificationBlocker notificationBlocker;
    public final BatterySaver batterySaver;
    public final ShowTouchesHelper showTouches;
    public ic0 p0;
    public final NetworkOptimizer network;
    public kc0 q0;
    public final AudioManager r;
    public final fr[] r0;
    public mx r1;
    public final r41 s;
    public gr s0;
    public ik s1;
    public hs0 t0;
    public EdgeDockGuideView u;
    public ml0 u0;
    public ec w;
    public HeatMonitor w0;
    public e40 x0;
    public OverlayLogoEffectView y;
    public ThermalToastView y0;
    public OverlayPanelView z;
    public final OverlayResolutionBridge z0;
    public final long d;
    final ResolutionUiState resolutionUi = new ResolutionUiState();
    private int resolutionTouchPhysicalWidth = -1;
    private int resolutionTouchPhysicalHeight = -1;
    private boolean resolutionTouchMappingDirty = true;
    private final long panelAccessRevision = com.example.license.GameSpaceSession.activityRevision();
    final String resolutionSessionOwner = java.util.UUID.randomUUID().toString();
    long foregroundEvidenceGeneration;

    static Context visualContext(OverlayService overlayService) {
        int iF = fa3.f(overlayService);
        Context resourceContext = com.example.cloud.ui.CloudResources.wrap(overlayService);
        return iF != 0 ? new HueShiftContextWrapper(resourceContext, HueShiftContextWrapper.e[iF], HueShiftContextWrapper.f[iF]) : resourceContext;
    }

    OverlayPanelControllerState(OverlayService overlayService, WindowManager windows, String str, java.util.function.Consumer<String> stop, long requestedAt) {
        OverlayPanelController controller = (OverlayPanelController) this;
        this.d = requestedAt;
        this.f = str == null;
        // The panel starts hidden until foreground confirmation. A zero
        // timestamp makes the existing eight-minute timeout expire instantly.
        this.h = System.currentTimeMillis();
        int i = 1;
        Handler handler = new Handler(Looper.getMainLooper());
        this.l = handler;
        ExecutorService executorServiceNewSingleThreadExecutor = Executors.newSingleThreadExecutor();
        this.m = executorServiceNewSingleThreadExecutor;
        this.F = 64.0f;
        this.G = 1.0f;
        this.H = new float[10];
        this.J = new ArrayList();
        this.K = -1;
        this.L = -1.0f;
        this.N = new dk0(controller, 16);
        this.O = new vk0(controller);
        this.P = new dk0(controller, 17);
        this.Q = new HashSet();
        this.f0 = new dk0(controller, 18);
        this.g0 = new dk0(controller, 19);
        this.r0 = new fr[3];
        this.v0 = -1;
        this.z0 = new OverlayResolutionBridge(controller);
        this.H0 = new dk0(controller, 20);
        int i2 = 0;
        this.I0 = new dk0(controller, i2);
        this.Y0 = new OverlayPanelTicker(controller, i2);
        this.c1 = new OverlayEventReceiver(5, controller);
        this.d1 = new xk0(controller, handler);
        this.e1 = true;
        this.f1 = Long.MAX_VALUE;
        this.k1 = () -> { if (!this.M && this.h1 && this.g1 == null) controller.e0(); };
        this.l1 = Executors.newSingleThreadExecutor();
        this.n1 = new OverlayPanelTicker(controller, i);
        this.o1 = new OverlayPanelTicker(controller, 2);
        this.p1 = new OverlayPanelTicker(controller, 3);
        this.q1 = Executors.newSingleThreadExecutor();
        this.v1 = -1;
        this.w1 = -1;
        this.x1 = -1;
        this.z1 = new OverlayPanelTicker(controller, 4);
        Context themedContext = visualContext(overlayService);
        this.a = themedContext;
        this.b = str;
        this.c = stop;
        this.i = java.util.Objects.requireNonNull(windows);
        this.r = (AudioManager) themedContext.getSystemService("audio");
        this.j = new OverlayTheme(themedContext);
        gp3 gp3Var = new gp3(themedContext, 9);
        SharedPreferences sharedPreferences = (SharedPreferences) gp3Var.i;
        this.k = gp3Var;
        this.notificationBlocker = new NotificationBlocker(themedContext);
        this.batterySaver = new BatterySaver(themedContext);
        this.showTouches = new ShowTouchesHelper(themedContext);
        this.network = new NetworkOptimizer(themedContext, new OverlayDnsFailureCallback(controller));
        this.C = sharedPreferences.getFloat("ball_x", 28.0f);
        this.D = sharedPreferences.getFloat("ball_y", 250.0f);
        this.E = sharedPreferences.getString("ball_dock", "");
        dy2 dy2VarF = gp3Var.F();
        this.F = (dy2VarF.a * 64.0f) / 100.0f;
        this.G = dy2VarF.b / 100.0f;
        this.s = new r41(themedContext, executorServiceNewSingleThreadExecutor, gp3Var.n0(), gp3Var.J(),
                this.b, state -> handler.post(() -> OverlayPanelControllerControls.manualTouchChanged(controller, state)));
    }

    final long panelAccessRevision() { return panelAccessRevision; }

    final void updateResolutionTouchMappingState(int rotation, int width, int height) {
        r41 motor = this.s;
        int physicalWidth = 0, physicalHeight = 0;
        if (DisplayResolutionApplier.i(motor.a).getBoolean("applied", false)) {
            DisplayManager manager = (DisplayManager) motor.a.getSystemService(DisplayManager.class);
            Display display = manager == null ? null : manager.getDisplay(0);
            if (display != null) {
                Display.Mode mode = display.getMode();
                physicalWidth = mode.getPhysicalWidth();
                physicalHeight = mode.getPhysicalHeight();
            }
        }
        if (!resolutionTouchMappingDirty && motor.q == rotation && motor.r == width && motor.s == height
                && resolutionTouchPhysicalWidth == physicalWidth
                && resolutionTouchPhysicalHeight == physicalHeight) return;
        resolutionTouchMappingDirty = true;
        motor.q = rotation;
        motor.r = width;
        motor.s = height;
        motor.b(rotation, width, height, physicalWidth, physicalHeight);
        motor.d();
        resolutionTouchPhysicalWidth = physicalWidth;
        resolutionTouchPhysicalHeight = physicalHeight;
        resolutionTouchMappingDirty = false;
    }
}
