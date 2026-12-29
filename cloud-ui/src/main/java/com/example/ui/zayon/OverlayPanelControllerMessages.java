package com.example.ui.zayon;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowManager;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: Messages. No independent state. */
final class OverlayPanelControllerMessages {
    private OverlayPanelControllerMessages() {}

    static void N(OverlayPanelController controller) {
        ThermalToastView thermalToast = controller.y0;
        if (thermalToast == null) {
            return;
        }
        controller.M(thermalToast);
        controller.y0 = null;
    }

    static void O(OverlayPanelController controller) {
        rt0 rt0Var = controller.B0;
        if (rt0Var == null) {
            return;
        }
        controller.M(rt0Var);
        controller.B0 = null;
    }

    static void V(OverlayPanelController controller) {
        controller.O();
        String strA = st0.a(controller.a, (int) Math.max(1L, Math.round((SystemClock.elapsedRealtime() - controller.G0) / 60000.0d)));
        ok0 ok0Var = new ok0(controller);
        OverlayTheme theme = controller.j;
        rt0 rt0Var = new rt0(theme, strA, ok0Var);
        float f = theme.b;
        int iRound = Math.round((rt0Var.v + 20.0f) * f);
        WindowManager.LayoutParams layoutParamsH = controller.H(iRound, Math.round(78.0f * f), true);
        layoutParamsH.x = Math.round((theme.f - iRound) / 2.0f);
        layoutParamsH.y = 0;
        if (controller.a(rt0Var, layoutParamsH)) {
            controller.B0 = rt0Var;
        }
    }

    static void W(OverlayPanelController controller, String str) {
        View view = controller.C0;
        if (view != null) {
            controller.M(view);
            controller.C0 = null;
        }
        OverlayDnsFailureCallback failureCallback = new OverlayDnsFailureCallback(controller);
        OverlayTheme theme = controller.j;
        tt0 tt0Var = new tt0(theme, str, failureCallback);
        float f = theme.b;
        int iRound = Math.round(tt0Var.l * f);
        int iRound2 = Math.round((tt0Var.m + 14.0f) * f);
        WindowManager.LayoutParams layoutParamsH = controller.H(iRound, iRound2, false);
        layoutParamsH.x = Math.round((theme.f - iRound) / 2.0f);
        layoutParamsH.y = (theme.g - iRound2) - Math.round(f * 2.0f);
        if (controller.a(tt0Var, layoutParamsH)) {
            controller.C0 = tt0Var;
        }
    }

    static void X(OverlayPanelController controller, int i, String str) {
        OverlayToastView toastView = controller.X;
        if (toastView == null) {
            Context context = controller.a;
            OverlayTheme theme = controller.j;
            toastView = new OverlayToastView(context, theme);
            toastView.q = new OverlayToastHideRunnable(controller, toastView, 0);
            try {
                int iCeil = (int) Math.ceil(theme.c * 100.0f);
                WindowManager.LayoutParams layoutParamsH = controller.H(theme.f, iCeil, false);
                layoutParamsH.y = theme.g - iCeil;
                controller.b(toastView, layoutParamsH);
                controller.X = toastView;
            } catch (RuntimeException unused) {
                return;
            }
        }
        toastView.a(i, str);
    }

    static void b0(OverlayPanelController controller) {
        if (controller.J0 && controller.K0 && controller.L0 != null && controller.M0 == null) {
            if (controller.M || !controller.f) {
                controller.J0 = false;
                return;
            }
            if (!controller.L0.booleanValue()) {
                controller.J0 = false;
                controller.S();
                controller.X(3, controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_batt_saver_fail));
                return;
            }
            vc vcVar = new vc(controller.j, new pk0(controller));
            try {
                OverlayTheme theme = controller.j;
                controller.b(vcVar, controller.H(theme.f, theme.g, false));
                controller.M0 = vcVar;
                vcVar.w.start();
            } catch (RuntimeException unused) {
                controller.J0 = false;
                controller.S();
                controller.X(1, controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_batt_saver_on));
            }
        }
    }

    static void o(OverlayPanelController controller) {
        qt0 qt0Var = controller.A0;
        if (qt0Var == null) {
            return;
        }
        controller.M(qt0Var);
        controller.A0 = null;
        controller.S();
    }
}
