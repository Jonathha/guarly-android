package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;

/*
 * Runnable of the floating panel controller OverlayPanelController (R8-merged, 3 cases).
 * Reference: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/lk0.smali
 * Smali packed-switch: case 0 -> pswitch_1, case 1 -> pswitch_0, default (2) -> fall-through block.
 *
 *   case 0  -> applies the master on/off state (field j) to the OverlayPanelController feature helpers n, o, p, q,
 *              then applies the graphics profile (on) or restores the saved one (off).
 *   case 1  -> stores field j in OverlayPanelController.L0 and calls OverlayPanelController.b0().
 *   default -> sets the "stopped" flag on helpers o and p, then (when j is false)
 *              runs GfxProfileApplier.s(context, OverlayServiceStateSupplier(0)).
 */
public final /* synthetic */ class lk0 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ OverlayPanelController i;
    public final /* synthetic */ boolean j;

    public /* synthetic */ lk0(OverlayPanelController dl0Var, boolean z, int i) {
        this.h = i;
        this.i = dl0Var;
        this.j = z;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 3:
            case 0: {
                OverlayPanelController panel = this.i;
                boolean enabled = this.j;
                synchronized (com.zayon.optimize.overlay.OverlayService.r) {
                    if (!panel.shouldRunForegroundEffects(enabled)) return;
                    // All settings are re-read from the saved preferences. Disabling a
                    // session restores effects without changing the user's configuration.
                    if (enabled && panel.notificationBlocker.prefs.getBoolean("on", false)) {
                        panel.notificationBlocker.blockNotifications();
                    } else {
                        panel.notificationBlocker.restoreNotifications();
                    }
                    if (!panel.shouldRunForegroundEffects(enabled)) return;
                    if (enabled && panel.batterySaver.prefs.getBoolean("on", false)) {
                        panel.batterySaver.enableBatterySaver();
                    } else {
                        panel.batterySaver.disableBatterySaver();
                    }
                    if (!panel.shouldRunForegroundEffects(enabled)) return;
                    if (enabled && panel.showTouches.prefs.getBoolean("on", false)) {
                        panel.showTouches.applyShowTouches();
                    } else {
                        panel.showTouches.restoreShowTouches();
                    }
                    if (!panel.shouldRunForegroundEffects(enabled)) return;
                    NetworkOptimizer network = panel.network;
                    network.active = enabled;
                    network.requestSync();
                    if (this.h == 3) return; // startup only clears inherited non-graphics effects
                    Context context = panel.a;
                    if (enabled) {
                        GfxProfileApplier.c(context, panel.b,
                                () -> !panel.shouldRunForegroundEffects(true));
                    } else {
                        // Restore both the temporary controls and the ANGLE/texture
                        // snapshot (s also includes the old u restore route).
                        GfxProfileApplier.s(context, () -> !panel.shouldRunForegroundEffects(false));
                    }
                }
                return;
            }
            case 1: {
                OverlayPanelController panel = this.i;
                panel.L0 = Boolean.valueOf(this.j);
                panel.b0();
                return;
            }
            default: {
                OverlayPanelController panel = this.i;
                boolean flag = this.j;
                // Closing a panel is a UI operation; serialize its system restores
                // on this worker, not under a long-lived monitor on the main Handler.
                synchronized (com.zayon.optimize.overlay.OverlayService.r) {
                    if (!panel.ownsPanelGeneration()) return;
                    panel.notificationBlocker.restoreNotifications();
                    BatterySaver batterySaver = panel.batterySaver;
                    synchronized (batterySaver) {
                        batterySaver.closed = true;
                        if (panel.ownsPanelGeneration()) batterySaver.disableBatterySaver();
                    }
                    ShowTouchesHelper showTouches = panel.showTouches;
                    synchronized (showTouches) {
                        showTouches.closed = true;
                        if (panel.ownsPanelGeneration()) showTouches.restoreShowTouches();
                    }
                    if (!flag && panel.ownsPanelGeneration()) {
                        GfxProfileApplier.s(panel.a, () -> !panel.ownsPanelGeneration()
                                || com.zayon.optimize.overlay.OverlayService.q);
                    }
                }
                return;
            }
        }
    }
}
