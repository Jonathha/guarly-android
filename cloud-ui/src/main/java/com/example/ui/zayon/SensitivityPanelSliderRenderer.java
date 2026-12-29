package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import java.util.Locale;

/** Draws the existing axis sliders, value readouts and step buttons. */
final class SensitivityPanelSliderRenderer {
    private SensitivityPanelSliderRenderer() {}

    static void value(TouchSensitivityPanelView view, float f, float f2, Canvas canvas, String str, String str2, boolean z, boolean z2) {
        int idx = !"Y".equals(str) ? 1 : 0;
        OverlayTheme ck0Var = view.j;
        float f3 = ck0Var.c;
        int i = ck0Var.z;
        int i2 = ck0Var.q;
        float f5 = f + 13.0f;
        float fMeasure = (14.0f * f3) + view.W.measureText(str);
        float f6 = (17.0f * f3) / 2.0f;
        Paint paint = view.J;
        paint.setColor(i2);
        float fN = view.n(f5);
        canvas.drawRect(view.m(744.0f), fN - f6, view.m(744.0f) + fMeasure, fN + f6, paint);
        OverlayTheme.d(canvas, view.W, str, (7.0f * f3) + view.m(744.0f), OverlayTheme.c(view.W, true, pj.d(view.W, true, 2.0f, view.n(f5))));
        OverlayTheme.d(canvas, view.a0, str2, view.m(744.0f) + fMeasure + (f3 * 10.0f), OverlayTheme.c(view.a0, false, pj.d(view.a0, false, 2.0f, view.n(f5))));
        String[] strArr = view.Y0;
        float[] fArr = view.X0;
        if (strArr[idx] == null || fArr[idx] != f2) {
            fArr[idx] = f2;
            strArr[idx] = String.format(Locale.US, "%.2f", Float.valueOf(f2));
        }
        String str3 = strArr[idx];
        view.b0.setColor(ck0Var.t);
        float fM = view.m(1108.0f) - view.b0.measureText(str3);
        OverlayTheme.d(canvas, view.b0, str3, fM, pj.c(view.b0, 0.79f, view.n(f)));
        float f13 = f + 26.0f + 8.0f;
        view.g(canvas, 744.0f, f13, "remove", z);
        view.g(canvas, 1064.0f, f13, "add", z2);
        float f14 = f13 + 4.0f;
        float fTan = ((float) Math.tan(Math.toRadians(30.0d))) * 3.0f;
        float f15 = f14 + 12.0f;
        view.l(canvas, 802.0f, f15, 248.0f, fTan, ck0Var.U, null);
        float f17 = ((f2 - 1.0f) / 4.0f) * 248.0f;
        if (f17 > 0.0f) {
            if (OverlayTheme.g()) {
                view.l(canvas, 802.0f, f15, f17, fTan, 0, view.n0);
            }
            float[] fArr2 = view.Q0;
            Paint[] paintArr = view.P0;
            if (fArr2[idx] != f17) {
                fArr2[idx] = f17;
                paintArr[idx].setShader(new LinearGradient(view.m(802.0f), 0.0f, view.m(f17 + 802.0f), 0.0f, ck0Var.p0, ck0Var.q, Shader.TileMode.CLAMP));
            }
            view.l(canvas, 802.0f, f15, f17, fTan, 0, paintArr[idx]);
        }
        float f18 = f14 + 15.0f;
        float f19 = 802.0f + f17;
        canvas.save();
        canvas.rotate(45.0f, view.m(f19), view.n(f18));
        if (OverlayTheme.g()) {
            canvas.drawRect(view.m(f19 - 9.0f), view.n(f18 - 9.0f), view.m(f19 + 9.0f), view.n(f18 + 9.0f), view.o0);
        }
        paint.setColor(i2);
        canvas.drawRect(view.m(f19 - 13.5f), view.n(f18 - 13.5f), view.m(f19 + 13.5f), view.n(f18 + 13.5f), paint);
        paint.setColor(i);
        canvas.drawRect(view.m(f19 - 12.0f), view.n(f18 - 12.0f), view.m(f19 + 12.0f), view.n(f18 + 12.0f), paint);
        paint.setColor(ck0Var.r);
        canvas.drawRect(view.m(f19 - 9.0f), view.n(f18 - 9.0f), view.m(f19 + 9.0f), view.n(f18 + 9.0f), paint);
        canvas.restore();
    }

    static void stepButton(TouchSensitivityPanelView view, Canvas canvas, float f, float f2, String str, boolean z) {
        OverlayTheme ck0Var = view.j;
        float f3 = ck0Var.c;
        float f4 = z ? 0.88f : 1.0f;
        canvas.save();
        float f5 = f + 22.0f;
        float f6 = 19.0f + f2;
        canvas.scale(f4, f4, view.m(f5), view.n(f6));
        int i = ck0Var.W;
        Paint paint = view.J;
        paint.setColor(i);
        Path path = view.L;
        OverlayTheme.h(path, view.m(f), view.n(f2), 44.0f * f3, 38.0f * f3);
        canvas.drawPath(path, paint);
        paint.setColor(ck0Var.z);
        OverlayTheme.h(path, view.m(f + 1.5f), view.n(f2 + 1.5f), 41.0f * f3, 35.0f * f3);
        canvas.drawPath(path, paint);
        int i2 = ck0Var.r;
        Paint paint2 = view.K;
        paint2.setColor(i2);
        OverlayTheme.i(canvas, str, view.m(f5), view.n(f6), f3 * 22.0f, paint2);
        canvas.restore();
    }

    static void track(TouchSensitivityPanelView view, Canvas canvas, float f, float f2, float f3, float f4, int i, Paint paint) {
        Path path = view.L;
        path.reset();
        path.moveTo(view.m(f + f4), view.n(f2));
        float f5 = f3 + f;
        path.lineTo(view.m(f5 + f4), view.n(f2));
        float f6 = f2 + 6.0f;
        path.lineTo(view.m(f5 - f4), view.n(f6));
        path.lineTo(view.m(f - f4), view.n(f6));
        path.close();
        if (paint != null) {
            canvas.drawPath(path, paint);
            return;
        }
        Paint paint2 = view.J;
        paint2.setColor(i);
        canvas.drawPath(path, paint2);
    }

    static void polygon(TouchSensitivityPanelView view, float f, float f2, float f3, float f4, float f5) {
        Path path = view.L;
        path.reset();
        path.moveTo(view.m(f + f5), view.n(f2));
        float f6 = f3 + f;
        path.lineTo(view.m(f6), view.n(f2));
        float f7 = f4 + f2;
        path.lineTo(view.m(f6), view.n(f7 - f5));
        path.lineTo(view.m(f6 - f5), view.n(f7));
        path.lineTo(view.m(f), view.n(f7));
        path.lineTo(view.m(f), view.n(f2 + f5));
        path.close();
    }

}
