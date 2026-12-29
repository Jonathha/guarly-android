package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.widget.FrameLayout;

final class OverlayPanelPaint {
    static void refresh(OverlayPanelView panel) {
        TouchSensitivityPanelView fm0Var = panel.N;
        if (fm0Var != null) {
            fm0Var.o();
        }
        float fA = panel.a(640.0f);
        FrameLayout frameLayout = panel.L;
        frameLayout.setPivotX(fA);
        frameLayout.setPivotY(panel.b(288.0f));
        panel.o();
        refreshHud(panel);
        refreshCatalog(panel);
        refreshControls(panel);
        panel.f();
    }

    static void refreshHud(OverlayPanelView panel) {
        OverlayHudFrameView jm0Var = panel.E;
        OverlayTheme ck0Var = jm0Var.i;
        float f = ck0Var.c;
        jm0Var.p = OverlayTheme.l(ck0Var.o, 15.0f, 0.22f, ck0Var.r, f);
        Typeface typeface = ck0Var.j;
        int i = ck0Var.q;
        jm0Var.q = OverlayTheme.l(typeface, 12.0f, 0.16f, ck0Var.u, f);
        jm0Var.r = OverlayTheme.l(ck0Var.p, 17.0f, 0.0f, ck0Var.r, f);
        Paint paintF = OverlayTheme.f(i, f * 4.0f);
        Paint paint = jm0Var.l;
        paint.setMaskFilter(paintF.getMaskFilter());
        paint.setColor(i);
        jm0Var.s = -1.0f;

        OverlayFpsGaugeView em0Var = panel.F;
        OverlayTheme ck0Var2 = em0Var.i;
        OverlayPanelView dm0Var = em0Var.h;
        float f2 = ck0Var2.c;
        em0Var.s = OverlayTheme.l(ck0Var2.j, 11.0f, 0.3f, ck0Var2.u, f2);
        Typeface typeface2 = ck0Var2.p;
        int i2 = ck0Var2.t;
        em0Var.t = OverlayTheme.l(typeface2, 42.0f, 0.0f, i2, f2);
        em0Var.u = OverlayTheme.l(ck0Var2.n, 10.0f, 0.18f, ck0Var2.v, f2);
        Paint paint2 = em0Var.q;
        paint2.set(em0Var.t);
        paint2.setMaskFilter(OverlayTheme.f(0, 18.0f * f2).getMaskFilter());
        paint2.setColor(OverlayTheme.a(ck0Var2.q, 0.6f));
        em0Var.k.setMaskFilter(OverlayTheme.f(0, 6.0f * f2).getMaskFilter());
        em0Var.m.setMaskFilter(OverlayTheme.f(0, f2 * 12.0f).getMaskFilter());
        Paint paint3 = em0Var.n;
        paint3.setMaskFilter(OverlayTheme.f(0, f2 * 4.0f).getMaskFilter());
        paint3.setColor(i2);
        Paint paint4 = em0Var.o;
        float fA2 = dm0Var.a(640.0f);
        float fB = dm0Var.b(127.0f);
        double dSqrt = Math.sqrt(2.0d);
        int i3 = ck0Var2.i0;
        paint4.setShader(new RadialGradient(fA2, fB, (float) (dSqrt * ((double) (f2 * 45.0f))), new int[]{i3, 16777215 & i3}, new float[]{0.0f, 0.7f}, Shader.TileMode.CLAMP));
        em0Var.y = null;
        em0Var.x = null;
        em0Var.D = null;
        em0Var.invalidate();
    }

    static void refreshCatalog(OverlayPanelView panel) {
        OverlayFeatureSlotsView hm0Var = panel.G;
        OverlayTheme ck0Var3 = hm0Var.i;
        hm0Var.t = OverlayTheme.l(ck0Var3.l, 15.0f, 0.0f, ck0Var3.w, ck0Var3.c);
        OverlayTheme ck0Var4 = hm0Var.i;
        Context context = ck0Var4.a;
        iu[] iuVarArr = OverlayFeatureCatalog.c;
        String[] strArr = new String[iuVarArr.length];
        for (int i4 = 0; i4 < iuVarArr.length; i4++) {
            strArr[i4] = context.getString(iuVarArr[i4].b);
        }
        hm0Var.v = strArr;
        hm0Var.w = ck0Var4.a.getString(com.example.guarly.cloud.resources.R.string.ft_empty);
        Paint paint5 = hm0Var.p;
        paint5.setMaskFilter(OverlayTheme.f(0, ck0Var4.c * 10.0f).getMaskFilter());
        paint5.setColor(ck0Var4.G);
        hm0Var.invalidate();
        OverlayFeatureCatalogView zl0Var = panel.H;
        OverlayTheme ck0Var5 = zl0Var.i;
        float f3 = ck0Var5.c;
        zl0Var.q = OverlayTheme.l(ck0Var5.o, 13.0f, 0.3f, ck0Var5.q, f3);
        zl0Var.r = OverlayTheme.l(ck0Var5.o, 13.0f, 0.2f, ck0Var5.r, f3);
        zl0Var.s = new TextPaint(OverlayTheme.l(ck0Var5.l, 12.0f, 0.0f, ck0Var5.C, f3));
        Context context2 = ck0Var5.a;
        iu[] iuVarArr2 = OverlayFeatureCatalog.c;
        String[] strArr2 = new String[iuVarArr2.length];
        for (int i5 = 0; i5 < iuVarArr2.length; i5++) {
            strArr2[i5] = context2.getString(iuVarArr2[i5].b);
        }
        zl0Var.t = strArr2;
        zl0Var.invalidate();
    }

    static void refreshControls(OverlayPanelView panel) {
        OverlaySlidersView gm0Var = panel.I;
        OverlayTheme ck0Var6 = gm0Var.i;
        float f4 = ck0Var6.c;
        gm0Var.p = OverlayTheme.l(ck0Var6.n, 14.0f, 0.0f, ck0Var6.u, f4);
        Paint paint6 = gm0Var.l;
        paint6.setMaskFilter(OverlayTheme.f(0, 10.0f * f4).getMaskFilter());
        OverlayTheme ck0Var7 = gm0Var.i;
        paint6.setColor(ck0Var7.s0);
        Paint paint7 = gm0Var.m;
        paint7.setMaskFilter(OverlayTheme.f(0, f4 * 12.0f).getMaskFilter());
        paint7.setColor(ck0Var7.q);
        gm0Var.invalidate();
        OverlayControlsView yl0Var = panel.J;
        Paint paint8 = yl0Var.l;
        OverlayTheme ck0Var8 = yl0Var.i;
        paint8.setMaskFilter(OverlayTheme.f(0, ck0Var8.c * 14.0f).getMaskFilter());
        paint8.setColor(ck0Var8.q0);
        yl0Var.invalidate();
        OverlayToastView im0Var = panel.K;
        OverlayTheme ck0Var9 = im0Var.h;
        im0Var.m = OverlayTheme.l(ck0Var9.l, 15.0f, 0.0f, ck0Var9.r, ck0Var9.c);
        im0Var.invalidate();
    }
}
