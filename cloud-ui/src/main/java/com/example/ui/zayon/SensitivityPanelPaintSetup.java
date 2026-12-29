package com.example.ui.zayon;

import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Builds the existing theme paints and shared panel decoration. */
final class SensitivityPanelPaintSetup {
    private SensitivityPanelPaintSetup() {}

    static void primaryText(TouchSensitivityPanelView view, OverlayTheme ck0Var, float f) {
        view.M = OverlayTheme.l(ck0Var.o, 14.0f, 0.26f, ck0Var.r, f);
        view.N = OverlayTheme.l(ck0Var.o, 11.0f, 0.22f, ck0Var.q, f);
        view.O = OverlayTheme.l(ck0Var.o, 11.0f, 0.3f, ck0Var.q, f);
        view.P = OverlayTheme.l(ck0Var.m, 20.0f, 0.02f, ck0Var.r, f);
        view.Q = OverlayTheme.l(ck0Var.l, 15.0f, 0.0f, ck0Var.r, f);
        view.R = OverlayTheme.l(ck0Var.j, 12.0f, 0.0f, ck0Var.Q, f);
        view.S = OverlayTheme.l(ck0Var.p, 10.0f, 0.16f, ck0Var.y, f);
        view.T = OverlayTheme.l(ck0Var.l, 12.0f, 0.08f, ck0Var.w, f);
        view.U = OverlayTheme.l(ck0Var.o, 11.0f, 0.16f, ck0Var.v, f);
        view.V = OverlayTheme.l(ck0Var.m, 14.0f, 0.2f, ck0Var.r, f);
        view.W = OverlayTheme.l(ck0Var.p, 12.0f, 0.0f, ck0Var.y, f);
        view.a0 = OverlayTheme.l(ck0Var.l, 15.0f, 0.03f, ck0Var.r, f);
        view.b0 = OverlayTheme.l(ck0Var.p, 26.0f, 0.0f, ck0Var.t, f);
        view.d0 = OverlayTheme.l(ck0Var.p, 13.0f, 0.2f, ck0Var.F, f);
        view.e0 = OverlayTheme.l(ck0Var.j, 12.0f, 0.0f, ck0Var.v, f);
    }

    static void remainingPaints(TouchSensitivityPanelView view, OverlayTheme ck0Var, float f) {
        view.f0 = OverlayTheme.l(ck0Var.p, 11.0f, 0.18f, ck0Var.y, f);
        TextPaint textPaint = new TextPaint(OverlayTheme.l(ck0Var.j, 13.0f, 0.0f, ck0Var.Q, f));
        view.g0 = textPaint;
        Paint.FontMetrics fontMetrics = textPaint.getFontMetrics();
        float textSize = (view.g0.getTextSize() * 1.45f) - (fontMetrics.descent - fontMetrics.ascent);
        String str = view.v0;
        view.h0 = StaticLayout.Builder.obtain(str, 0, str.length(), view.g0, Math.max(1, Math.round(366.0f * f)))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(textSize, 1.0f)
                .setIncludePad(false)
                .build();
        view.i0 = -1.0f;
        if (view.j0 == null) {
            int iRound = Math.max(1, Math.round(244.0f * f));
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeResource(view.getResources(), com.example.guarly.cloud.resources.R.drawable.sensi_preview, options);
            int i = 1;
            while (options.outWidth > 0 && i <= (1 << 28)
                    && options.outWidth / (i * 2) >= (long) iRound * 2L) {
                i *= 2;
            }
            BitmapFactory.Options options2 = new BitmapFactory.Options();
            options2.inSampleSize = i;
            view.j0 = BitmapFactory.decodeResource(view.getResources(), com.example.guarly.cloud.resources.R.drawable.sensi_preview, options2);
        }
        int i3 = ck0Var.q;
        Paint paintF = OverlayTheme.f(i3, 4.0f * f);
        view.k0 = paintF;
        paintF.setStyle(Paint.Style.STROKE);
        view.k0.setStrokeJoin(Paint.Join.MITER);
        view.k0.setStrokeWidth(2.5f * f);
        view.l0 = OverlayTheme.f(ck0Var.X, 30.0f * f);
        float f2 = 10.0f * f;
        view.m0 = OverlayTheme.f(i3, f2);
        view.n0 = OverlayTheme.f(ck0Var.r0, f2);
        view.o0 = OverlayTheme.f(i3, f * 14.0f);
        view.q0 = OverlayTheme.l(ck0Var.m, 14.0f, 0.18f, ck0Var.y, f);
        float fM = view.m(452.0f);
        float fN = view.n(52.0f);
        float fM2 = view.m(708.0f);
        float fN2 = view.n(172.0f);
        RectF rectF = view.a1;
        rectF.set(fM, fN, fM2, fN2);
        view.b1.set(rectF.left - f, rectF.top - f, rectF.right + f, rectF.bottom + f);
        float fM3 = view.m(458.0f);
        float fN3 = view.n(58.0f);
        float fM4 = view.m(702.0f);
        float fN4 = view.n(166.0f);
        RectF rectF2 = view.c1;
        rectF2.set(fM3, fN3, fM4, fN4);
        Path path = view.Z0;
        path.reset();
        float f3 = f * 13.0f;
        path.addRoundRect(rectF2, f3, f3, Path.Direction.CW);
        float fWidth = rectF.width();
        float fHeight = rectF.height();
        float fSin = (float) Math.sin(Math.toRadians(135.0d));
        float f4 = (float) (-Math.cos(Math.toRadians(135.0d)));
        float fAbs = Math.abs(fHeight * f4) + Math.abs(fWidth * fSin);
        Paint paint = new Paint(1);
        view.p0 = paint;
        float f5 = (fSin * fAbs) / 2.0f;
        float f6 = (f4 * fAbs) / 2.0f;
        paint.setShader(new LinearGradient(rectF.centerX() - f5, rectF.centerY() - f6, rectF.centerX() + f5, rectF.centerY() + f6, ck0Var.Y, ck0Var.Z, Shader.TileMode.CLAMP));
        float[] fArr = view.Q0;
        fArr[1] = -1.0f;
        fArr[0] = -1.0f;
        view.invalidate();
    }

    static void filledPolygon(TouchSensitivityPanelView view, Canvas canvas, float f, float f2, float f3, float f4, float f5, int i) {
        view.c(f, f2, f3, f4, f5);
        Paint paint = view.J;
        paint.setColor(i);
        canvas.drawPath(view.L, paint);
    }

    static void accentOutline(TouchSensitivityPanelView view, Canvas canvas, float[] fArr) {
        OverlayTheme ck0Var = view.j;
        float f = ck0Var.c;
        view.k(fArr);
        boolean zG = OverlayTheme.g();
        Path path = view.L;
        if (zG) {
            canvas.drawPath(path, view.k0);
        }
        int i = ck0Var.r;
        Paint paint = view.I;
        paint.setColor(i);
        paint.setStrokeWidth(f * 2.5f);
        canvas.drawPath(path, paint);
    }

}
