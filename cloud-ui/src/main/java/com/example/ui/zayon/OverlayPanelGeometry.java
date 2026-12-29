package com.example.ui.zayon;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

final class OverlayPanelGeometry {
    static float scaleX(OverlayPanelView panel, float f) {
        OverlayTheme ck0Var = panel.s;
        return (f * ck0Var.c) + ck0Var.d;
    }

    static void attach(OverlayPanelView panel) {
        panel.L.setClipChildren(false);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(-1, -1);
        panel.L.addView(panel.E, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.F, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.G, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.H, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.I, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.J, new FrameLayout.LayoutParams(layoutParams));
        panel.L.addView(panel.K, new FrameLayout.LayoutParams(layoutParams));
        panel.addView(panel.L, new FrameLayout.LayoutParams(layoutParams));
        View[] viewArr = {panel.E, panel.F, panel.G, panel.I};
        for (int i = 0; i < 4; i++) {
            viewArr[i].setLayerType(2, null);
        }
        panel.o();
    }

    static boolean containsHud(OverlayPanelView panel, float f, float f2, float[] fArr, float f3) {
        boolean z = false;
        int i = 15;
        int i2 = 0;
        while (i2 < 16) {
            float[] fArr2 = OverlayPanelView.i0;
            float fA = panel.a(fArr2[i2] + 60.0f);
            float[] fArr3 = OverlayPanelView.j0;
            float fB = panel.b((i2 < 8 ? fArr3[i2] : fArr[i2 - 8] + f3) + 10.0f);
            float fA2 = panel.a(fArr2[i] + 60.0f);
            float fB2 = panel.b((i < 8 ? fArr3[i] : fArr[i - 8] + f3) + 10.0f);
            if ((fB > f2) != (fB2 > f2)) {
                if (f < (((f2 - fB) * (fA2 - fA)) / (fB2 - fB)) + fA) {
                    z = !z;
                }
            }
            i = i2;
            i2++;
        }
        return z;
    }

    static boolean containsMain(OverlayPanelView panel, float f, float f2) {
        if (panel.d(f, f2, OverlayPanelView.k0, panel.x * 240.0f)) {
            return true;
        }
        OverlayControlsView yl0Var = panel.J;
        if (yl0Var.a(f, f2) || yl0Var.b(f, f2)) {
            return true;
        }
        if (panel.x >= 0.5f) {
            return false;
        }
        OverlaySlidersView gm0Var = panel.I;
        OverlayPanelView dm0Var = gm0Var.h;
        float fB = dm0Var.b((dm0Var.x * 240.0f) + 278.0f);
        float fB2 = dm0Var.b((gm0Var.h.x * 240.0f) + 278.0f + 34.0f);
        if (f2 < fB || f2 > fB2) {
            return false;
        }
        if (f < dm0Var.a(92.0f) || f > dm0Var.a(534.0f)) {
            return f >= dm0Var.a(746.0f) && f <= dm0Var.a(1188.0f);
        }
        return true;
    }

    static void resize(OverlayPanelView panel) {
        int iCeil = (int) Math.ceil(panel.b(222.0f));
        View[] viewArr = {panel.F, panel.G};
        for (int i = 0; i < 2; i++) {
            View view = viewArr[i];
            ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
            if (layoutParams.height != iCeil) {
                layoutParams.height = iCeil;
                view.requestLayout();
            }
        }
    }

    static void beginMainGesture(OverlayPanelView panel, float x3, float y3) {
        panel.S = OverlayPanelGestures.IDLE;
        panel.T = -1;
        if (panel.J.a(x3, y3)) {
            panel.S = OverlayPanelGestures.CLOSE_BUTTON;
            panel.J.c(true);
            return;
        }
        if (panel.J.b(x3, y3)) {
            panel.S = OverlayPanelGestures.EDIT_BUTTON;
            return;
        }
        if (panel.x < 0.5f && panel.I.d(x3, y3, 160.0f)) {
            panel.S = OverlayPanelGestures.LEFT_SLIDER;
            panel.I.a(x3);
            return;
        }
        if (panel.x < 0.5f && panel.I.d(x3, y3, 820.0f)) {
            panel.S = OverlayPanelGestures.RIGHT_SLIDER;
            panel.I.b(x3);
            return;
        }
        int iB = panel.G.b(x3, y3);
        panel.T = iB;
        if (iB >= 0) {
            panel.S = OverlayPanelGestures.SLOT;
            return;
        }
        if (panel.y >= 0) {
            int iA = panel.H.a(x3, y3);
            panel.T = iA;
            if (iA >= 0) {
                panel.S = OverlayPanelGestures.CATALOG;
                return;
            }
        }
        if (!panel.h(x3, y3)) {
            panel.S = OverlayPanelGestures.OUTSIDE;
        }
    }
}
