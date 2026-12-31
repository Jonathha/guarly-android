package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import com.example.guarly.cloud.resources.R;
import com.zayon.optimize.overlay.OverlayService;

/** Android component and native launch owner. */
public final class OverlayPanelController extends OverlayPanelControllerState implements com.example.cloud.ui.CloudOverlaySession {
    public static final LinearInterpolator A1 = new LinearInterpolator();
    private static final java.util.concurrent.atomic.AtomicLong PANEL_GENERATION =
            new java.util.concurrent.atomic.AtomicLong();
    private long panelGeneration;
    final OverlayService host;

    void saveVisualState() {
        host.panelState(this, b, d, f && e && !M, z != null);
    }

    @Override public void trimVisualCache() { OverlayIconBitmapCache.a.clear(); }

    private boolean terminalRestoreStarted;
    private boolean nativeTouchCleanupStarted;
    public OverlayPanelController(OverlayService overlayService, WindowManager windows, String str, java.util.function.Consumer<String> stop, long requestedAt) {
        super(overlayService, windows, str, stop, requestedAt);
        host = overlayService;
    }

    private void manualTouchChanged(String state) { OverlayPanelControllerControls.manualTouchChanged(this, state); }
    public static void R(WindowManager.LayoutParams layoutParams, boolean z) {
        if (z) {
            layoutParams.flags &= -17;
        } else {
            layoutParams.flags |= 16;
        }
    }
    public static float x(float f, float f2, float f3) {
        return pj.w(f2, f, f3, f);
    }
    public final void A(boolean z, Bitmap bitmap) { OverlayPanelControllerCapture.A(this, z, bitmap); }
    public final void B(int i) { OverlayPanelControllerControls.B(this, i); }
    public final void C() { OverlayPanelControllerWindows.C(this); }
    public final void D() { OverlayPanelControllerIntro.D(this); }
    public final void E() { OverlayPanelControllerDisplayGeometry.E(this); }
    public final void F(OverlayControlConfig controlConfig, boolean z, TouchSensitivityState touchState) { OverlayPanelControllerControls.F(this, controlConfig, z, touchState); }
    public final void G() { OverlayPanelControllerDeviceObservers.G(this); }
    public final WindowManager.LayoutParams H(int i, int i2, boolean z) { return OverlayPanelControllerWindows.H(this, i, i2, z); }
    public final void I() { OverlayPanelControllerPanelMotion.I(this); }
    public final void J(OverlayControlConfig controlConfig) { OverlayPanelControllerControls.J(this, controlConfig); }
    public final cl0 K() { return OverlayPanelControllerIntro.K(this); }
    public final void L() { OverlayPanelControllerControls.L(this); }
    public final void M(View view) { OverlayPanelControllerWindows.M(this, view); }
    private void detachWindow(View view, boolean knownAdded) { OverlayPanelControllerWindows.detachWindow(this, view, knownAdded); }
    public final void N() { OverlayPanelControllerMessages.N(this); }
    public final void O() { OverlayPanelControllerMessages.O(this); }
    public final void P() { OverlayPanelControllerForegroundEvidence.P(this); }
    boolean ownsPanelGeneration() {
        return panelGeneration != 0 && panelGeneration == PANEL_GENERATION.get();
    }
    boolean hasForegroundEffectAccess() {
        // Continuation-only access covers the already-open game/telemetry,
        // not initiating a fresh device-global change after a commercial refusal.
        return com.example.license.GameSpaceSession.activityAccess(panelAccessRevision());
    }
    private boolean hasForegroundDisplayAccess() {
        return hasForegroundEffectAccess()
                || com.example.license.GameSpaceSession.continuationAccessForGame(panelAccessRevision(), this.b);
    }
    boolean shouldRunForegroundEffects(boolean enabled) { return OverlayPanelControllerForegroundEvidence.shouldRunForegroundEffects(this, enabled); }
    void queueForegroundEffects(boolean enabled) { OverlayPanelControllerForegroundEvidence.queueForegroundEffects(this, enabled); }
    private void scheduleTerminalRestore(boolean relaunch) {
        if (terminalRestoreStarted) return;
        terminalRestoreStarted = true;
        this.notificationBlocker.destroyed = true;
        this.network.destroyed = true;
        this.network.active = false;
        new Thread(new lk0(this, relaunch, 2), "zayon-hemat-close").start();
    }
    public final void Q(boolean z) {
        // Every observed foreground event invalidates an older asynchronous
        // foreground query, even if visibility was already correct.
        this.foregroundEvidenceGeneration++;
        if (this.M || !ownsPanelGeneration()) return;
        if (z && !hasForegroundDisplayAccess()) return;
        if (z == this.f) {
            return;
        }
        this.f = z;
        OverlayPanelControllerForeground.Q(this, z);
        saveVisualState();
    }
    public final void S() { OverlayPanelControllerPanelMotion.S(this); }
    public final void T(Bitmap bitmap) { OverlayPanelControllerCapture.T(this, bitmap); }
    public final void U() { OverlayPanelControllerPanelMotion.U(this); }
    private void expand() { OverlayPanelControllerPanelMotion.expand(this); }
    public final void V() { OverlayPanelControllerMessages.V(this); }
    public final void W(String str) { OverlayPanelControllerMessages.W(this, str); }
    public final void X(int i, String str) { OverlayPanelControllerMessages.X(this, i, str); }
    public final void Y(boolean z) { OverlayPanelControllerDeviceObservers.Y(this, z); }
    public final OverlayControlConfig Z(OverlayControlConfig controlConfig) { return OverlayPanelControllerControls.Z(this, controlConfig); }
    public final boolean a(View view, WindowManager.LayoutParams layoutParams) { return OverlayPanelControllerWindows.a(this, view, layoutParams); }
    public final void a0() { OverlayPanelControllerCaptureResult.a0(this); }
    public final <T extends View> boolean openConfig(OverlayPanelView source,
            java.util.function.Supplier<T> create,
            java.util.function.Function<T, WindowManager.LayoutParams> params,
            java.util.function.Consumer<T> owner) { return OverlayPanelControllerWindows.openConfig(this, source, create, params, owner); }
    public final void b(View view, WindowManager.LayoutParams layoutParams) { OverlayPanelControllerWindows.b(this, view, layoutParams); }
    public final void b0() { OverlayPanelControllerMessages.b0(this); }
    public final void c(final float[] fArr) { OverlayPanelControllerPanelMotion.c(this, fArr); }
    public final void c0() { OverlayPanelControllerDeviceObservers.c0(this); }
    public final void d(float[] fArr) { OverlayPanelControllerPanelMotion.d(this, fArr); }
    public final float[] d0() { return OverlayPanelControllerPanelMotion.d0(this); }
    public final Bitmap e() { return OverlayPanelControllerCapture.e(this); }
    public final boolean e0() { return OverlayPanelControllerForegroundEvidence.e0(this); }
    public final void f() { OverlayPanelControllerDisplayGeometry.f(this); }
    public final void f0(View view, WindowManager.LayoutParams layoutParams) { OverlayPanelControllerWindows.f0(this, view, layoutParams); }
    public final void g() { OverlayPanelControllerPanelMotion.g(this); }
    public final void g0(boolean z) { OverlayPanelControllerDeviceObservers.g0(this, z); }
    public final void h() { OverlayPanelControllerConfigClose.h(this); }
    public final String h0() { return OverlayPanelControllerDeviceObservers.h0(this); }
    public final void i() { OverlayPanelControllerConfigClose.i(this); }
    public final void j() { OverlayPanelControllerConfigClose.j(this); }
    public final void k() { OverlayPanelControllerConfigClose.k(this); }
    public final void l() { OverlayPanelControllerConfigClose.l(this); }
    public final void m() { OverlayPanelControllerConfigClose.m(this); }
    public final void n() { OverlayPanelControllerResolution.n(this); }
    public final void o() { OverlayPanelControllerMessages.o(this); }
    public final int q() { return OverlayPanelControllerDisplayGeometry.q(this); }
    public final void r(boolean z) { OverlayPanelControllerLifecycleStop.r(this, z, this::scheduleTerminalRestore, this::stopTouchController); }
    public final void s(boolean z) { OverlayPanelControllerConfigClose.s(this, z); }
    public final void t(boolean z) { OverlayPanelControllerConfigClose.t(this, z); }
    private boolean ownsResolutionView(OverlayResolutionView view) { return OverlayPanelControllerResolution.ownsResolutionView(this, view); }
    boolean beginResolutionPreview(OverlayResolutionView view, int width, int height, int dpi) { return OverlayPanelControllerResolution.beginResolutionPreview(this, view, width, height, dpi); }
    private String resolutionFailure(boolean missingAccess, boolean restoring) { return OverlayPanelControllerResolution.resolutionFailure(this, missingAccess, restoring); }
    void resetResolution(OverlayResolutionView view) { OverlayPanelControllerResolution.resetResolution(this, view); }
    void closeResolutionView(OverlayResolutionView view) { OverlayPanelControllerResolution.closeResolutionView(this, view); }
    void cancelResolutionPreview(OverlayResolutionView view) { OverlayPanelControllerResolution.cancelResolutionPreview(this, view); }
    void expireResolutionPreview() { OverlayPanelControllerResolution.expireResolutionPreview(this); }
    private void cancelResolutionPreviewOnClose() { OverlayPanelControllerResolution.cancelResolutionPreviewOnClose(this); }
    private void requestResolutionRevert(OverlayResolutionView view, String message, String priorFailure) { OverlayPanelControllerResolution.requestResolutionRevert(this, view, message, priorFailure); }
    private void submitResolutionRevert(long token, OverlayResolutionView view, String message, String priorFailure) { OverlayPanelControllerResolution.submitResolutionRevert(this, token, view, message, priorFailure); }
    public final void u(String str, boolean keep) { OverlayPanelControllerResolution.u(this, str, keep); }
    public final void v() { OverlayPanelControllerCaptureResult.v(this); }
    public final void w(Runnable runnable, boolean z) { OverlayPanelControllerPanelMotion.w(this, runnable, z); }
    public final void y() { OverlayPanelControllerCaptureResult.y(this); }
    private void refreshResolutionTouchMapping() { OverlayPanelControllerDisplayGeometry.refreshResolutionTouchMapping(this); }
    private void updateResolutionTouchMapping(int rotation, int width, int height) { updateResolutionTouchMappingState(rotation, width, height); }
    public final void z() { OverlayPanelControllerDisplayGeometry.z(this); }
    @Override
    public void start(java.util.function.Consumer<View> attached) {
        OverlayPanelController dl0Var2 = this;
        this.panelGeneration = PANEL_GENERATION.incrementAndGet();
        OverlayPanelControllerLifecycleStart.start(dl0Var2, attached);
    }
    @Override public boolean isVisible() { return this.f; }
    @Override public void configurationChanged(android.content.res.Configuration configuration) { OverlayPanelControllerLifecycleStart.configurationChanged(this, configuration); }
    private void stopTouchController() {
        if (nativeTouchCleanupStarted) return;
        nativeTouchCleanupStarted = true;
        r41 motor = this.s;
        motor.p = true;
        try { motor.closeManualTouch(); }
        finally {
            try { motor.c.i(motor.m); }
            finally {
                try { motor.l.removeCallbacksAndMessages(null); }
                finally { new Thread(new q41(motor, 0), "zayon-touch-stop").start(); }
            }
        }
    }
    private static void emergency(Runnable cleanup) { OverlayPanelControllerCleanup.emergency(cleanup); }
    @Override public void close(boolean relaunch) { OverlayPanelControllerCleanup.close(this, relaunch, this::scheduleTerminalRestore, this::cancelResolutionPreviewOnClose, this::stopTouchController); }
}
