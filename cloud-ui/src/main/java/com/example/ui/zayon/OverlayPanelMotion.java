package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

final class OverlayPanelMotion {
    static void closeSensitivity(OverlayPanelView panel) {
        if (panel.O != 2 || panel.N == null) {
            return;
        }
        panel.N.cancelSavedClose();
        panel.N.cancelGesture();
        panel.O = 3;
        panel.L.setVisibility(0);
        panel.k(900L, new OverlayPanelAnimator(panel, 1), new OverlayPanelStateRunnable(panel, 1));
    }

    static void transformContent(OverlayPanelView panel, float f, float f2) {
        RenderEffect renderEffectCreateBlurEffect;
        FrameLayout frameLayout = panel.L;
        frameLayout.setAlpha(f);
        OverlayTheme ck0Var = panel.s;
        frameLayout.setTranslationY(ck0Var.c * (-8.0f) * f2);
        float f3 = 1.0f - (0.015f * f2);
        frameLayout.setScaleX(f3);
        frameLayout.setScaleY(f3);
        if (Build.VERSION.SDK_INT >= 31) {
            float f4 = ck0Var.c * 4.0f * f2;
            if (f4 < 0.5f) {
                renderEffectCreateBlurEffect = null;
            } else {
                float fS = td1.s(f4);
                float fS2 = td1.s(f4);
                renderEffectCreateBlurEffect = RenderEffect.createBlurEffect(fS, fS2, Shader.TileMode.DECAL);
            }
            frameLayout.setRenderEffect(renderEffectCreateBlurEffect);
        }
    }

    static void openSensitivity(OverlayPanelView panel, TouchSensitivityState jl0Var) {
        OverlayPanelView dm0Var;
        TouchSensitivityState jl0VarA;
        if (panel.O != 0) {
            return;
        }
        TouchSensitivityPanelView fm0Var = panel.N;
        int i = 0;
        OverlayPanelController dl0Var = panel.t;
        if (fm0Var == null) {
            OverlayControlConfig fl0VarB = dl0Var.k.b(2);
            OverlayTheme ck0Var = dl0Var.j;
            float f = ck0Var.f;
            float f2 = ck0Var.b;
            float f3 = ck0Var.g / f2;
            dm0Var = panel;
            TouchSensitivityPanelView fm0Var2 = new TouchSensitivityPanelView(dm0Var, panel.M, new float[]{fr.b(ck0Var, fl0VarB) / (f / f2), fr.c(ck0Var, fl0VarB) / f3, (fl0VarB.d / 2.0f) / f3}, false, new w20(9, panel));
            dm0Var.N = fm0Var2;
            fm0Var2.o();
            dm0Var.addView(dm0Var.N, new FrameLayout.LayoutParams(-1, -1));
        } else {
            dm0Var = panel;
        }
        TouchSensitivityPanelView fm0Var3 = dm0Var.N;
        if (jl0Var != null) {
            fm0Var3.getClass();
            jl0VarA = jl0Var.a();
        } else {
            jl0VarA = fm0Var3.m.a();
        }
        fm0Var3.cancelSavedClose();
        fm0Var3.refreshAccessOnOpen();
        fm0Var3.refreshPreview();
        fm0Var3.n = jl0VarA;
        fm0Var3.o = false;
        fm0Var3.F.b(0.0f);
        fm0Var3.cancelGesture();
        fm0Var3.x.b(fm0Var3.n.a ? 1.0f : 0.0f);
        fm0Var3.y.b(fm0Var3.n.a ? 1.0f : 0.0f);
        fm0Var3.z.b(fm0Var3.n.b ? 1.0f : 0.0f);
        fm0Var3.A.b(fm0Var3.n.b ? 1.0f : 0.0f);
        fm0Var3.E.b(fm0Var3.n.a ? 1.0f : 0.35f);
        fm0Var3.B.b(TouchSensitivityPanelView.q1[fm0Var3.n.c]);
        fm0Var3.C.b(TouchSensitivityPanelView.r1[fm0Var3.n.c]);
        fm0Var3.D.b(fm0Var3.n.c == 3 ? 1.0f : 0.0f);
        int i2 = 0;
        while (true) {
            FloatValueTween[] xkVarArr = fm0Var3.G;
            if (i2 >= xkVarArr.length) {
                break;
            }
            xkVarArr[i2].b(fm0Var3.n.c == i2 ? 1.0f : 0.0f);
            i2++;
        }
        dm0Var.N.setVisibility(0);
        dl0Var.C();
        if (jl0Var == null) {
            dm0Var.O = 1;
            dm0Var.k(950L, new OverlayPanelAnimator(dm0Var, 0), new OverlayPanelStateRunnable(dm0Var, i));
            return;
        }
        dm0Var.g(0.0f, 1.0f);
        TouchSensitivityPanelView fm0Var4 = dm0Var.N;
        fm0Var4.r = 1.0f;
        fm0Var4.s = 1.0f;
        fm0Var4.t = 1.0f;
        fm0Var4.u = 1.0f;
        fm0Var4.v = 1.0f;
        fm0Var4.w = 0.0f;
        fm0Var4.invalidate();
        dm0Var.O = 2;
        dm0Var.L.setVisibility(4);
    }

    static void animate(OverlayPanelView panel, long j, OverlayPanelAnimator am0Var, Runnable runnable) {
        ValueAnimator valueAnimator = panel.P;
        if (valueAnimator != null) {
            valueAnimator.cancel();
        }
        ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, j);
        panel.P = valueAnimatorOfFloat;
        valueAnimatorOfFloat.setDuration(j);
        panel.P.setInterpolator(new LinearInterpolator());
        panel.P.addUpdateListener(new OverlayAnimationUpdate(18, am0Var));
        panel.P.addListener(new OverlayPanelAnimatorListener(j, am0Var, runnable));
        panel.P.start();
    }
}
