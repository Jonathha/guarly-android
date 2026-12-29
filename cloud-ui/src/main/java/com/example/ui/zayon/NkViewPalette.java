package com.example.ui.zayon;

import android.graphics.Path;

/** Theme colors and shared geometry of panel shapes. */
public abstract class NkViewPalette extends NkViewState {
    public final int A0;
    public final int b0;
    public final int c0;
    public final int d0;
    public final int e0;
    public final int f0;
    public final int g0;
    public final int h0;
    public final int i0;
    public final int j0;
    public final int k0;
    public final int l0;
    public final int m0;
    public final int n0;
    public final int o0;
    public final int p0;
    public final int q0;
    public final int r0;
    public final int s0;
    public final int t0;
    public final int u0;
    public final int v0;
    public final int w0;
    public final int x0;
    public final int y0;
    public final int z0;

    final int nkTextColor;
    final int nkTextSoft;
    final int nkTextDim;

    NkViewPalette(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var, okVar, nk0Var);
        int iF = f(com.example.guarly.cloud.resources.R.color.zy_accent);
        this.b0 = iF;
        this.c0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_08);
        this.d0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_14);
        this.e0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_16);
        this.f0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_25);
        this.g0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_30);
        this.h0 = f(com.example.guarly.cloud.resources.R.color.zy_accent_50);
        this.i0 = f(com.example.guarly.cloud.resources.R.color.zy_white_06);
        this.j0 = f(com.example.guarly.cloud.resources.R.color.zy_white_10);
        this.k0 = f(com.example.guarly.cloud.resources.R.color.zy_white_12);
        this.l0 = f(com.example.guarly.cloud.resources.R.color.zy_white_14);
        this.m0 = f(com.example.guarly.cloud.resources.R.color.zy_white_20);
        this.n0 = f(com.example.guarly.cloud.resources.R.color.zy_ov_hex);
        int iF2 = f(com.example.guarly.cloud.resources.R.color.zy_text_hi);
        this.o0 = iF2;
        this.nkTextColor = f(com.example.guarly.cloud.resources.R.color.zy_text);
        this.p0 = f(com.example.guarly.cloud.resources.R.color.zy_text_mute);
        this.nkTextSoft = f(
                com.example.guarly.cloud.resources.R.color.zy_text_soft);
        this.nkTextDim = f(com.example.guarly.cloud.resources.R.color.zy_text_dim);
        int iF6 = f(com.example.guarly.cloud.resources.R.color.zy_on_accent);
        this.q0 = iF6;
        this.r0 = f(com.example.guarly.cloud.resources.R.color.zy_cx_rail);
        this.s0 = f(com.example.guarly.cloud.resources.R.color.zy_mon_panel_0);
        this.t0 = f(com.example.guarly.cloud.resources.R.color.zy_mon_panel_1);
        this.u0 = f(com.example.guarly.cloud.resources.R.color.zy_cx_picker_top);
        this.v0 = f(com.example.guarly.cloud.resources.R.color.zy_cx_zoom_bg);
        this.w0 = f(com.example.guarly.cloud.resources.R.color.zy_cx_col_gap);
        this.x0 = f(com.example.guarly.cloud.resources.R.color.zy_white_14);
        this.y0 = f(com.example.guarly.cloud.resources.R.color.zy_white);
        this.z0 = f(com.example.guarly.cloud.resources.R.color.zy_black);
        this.A0 = f(com.example.guarly.cloud.resources.R.color.zy_black_35);
    }

    public final float a(float f) {
        return (f * this.h) + y();
    }

    public final float b(float f) {
        return (f * this.h) + z();
    }

    public final float s() {
        int i = qk.i;
        return Math.max(
                0.0f,
                (((((i - 1) * 8.0f) + ((i * 72.0f) + 14.0f)) + 14.0f)
                        - 520.0f) * this.h);
    }

    public final void d(Path path, float f, float f2, float f3,
            float f4, float f5) {
        path.reset();
        path.moveTo(a(f + f5), b(f2));
        float f6 = f3 + f;
        path.lineTo(a(f6), b(f2));
        float f7 = f4 + f2;
        path.lineTo(a(f6), b(f7 - f5));
        path.lineTo(a(f6 - f5), b(f7));
        path.lineTo(a(f), b(f7));
        path.lineTo(a(f), b(f2 + f5));
        path.close();
    }

    public final void r(Path path, float... fArr) {
        path.reset();
        path.moveTo(a(fArr[0]), b(fArr[1]));
        for (int i = 2; i < fArr.length; i += 2) {
            path.lineTo(a(fArr[i]), b(fArr[i + 1]));
        }
    }

    public final void t(Path path, float f, float f2, float f3, float f4) {
        path.reset();
        path.moveTo(a(f + 8.0f), b(f2));
        float f5 = f3 + f;
        path.lineTo(a(f5), b(f2));
        float f6 = f2 + f4;
        path.lineTo(a(f5 - 8.0f), b(f6));
        path.lineTo(a(f), b(f6));
        path.close();
    }
}
