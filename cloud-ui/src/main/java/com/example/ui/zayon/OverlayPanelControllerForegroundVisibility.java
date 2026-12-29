package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.WindowManager;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: ForegroundVisibility. No independent state. */
final class OverlayPanelControllerForegroundVisibility {
    private OverlayPanelControllerForegroundVisibility() {}

    static void apply(OverlayPanelController controller, boolean z) {
        if (!z) {
            controller.l.removeCallbacks(controller.g0);
            controller.a0 = true;
            controller.v();
            controller.n();
            controller.l();
            controller.h();
            controller.m();
            controller.k();
            controller.i();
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
            controller.o();
            tt0 tt0Var = controller.C0;
            if (tt0Var != null) {
                controller.M(tt0Var);
                controller.C0 = null;
            }
            if (controller.B0 != null) {
                controller.O();
                controller.F0 = true;
            }
            controller.l.removeCallbacks(controller.I0);
            controller.t(false);
            controller.s(false);
        } else if (controller.F0) {
            controller.l.postDelayed(controller.I0, 600L);
        }
        controller.queueForegroundEffects(z);
        controller.l.removeCallbacks(controller.n1);
        if (!z) {
            controller.l.postDelayed(controller.n1, 3000L);
        }
        if (z) {
            if (controller.e) {
                controller.f();
                controller.L();
                controller.w.setVisibility(0);
                OverlayPanelController.R(controller.x, true);
                controller.d(controller.d0());
                return;
            }
            // The first game confirmation starts the existing introduction;
            // never show the introduction over an unrelated app while waiting.
            if (controller.y == null) controller.I();
            return;
        }
        controller.h = System.currentTimeMillis();
        OverlayLogoEffectView logoEffectView = controller.y;
        if (logoEffectView != null) {
            ValueAnimator valueAnimator = logoEffectView.t;
            if (valueAnimator != null) {
                valueAnimator.removeAllListeners();
                logoEffectView.t.removeAllUpdateListeners();
                logoEffectView.t.cancel();
            }
            controller.M(controller.y);
            controller.y = null;
            controller.e = true;
        }
        if (controller.z != null) {
            controller.l.removeCallbacks(controller.z1);
            controller.g0(false);
            controller.M(controller.z);
            controller.z = null;
            controller.B = false;
        }
        controller.U = false;
        EdgeDockGuideView g51Var = controller.u;
        if (g51Var != null) {
            g51Var.animate().cancel();
            controller.u.setAlpha(0.0f);
            controller.u.setVisibility(4);
            WindowManager.LayoutParams layoutParams = controller.v;
            layoutParams.alpha = 0.0f;
            controller.f0(controller.u, layoutParams);
        }
        ValueAnimator valueAnimator2 = controller.I;
        if (valueAnimator2 != null) {
            valueAnimator2.cancel();
        }
        controller.w.setVisibility(4);
        OverlayPanelController.R(controller.x, false);
        controller.d(controller.d0());
    }
}
