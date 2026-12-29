package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.hardware.display.DisplayManager;
import android.os.Handler;

/** Extracted controller operations: LifecycleStop. No independent state. */
final class OverlayPanelControllerLifecycleStop {
    private OverlayPanelControllerLifecycleStop() {}

    static void r(OverlayPanelController controller, boolean z, java.util.function.Consumer<Boolean> terminalRestore, Runnable stopTouch) {
        ValueAnimator valueAnimator;
        controller.M = true;
        terminalRestore.accept(z);
        DisplayResolutionApplier.leaveGameSession(controller.a, controller.resolutionSessionOwner);
        stopTouch.run();
        controller.m();
        NetworkOptimizer networkVar = controller.network;
        networkVar.destroyed = true;
        networkVar.active = false;
        networkVar.workerExecutor.execute(new NetworkOptimizerSyncRunnable(networkVar, 0));
        networkVar.workerExecutor.shutdown();
        controller.t(false);
        Handler handler = controller.l;
        ForegroundAppWatcher appWatcher = controller.g1;
        if (appWatcher != null) {
            appWatcher.h = true;
            appWatcher.cancelExitCheck();
            appWatcher.d.removeCallbacks(appWatcher.k);
            ShellProcessHandle watchProcess = appWatcher.e;
            if (watchProcess != null) {
                new Thread(new ShellProcessCloseRunnable(watchProcess, 0), "zayon-fg-close").start();
            }
            appWatcher.e = null;
        }
        controller.g1 = null;
        handler.removeCallbacks(controller.o1);
        handler.removeCallbacks(controller.n1);
        controller.l1.shutdown();
        PrivilegeManager.e(controller.a).i(controller.k1);
        controller.l.removeCallbacksAndMessages(null);
        DisplayManager displayManager = (DisplayManager) controller.a.getSystemService("display");
        if (displayManager != null) {
            displayManager.unregisterDisplayListener(controller.O);
        }
        OverlayLogoEffectView logoEffectView = controller.y;
        if (logoEffectView != null && (valueAnimator = logoEffectView.t) != null) {
            valueAnimator.removeAllListeners();
            logoEffectView.t.removeAllUpdateListeners();
            logoEffectView.t.cancel();
        }
        ValueAnimator valueAnimator2 = controller.I;
        if (valueAnimator2 != null) {
            valueAnimator2.cancel();
        }
        controller.M(controller.y);
        controller.g0(false);
        controller.M(controller.z);
        controller.M(controller.w);
        controller.M(controller.u);
        controller.a0 = true;
        controller.v();
        controller.M(controller.X);
        controller.X = null;
        controller.n();
        controller.l();
        t00 t00Var = controller.h0;
        if (t00Var != null) {
            t00Var.k = false;
            t00Var.d.i();
            t00Var.g();
        }
        v10 v10Var = controller.i0;
        if (v10Var != null) {
            v10Var.i = false;
            v10Var.e.removeCallbacks(v10Var.p);
            v10Var.e(false);
            u10 u10Var = v10Var.f;
            if (u10Var != null) {
                try {
                    v10Var.b.removeViewImmediate(u10Var);
                } catch (RuntimeException unused2) {
                }
                v10Var.f = null;
            }
        }
        controller.h();
        mk mkVar = controller.l0;
        if (mkVar != null) {
            mkVar.g = false;
            lk lkVar = mkVar.e;
            if (lkVar != null) {
                try {
                    mkVar.b.removeViewImmediate(lkVar);
                } catch (RuntimeException unused3) {
                }
                mkVar.e = null;
            }
        }
        controller.k();
        kc0 kc0Var = controller.q0;
        if (kc0Var != null) {
            kc0Var.a = false;
            kc0Var.c();
        }
        controller.i();
        for (fr frVar : controller.r0) {
            if (frVar != null) {
                frVar.e = false;
                frVar.f();
            }
        }
        hs0 hs0Var = controller.t0;
        if (hs0Var != null) {
            controller.M(hs0Var);
            controller.t0 = null;
            controller.S();
        }
        ml0 ml0Var = controller.u0;
        if (ml0Var != null) {
            controller.M(ml0Var);
            controller.u0 = null;
            controller.S();
        }
        controller.j();
        controller.N();
        HeatMonitor d40Var = controller.w0;
        if (d40Var != null) {
            d40Var.i = true;
            if (d40Var.h) {
                d40Var.h = false;
                try {
                    d40Var.a.unregisterReceiver(d40Var.n);
                } catch (IllegalArgumentException unused4) {
                }
            }
        }
        controller.c0();
        controller.o();
        tt0 tt0Var = controller.C0;
        if (tt0Var != null) {
            controller.M(tt0Var);
            controller.C0 = null;
        }
        controller.s(false);
        controller.y = null;
        controller.z = null;
        controller.m.shutdownNow();
        controller.q1.shutdownNow();
    }
}
