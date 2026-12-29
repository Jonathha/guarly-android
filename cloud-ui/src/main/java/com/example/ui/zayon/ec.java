package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ec.smali */
public final class ec extends View {
    public static final Path[] t;
    public final OverlayTheme h;
    public final Paint i;
    public final Path j;
    public final RectF k;
    public float l;
    public float m;
    public float n;
    public final float[] o;
    public float p;
    public float q;
    public final float[] r;

    static {
        t = new Path[5];
        for (int i = 0; i < t.length; i++) t[i] = GuarlyMark.part(i);
    }

    public ec(OverlayTheme ck0Var) {
        super(ck0Var.a);
        this.i = new Paint(1);
        this.j = new Path();
        this.k = new RectF();
        this.o = new float[4];
        this.p = 1.0f;
        this.r = new float[8];
        this.h = ck0Var;
    }

    public static void a(Canvas canvas, OverlayTheme ck0Var, float f, float f2, float f3, float f4, Paint paint) {
        float f5 = f3 / 100.0f;
        canvas.save();
        float f6 = f3 / 2.0f;
        canvas.translate(f - f6, f2 - f6);
        canvas.scale(f5, f5);
        int iRound = Math.round(f4 * 255.0f);
        int i = 0;
        while (true) {
            Path[] pathArr = t;
            if (i >= pathArr.length) {
                canvas.restore();
                return;
            }
            if (i < 3) {
                paint.setColor(i == 1 ? ck0Var.q : ck0Var.s);
                paint.setAlpha(iRound);
            } else {
                paint.setColor(ck0Var.q);
                paint.setAlpha(Math.round(iRound * 0.5f));
            }
            canvas.drawPath(pathArr[i], paint);
            i++;
        }
    }

    @Override // android.view.View
    public final void onDraw(Canvas canvas) {
        float f = this.m;
        float f2 = this.n;
        if (f <= 0.0f || f2 <= 0.0f) {
            return;
        }
        float f3 = this.l;
        RectF rectF = this.k;
        rectF.set(f3, 0.0f, f3 + f, f2);
        Path path = this.j;
        path.reset();
        float[] fArr = this.o;
        float f4 = fArr[0];
        float f5 = fArr[1];
        float f6 = fArr[2];
        float f7 = fArr[3];
        float f8 = f4 + f5;
        float fMin = f8 > f ? Math.min(1.0f, f / f8) : 1.0f;
        float f9 = f7 + f6;
        if (f9 > f) {
            fMin = Math.min(fMin, f / f9);
        }
        float f10 = f4 + f7;
        if (f10 > f2) {
            fMin = Math.min(fMin, f2 / f10);
        }
        float f11 = f5 + f6;
        if (f11 > f2) {
            fMin = Math.min(fMin, f2 / f11);
        }
        float f12 = f4 * fMin;
        float f13 = f5 * fMin;
        float f14 = f6 * fMin;
        float f15 = f7 * fMin;
        float[] fArr2 = this.r;
        fArr2[1] = f12;
        fArr2[0] = f12;
        fArr2[3] = f13;
        fArr2[2] = f13;
        fArr2[5] = f14;
        fArr2[4] = f14;
        fArr2[7] = f15;
        fArr2[6] = f15;
        path.addRoundRect(rectF, fArr2, Path.Direction.CW);
        float f16 = this.q;
        OverlayTheme ck0Var = this.h;
        int iN = f16 > 0.0f ? hd.n(f16, ck0Var.z, ck0Var.q) : ck0Var.z;
        Paint paint = this.i;
        paint.setColor(iN);
        canvas.drawPath(path, paint);
        if (this.p > 0.0f) {
            canvas.save();
            canvas.clipPath(path);
            a(canvas, this.h, (f / 2.0f) + this.l, f2 / 2.0f, (Math.min(f, f2) * 38.0f) / 64.0f, this.p, paint);
            canvas.restore();
        }
    }
}
