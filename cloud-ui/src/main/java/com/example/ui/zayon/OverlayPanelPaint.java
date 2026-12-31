package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Paint;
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
        panel.E.refreshFramePaint();

        panel.F.refreshGaugePaint();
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
