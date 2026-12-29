package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Drawing and adjustment methods shared by the existing panel controls. */
public abstract class NkViewControls extends NkViewLabels {
    NkViewControls(OverlayTheme ck0Var, ok okVar, nk0 nk0Var) {
        super(ck0Var, okVar, nk0Var);
    }

    public final void i(Canvas canvas, float f, float f2, float f3, float f4) {
        float f5 = f2 - f3;
        float f6 = f - f3;
        float[] fArr = {f, f5, f, f5 + f4, f4 + f6, f2, f6, f2};
        Path path = this.w;
        r(path, fArr);
        path.close();
        int i = this.b0;
        Paint paint = this.m;
        paint.setColor(i);
        canvas.drawPath(path, paint);
    }

    public final void k(Canvas canvas, String str, float f, float f2) {
        Paint paint = this.C;
        float fMeasureText = (paint.measureText(str) / this.h) + 20.0f;
        int i = this.b0;
        Paint paint2 = this.m;
        paint2.setColor(i);
        Path path = this.w;
        t(path, f, f2, fMeasureText, 17.0f);
        canvas.drawPath(path, paint2);
        OverlayTheme.d(canvas, paint, str, a(f + 10.0f), OverlayTheme.c(paint, false, b(f2 + 2.0f)));
    }

    public final void l(Canvas canvas, float f, String str, String str2, float f2) {
        float fA = a(372.0f);
        float fB = b(f);
        Paint paint = this.A;
        OverlayTheme.d(canvas, paint, str, fA, pj.c(paint, 0.992f, fB));
        float fA2 = a(542.0f);
        Paint paint2 = this.B;
        OverlayTheme.d(canvas, paint2, str2, fA2 - paint2.measureText(str2), OverlayTheme.c(paint2, true, b(0.27499962f + f)));
        float f3 = f + 14.299999f + 4.0f + 10.0f;
        float fE = (td1.e(f2) * 150.0f) + 382.0f;
        float fA3 = a(374.0f);
        float f4 = f3 - 2.0f;
        float fB2 = b(f4);
        float fA4 = a(540.0f);
        float f5 = f3 + 2.0f;
        float fB3 = b(f5);
        RectF rectF = this.x;
        rectF.set(fA3, fB2, fA4, fB3);
        int i = this.x0;
        Paint paint3 = this.m;
        paint3.setColor(i);
        float f6 = this.h;
        float f7 = 2.0f * f6;
        canvas.drawRoundRect(rectF, f7, f7, paint3);
        rectF.set(a(374.0f), b(f4), a(fE), b(f5));
        paint3.setColor(this.b0);
        canvas.drawRoundRect(rectF, f7, f7, paint3);
        canvas.drawCircle(a(fE), b(f3), f6 * 8.0f, paint3);
    }

    public final void q(int i) {
        int i2;
        int i3 = -1;
        if (i == 1) {
            i2 = -1;
        } else {
            i2 = i == 3 ? 1 : 0;
        }
        if (i != 0) {
            i3 = i == 4 ? 1 : 0;
        }
        ok okVar = this.i;
        int iA = ok.a(okVar.i + i2, -99, 99);
        int iA2 = ok.a(okVar.j + i3, -99, 99);
        if (iA == okVar.i && iA2 == okVar.j) {
            return;
        }
        okVar.i = iA;
        okVar.j = iA2;
        invalidate();
        this.j.a(false);
    }

    public final void u(int i, float f) {
        float fA = a(382.0f);
        float fE = td1.e((f - fA) / (a(532.0f) - fA));
        ok okVar = this.i;
        if (i == 6) {
            int iRound = Math.round((fE * 20.0f) + 5.0f);
            if (iRound == okVar.e) {
                return;
            } else {
                okVar.e = iRound;
            }
        } else if (i == 7) {
            int iRound2 = Math.round((fE * 80.0f) + 20.0f);
            if (iRound2 == okVar.f) {
                return;
            } else {
                okVar.f = iRound2;
            }
        } else if (i == 9) {
            int iRound3 = Math.round(fE * 100.0f);
            if (iRound3 == okVar.g) {
                return;
            } else {
                okVar.g = iRound3;
            }
        } else {
            int iRound4 = Math.round(fE * 359.0f);
            if (iRound4 == okVar.h) {
                return;
            } else {
                okVar.h = iRound4;
            }
        }
        invalidate();
        this.j.a(false);
    }
}
