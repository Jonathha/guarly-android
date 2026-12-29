package com.example.ui.zayon;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;

/** Extracted controller operations: LifecycleStart. No independent state. */
final class OverlayPanelControllerLifecycleStart {
    private OverlayPanelControllerLifecycleStart() {}

    static void start(OverlayPanelController controller, java.util.function.Consumer<View> attached) {
        controller.network.setOwnerCheck(controller::ownsPanelGeneration);
        controller.network.setAccessCheck(controller::hasForegroundEffectAccess);
        if (controller.b != null) {
            // A replaced owner can have left device-global effects active.
            // Clear these promptly while the new target is still unconfirmed.
            // Do not undo a graphics profile prepared just before launch.
            new Thread(new lk0(controller, false, 3), "guarly-panel-start-restore").start();
            // The original foreground preflight expires after 3s. A separate
            // worker also restores graphics if the usage query stalls and no
            // game foreground proof arrives by that same deadline.
            controller.l.postDelayed(() -> {
                if (controller.shouldRunForegroundEffects(false)) {
                    new Thread(new lk0(controller, false, 0), "guarly-panel-unconfirmed").start();
                }
            }, 3000L);
        }
        fr[] frVarArr = controller.r0;
        Handler handler = controller.l;
        controller.z();
        OverlayTheme ck0Var = controller.j;
        WindowManager windowManager = controller.i;
        String str = controller.b;
        controller.h0 = new t00(ck0Var, windowManager, str);
        controller.i0 = new v10(ck0Var, windowManager, str);
        Context context = controller.a;
        ok okVar = new ok(context);
        controller.k0 = okVar;
        controller.l0 = new mk(ck0Var, windowManager, okVar);
        gp3 gp3Var = controller.k;
        controller.q0 = new kc0(ck0Var, windowManager, gp3Var.J(), gp3Var.I());
        for (int i6 = 0; i6 < frVarArr.length; i6++) {
            OverlayControlConfig fl0VarB = gp3Var.b(i6);
            frVarArr[i6] = new fr(ck0Var, windowManager, controller.Z(fl0VarB));
            controller.J(fl0VarB);
        }
        controller.w0 = new HeatMonitor(controller.a, controller.m, handler, gp3Var.r(), controller.z0);
        controller.L();
        EdgeDockGuideView g51Var = new EdgeDockGuideView(ck0Var);
        controller.u = g51Var;
        g51Var.b();
        controller.u.setAlpha(0.0f);
        controller.u.setVisibility(4);
        WindowManager.LayoutParams layoutParamsH = controller.H(ck0Var.f, ck0Var.g, false);
        controller.v = layoutParamsH;
        layoutParamsH.alpha = 0.0f;
        controller.a(controller.u, layoutParamsH);
        if (Build.VERSION.SDK_INT == 28) {
            controller.u.post(new dk0(controller, 1));
        }
        ec ecVar = new ec(ck0Var);
        controller.w = ecVar;
        ecVar.setVisibility(4);
        controller.x = controller.H(1, 1, false);
        controller.g();
        controller.d(controller.d0());
        controller.b(controller.w, controller.x);
        attached.accept(controller.w);
        controller.w.setOnTouchListener(new MergedTouchListener(2, controller));
        if (str == null) {
            controller.I();
            controller.m.execute(new dk0(controller, 12));
        } else {
            handler.post(new al0(controller, System.currentTimeMillis() + 3000, 0));
            // No target foreground proof yet; keep every panel window hidden.
            controller.P();
            handler.postDelayed(controller.n1, 3000L);
        }
        handler.postDelayed(controller.N, 25000L);
        DisplayManager displayManager = (DisplayManager) context.getSystemService("display");
        if (displayManager != null) {
            displayManager.registerDisplayListener(controller.O, handler);
        }
    }

    static void configurationChanged(OverlayPanelController controller, android.content.res.Configuration configuration) {
        com.example.cloud.ui.CloudUiResourceContext.refresh(controller.a, configuration);
        controller.f();
    }
}
