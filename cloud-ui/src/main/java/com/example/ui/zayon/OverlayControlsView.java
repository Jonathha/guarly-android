package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.Interpolator;

public final class OverlayControlsView extends View {
    interface VisualValues {
        float expansion();
        boolean editing();
    }
    private final VisualValues values;
    private final Interpolator closeMotion;
    private final Interpolator pulseMotion;
    public final OverlayTheme i;
    public final Paint j;
    public final Paint k;
    public final Paint l;
    public final Paint m;
    public final Path n;
    public float o;
    public ValueAnimator p;
    public long q;
    public long r;
    public boolean s;

    OverlayControlsView(OverlayTheme theme, VisualValues values,
                        Interpolator closeMotion, Interpolator pulseMotion) {
        super(theme.a);
        this.j = new Paint(1);
        Paint paint = new Paint(1);
        this.k = paint;
        this.l = new Paint(1);
        this.m = new Paint(1);
        this.n = new Path();
        this.q = SystemClock.uptimeMillis();
        this.r = -1L;
        this.values = java.util.Objects.requireNonNull(values);
        this.closeMotion = java.util.Objects.requireNonNull(closeMotion);
        this.pulseMotion = java.util.Objects.requireNonNull(pulseMotion);
        this.i = theme;
        paint.setStyle(Paint.Style.STROKE);
    }

    private float scaleX(float value) { return (value * i.c) + i.d; }
    private float scaleY(float value) { return value * i.c; }
    boolean editing() { return values.editing(); }

    public final boolean a(float f, float f2) {
        return f >= scaleX(1206.0f) && f <= scaleX(1252.0f) && f2 >= scaleY(14.0f) && f2 <= scaleY(54.0f);
    }

    public final boolean b(float f, float f2) {
        float fSqrt = ((float) Math.sqrt(2.0d)) * 22.0f * this.i.c;
        return Math.abs(f2 - scaleY((values.expansion() * 240.0f) + 266.0f)) + Math.abs(f - scaleX(640.0f)) <= fSqrt;
    }

    public final void c(boolean z) {
        hd.d(this.p);
        this.p = hd.t(this.o, z ? 90.0f : 0.0f, 300L, 0L, closeMotion, value -> { o = value; invalidate(); });
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        long j;
        float f;
        boolean z;
        OverlayTheme ck0Var = this.i;
        float f2 = ck0Var.c;
        int i = ck0Var.z;
        int i2 = ck0Var.q;
        long jUptimeMillis = SystemClock.uptimeMillis();
        float fA = scaleX(1229.0f);
        float fB = scaleY(34.0f);
        float f3 = 46.0f * f2;
        float f4 = 40.0f * f2;
        float f5 = f2 * 1.5f;
        canvas.save();
        canvas.rotate(this.o, fA, fB);
        int i3 = ck0Var.F;
        Paint paint = this.j;
        paint.setColor(i3);
        float f6 = fA - (f3 / 2.0f);
        float f7 = fB - (f4 / 2.0f);
        Path path = this.n;
        OverlayTheme.h(path, f6, f7, f3, f4);
        canvas.drawPath(path, paint);
        paint.setColor(ck0Var.H);
        float f8 = f5 * 2.0f;
        OverlayTheme.h(path, f6 + f5, f7 + f5, f3 - f8, f4 - f8);
        canvas.drawPath(path, paint);
        Paint paint2 = this.m;
        paint2.setColor(i3);
        OverlayTheme.j(canvas, "close", fA, fB, f2 * 20.0f, paint2, 20.0f);
        canvas.restore();
        float fA2 = scaleX(640.0f);
        float fB2 = scaleY((values.expansion() * 240.0f) + 266.0f);
        float f9 = f2 * 22.0f;
        boolean z2 = values.editing();
        boolean z3 = true;
        Paint paint3 = this.k;
        if (z2) {
            j = jUptimeMillis;
            f = 45.0f;
            z = false;
        } else {
            float interpolation = pulseMotion.getInterpolation(((jUptimeMillis - this.q) % 1800) / 1800.0f);
            float f10 = (interpolation * 0.9f) + 1.0f;
            canvas.save();
            canvas.rotate(45.0f, fA2, fB2);
            canvas.scale(f10, f10, fA2, fB2);
            paint3.setStrokeWidth(f5);
            paint3.setColor(OverlayTheme.a(i2, (1.0f - interpolation) * 0.9f));
            float f11 = f5 / 2.0f;
            f = 45.0f;
            j = jUptimeMillis;
            canvas.drawRect((fA2 - f9) + f11, (fB2 - f9) + f11, (fA2 + f9) - f11, (fB2 + f9) - f11, paint3);
            canvas.restore();
            z = true;
        }
        canvas.save();
        canvas.rotate(f, fA2, fB2);
        if (OverlayTheme.g()) {
            canvas.drawRect(fA2 - f9, fB2 - f9, fA2 + f9, fB2 + f9, this.l);
        }
        int iN = values.editing() ? i2 : i;
        long j2 = this.r;
        if (j2 >= 0) {
            float f12 = (j - j2) / 250.0f;
            if (f12 >= 1.0f) {
                this.r = -1L;
                z3 = false;
            } else {
                iN = hd.n(AnimInterpolators.h.getInterpolation(f12), this.s ? i2 : i, iN);
            }
        } else {
            z3 = false;
        }
        paint.setColor(iN);
        float f13 = fA2 - f9;
        float f14 = fB2 - f9;
        float f15 = fA2 + f9;
        float f16 = fB2 + f9;
        canvas.drawRect(f13, f14, f15, f16, paint);
        paint3.setStrokeWidth(f5);
        paint3.setColor(i2);
        float f17 = f5 / 2.0f;
        canvas.drawRect(f13 + f17, f14 + f17, f15 - f17, f16 - f17, paint3);
        canvas.restore();
        paint2.setColor(values.editing() ? ck0Var.y : ck0Var.r);
        OverlayTheme.i(canvas, values.editing() ? "check" : "apps", fA2, fB2, f9, paint2);
        if (z3) {
            postInvalidateOnAnimation();
        } else if (z) {
            postInvalidateDelayed(33 - (SystemClock.uptimeMillis() % 33));
        }
    }
}
