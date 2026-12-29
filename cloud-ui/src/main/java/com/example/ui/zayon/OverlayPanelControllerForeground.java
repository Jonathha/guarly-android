package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;

/** Extracted controller operations: Foreground. No independent state. */
final class OverlayPanelControllerForeground {
    private OverlayPanelControllerForeground() {}

    static void Q(OverlayPanelController controller, boolean z) {
        // Stop an in-flight network confirmation immediately when leaving;
        // the ordered worker will finish the restoration.
        controller.network.active = z && controller.hasForegroundEffectAccess();
        if (controller.b != null) {
            if (z && controller.hasForegroundEffectAccess()) DisplayResolutionApplier.enterGameSession(controller.a, controller.b, controller.resolutionSessionOwner);
            else if (!z) DisplayResolutionApplier.leaveGameSession(controller.a, controller.resolutionSessionOwner);
        }
        if (z && controller.h > 0) {
            Context context = controller.a;
            long jCurrentTimeMillis = System.currentTimeMillis() - controller.h;
            synchronized (OverlayStopLog.class) {
                SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_stop_log", 0);
                if (sharedPreferences.getLong("live_at", 0L) != 0 && jCurrentTimeMillis > sharedPreferences.getLong("hidden", 0L)) {
                    sharedPreferences.edit().putLong("hidden", jCurrentTimeMillis).apply();
                }
            }
        }
        t00 t00Var = controller.h0;
        if (t00Var != null) {
            boolean z2 = z && controller.e;
            if (z2 != t00Var.k) {
                t00Var.k = z2;
                t00Var.f();
            }
        }
        mk mkVar = controller.l0;
        if (mkVar != null) {
            boolean z3 = z && controller.e;
            if (z3 != mkVar.g) {
                mkVar.g = z3;
                mkVar.b();
            }
        }
        kc0 kc0Var = controller.q0;
        if (kc0Var != null) {
            boolean z4 = z && controller.e;
            if (z4 != kc0Var.a) {
                kc0Var.a = z4;
                kc0Var.b();
            }
        }
        for (fr frVar : controller.r0) {
            if (frVar != null) {
                boolean shouldEnable = z && controller.e;
                if (shouldEnable != frVar.e) {
                    frVar.e = shouldEnable;
                    frVar.e();
                }
            }
        }
        r41 r41Var = controller.s;
        boolean z6 = z && controller.e;
        if (r41Var.o != z6) {
            r41Var.o = z6;
            r41Var.d();
        }
        v10 v10Var = controller.i0;
        if (v10Var != null) {
            boolean z8 = z && controller.e;
            if (z8 != v10Var.i) {
                v10Var.i = z8;
                v10Var.d();
            }
        }
        HeatMonitor d40Var = controller.w0;
        if (d40Var != null) {
            boolean z9 = z && controller.e;
            if (z9 != d40Var.f) {
                d40Var.f = z9;
                if (z9) {
                    d40Var.k = 0;
                }
                d40Var.c();
            }
        }
        OverlayPanelControllerForegroundVisibility.apply(controller, z);
    }
}
