package com.example.ui.zayon;

import android.view.WindowManager;

final class OverlayDockPresentation {
    private OverlayDockPresentation() {}

    static void refreshLauncher(OverlayPanelController panel, EdgeDockGuideView g51Var, OverlayTheme panelTheme) {
        if (g51Var != null) {
            g51Var.b();
            WindowManager.LayoutParams layoutParams4 = panel.v;
            layoutParams4.width = panelTheme.f;
            layoutParams4.height = panelTheme.g;
            panel.f0(panel.u, layoutParams4);
        }
        panel.g();
        OverlayLogoEffectView logoEffectView = panel.y;
        if (logoEffectView != null) {
            float f3 = panel.C;
            float f4 = panel.F / 2.0f;
            float f5 = f3 + f4;
            float f6 = f4 + panel.D;
            logoEffectView.q = f5;
            logoEffectView.r = f6;
            logoEffectView.invalidate();
        }
        if (panel.w != null) {
            panel.d(panel.d0());
        }
        OverlayPanelView panelView = panel.z;
        if (panelView != null) {
            panelView.j();
            WindowManager.LayoutParams layoutParams5 = panel.A;
            layoutParams5.width = panelTheme.f;
            layoutParams5.height = panelTheme.g;
            panel.f0(panel.z, layoutParams5);
            panel.z.setPivotX(panelTheme.f / 2.0f);
        }
    }

    static void showGuide(OverlayPanelController panel, boolean z) {
        EdgeDockGuideView g51Var = panel.u;
        if (g51Var == null) {
            return;
        }
        g51Var.animate().cancel();
        EdgeDockGuideView g51Var2 = panel.u;
        if (!z) {
            g51Var2.animate().alpha(0.0f).setDuration(250L).setInterpolator(AnimInterpolators.h).withEndAction(new dk0(panel, 3)).start();
            return;
        }
        hd.d(g51Var2.C);
        g51Var2.B = null;
        g51Var2.A = 0.4f;
        g51Var2.z = 0.4f;
        g51Var2.y = 0.4f;
        g51Var2.invalidate();
        panel.u.setVisibility(0);
        WindowManager.LayoutParams layoutParams = panel.v;
        if (layoutParams.alpha != 0.8f) {
            layoutParams.alpha = 0.8f;
            panel.f0(panel.u, layoutParams);
        }
        panel.u.animate().alpha(1.0f).setDuration(250L).setInterpolator(AnimInterpolators.h).start();
    }

    static void clampLauncher(OverlayPanelController panel) {
        OverlayTheme theme = panel.j;
        float f = theme.f;
        float f2 = theme.e;
        float f3 = theme.g / f2;
        panel.C = Math.max(0.0f, Math.min((f / f2) - panel.F, panel.C));
        float f4 = panel.F;
        panel.D = Math.max((-f4) / 2.0f, Math.min(f3 - f4, panel.D));
    }

    static String guideTarget(OverlayPanelController panel) {
        EdgeDockGuideView g51Var = panel.u;
        if (g51Var == null) {
            return null;
        }
        if (panel.D < g51Var.v.bottom) {
            return "top";
        }
        float f = panel.C;
        if (f < g51Var.w.right) {
            return "left";
        }
        if (f + panel.F > g51Var.x.left) {
            return "right";
        }
        return null;
    }
}
