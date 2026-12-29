package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

/** Shared view state, basic coordinates and scroll bounds. */
public abstract class NkViewState extends View {
    public LinearGradient B0;
    public LinearGradient C0;
    public int D0;
    public float E0;
    public float F0;
    public long G0;
    public boolean H0;
    public final float[] I0;
    public float J0;
    public float K0;
    public float L0;
    public final OverScroller M0;
    public final OverScroller N0;
    public float O0;
    public float P0;
    public final int Q0;
    public VelocityTracker R0;
    public int S0;
    public int T0;
    public float U0;
    public float V0;
    public float W0;
    public boolean X0;
    public boolean Y0;
    public final OverlayTickTask Z0;
    public final float h;
    public final ok i;
    public final nk0 j;
    public final qk k;
    public Bitmap l;
    public final Paint m;
    public final Paint n;
    public final Paint o;
    public final Paint p;
    public final Paint q;
    public final Paint r;
    public final Paint s;
    public final Paint t;
    public final Paint u;
    public final Path w;
    public final RectF x;
    public final Rect y;

    NkViewState(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var.a);
        this.k = new qk();
        this.m = new Paint(1);
        Paint paint = new Paint(1);
        this.n = paint;
        this.o = new Paint(1);
        Paint paint2 = new Paint(1);
        this.p = paint2;
        Paint paint3 = new Paint(3);
        this.q = paint3;
        this.r = new Paint(1);
        this.s = new Paint(1);
        this.t = new Paint(1);
        this.u = new Paint(1);
        this.w = new Path();
        this.x = new RectF();
        this.y = new Rect();
        this.G0 = -1L;
        this.I0 = new float[3];
        this.L0 = 1.0f;
        this.S0 = 0;
        this.T0 = -1;
        this.Z0 = new OverlayTickTask(5, this);
        float f = ck0Var.e;
        this.h = f;
        this.i = okVar;
        this.j = nk0Var;
        paint.setStyle(Paint.Style.STROKE);
        paint2.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        ColorMatrix colorMatrix = new ColorMatrix();
        colorMatrix.setScale(0.8f, 0.8f, 0.8f, 1.0f);
        paint3.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
        Context context = ck0Var.a;
        this.M0 = new OverScroller(context);
        this.N0 = new OverScroller(context);
        this.Q0 = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    public final int f(int i) {
        return HueShiftContextWrapper.a(getContext(), i);
    }

    public final float g() {
        return Math.max(
                0.0f, (((((h() - 1) * 12.0f) + ((h() * 38.0f) + 8.0f))
                        + 8.0f) - 427.0f) * this.h);
    }

    public final int h() {
        return ok.o + (this.i.l ? 1 : 0) + 1;
    }

    public final float y() {
        return getWidth() - (this.h * 600.0f);
    }

    public final float z() {
        return (getHeight() / 2.0f) - (this.h * 260.0f);
    }
}
