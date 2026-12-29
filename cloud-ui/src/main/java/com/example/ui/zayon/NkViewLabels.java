package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;

/** Localised labels, typography and stateful drawing resources. */
public abstract class NkViewLabels extends NkViewPalette {
    public final Paint A;
    public final Paint B;
    public final Paint C;
    public final Paint D;
    public final Paint E;
    public final Paint F;
    public final Paint G;
    public final Paint H;
    public final String I;
    public final String J;
    public final String K;
    public final String L;
    public final String M;
    public final String N;
    public final String O;
    public final String P;
    public final String Q;
    public final String R;
    public final String S;
    public final String T;
    public final String U;
    public final float V;
    public final float W;
    public final int[] a0;
    public final Paint z;
    public final Paint v;

    NkViewLabels(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var, okVar, nk0Var);
        float f = this.h;
        Context context = ck0Var.a;
        Typeface typeface = ck0Var.m;
        this.z = OverlayTheme.l(typeface, 20.0f, 0.02f, this.o0, f);
        Typeface typeface2 = ck0Var.j;
        this.A = OverlayTheme.l(typeface2, 11.0f, 0.2f, this.nkTextDim, f);
        Typeface typeface3 = ck0Var.n;
        this.B = OverlayTheme.l(typeface3, 11.0f, 0.0f, this.nkTextSoft, f);
        this.C = OverlayTheme.l(typeface2, 10.0f, 0.2f, this.q0, f);
        this.D = OverlayTheme.l(typeface3, 11.0f, 0.0f, this.nkTextSoft, f);
        this.E = OverlayTheme.l(typeface, 13.0f, 0.2f, this.nkTextColor, f);
        Paint paintL = OverlayTheme.l(ck0Var.l, 13.0f, 0.0f, this.b0, f);
        this.F = paintL;
        Paint paintL2 = OverlayTheme.l(typeface, 13.0f, 0.0f, this.q0, f);
        this.G = paintL2;
        this.H = OverlayTheme.l(ck0Var.o, 15.0f, 0.04f, this.o0, f);
        this.I = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_title);
        this.J = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_zoom);
        this.K = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_size);
        this.L = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_alpha);
        this.M = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_neon);
        this.N = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_rot);
        this.O = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_off);
        this.P = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_custom);
        String string = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_back);
        this.Q = string;
        String string2 = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_ok);
        this.R = string2;
        this.S = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_preview);
        this.T = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_hex);
        this.U = context.getString(com.example.guarly.cloud.resources.R.string.hd_cx_bright);
        this.V = (paintL.measureText(string) / f) + 40.0f + 18.0f;
        this.W = (paintL2.measureText(string2) / f) + 42.0f + 20.0f;
        this.a0 = new int[7];
        for (int i = 0; i < 7; i++) {
            this.a0[i] = Color.HSVToColor(new float[]{(i % 6) * 60.0f, 1.0f, 1.0f});
        }
        SweepGradient sweepGradient = new SweepGradient(0.0f, 0.0f, this.a0, (float[]) null);
        Matrix matrix = new Matrix();
        matrix.setRotate(-90.0f);
        sweepGradient.setLocalMatrix(matrix);
        this.r.setShader(sweepGradient);
        this.v = OverlayTheme.g() ? OverlayTheme.f(f(com.example.guarly.cloud.resources.R.color.zy_black_40), this.h * 6.0f) : null;
        ok okVar2 = this.i;
        float f2 = okVar2.b ? 30.0f : 4.0f;
        this.F0 = f2;
        this.E0 = f2;
        if (okVar2.d == ok.o) {
            this.P0 = g();
        }
        setAlpha(0.0f);
        animate().alpha(1.0f).setDuration(120L).setInterpolator(AnimInterpolators.h).start();
    }

    @Override // android.view.View
    public final void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        float fB = b(0.0f);
        float fB2 = b(520.0f);
        Shader.TileMode tileMode = Shader.TileMode.CLAMP;
        this.B0 = new LinearGradient(0.0f, fB, 0.0f, fB2, this.s0, this.t0, tileMode);
        this.C0 = new LinearGradient(0.0f, b(59.0f), 0.0f, b(445.0f), this.u0, this.n0, tileMode);
        float fA = a(250.0f);
        float fB3 = b(229.0f);
        float fMax = Math.max(1.0f, this.h * 104.0f);
        SweepGradient sweepGradient = new SweepGradient(fA, fB3, this.a0, (float[]) null);
        Matrix matrix = new Matrix();
        matrix.setRotate(-90.0f, fA, fB3);
        sweepGradient.setLocalMatrix(matrix);
        this.s.setShader(sweepGradient);
        int i5 = this.y0;
        this.t.setShader(new RadialGradient(fA, fB3, fMax, i5, OverlayTheme.b(i5, 0.0f), tileMode));
        this.D0 = 0;
        this.u.setShader(null);
    }

    public final void v(Canvas canvas, float f, float f2) {
        NkDrawFinish.drawMarker(this, canvas, f, f2);
    }
}
