package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.text.StaticLayout;

/** Renders the panel shell, its header and descriptive controls. */
final class SensitivityPanelChromeRenderer {
    private SensitivityPanelChromeRenderer() {}

    static float firstRowTop(StaticLayout description) {
        float height = description == null ? 0.0f : description.getLineCount() * 13.0f * 1.45f;
        return height + 144.0f + 12.0f;
    }

    static void backdrop(TouchSensitivityPanelView view, Canvas canvas, Path path, OverlayTheme ck0Var) {
        if (view.t > 0.0f) {
            Paint paint = view.H;
            if (view.i0 != 420.0f) {
                view.i0 = 420.0f;
                paint.setShader(new LinearGradient(0.0f, view.n(0.0f), 0.0f, view.n(420.0f), ck0Var.f0, TouchSensitivityPanelView.n1, Shader.TileMode.CLAMP));
            }
            float f = view.s;
            if (f != 1.0f) {
                ColorMatrix colorMatrix = view.e1;
                colorMatrix.setScale(f, f, f, 1.0f);
                paint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
            } else {
                paint.setColorFilter(null);
            }
            paint.setAlpha(Math.round(td1.e(view.t) * 255.0f));
            view.a(view.r);
            canvas.drawPath(path, paint);
            paint.setAlpha(255);
        }
    }

    static void frame(TouchSensitivityPanelView view, Canvas canvas, Path path, OverlayTheme ck0Var, Paint paintStroke, Paint paintFill) {
        float f2 = view.u;
        if (f2 > 0.0f) {
            float fScale = ck0Var.c;
            int iAccent = ck0Var.q;
            int iAlpha = Math.round(td1.e(f2) * 255.0f);
            int iSave = iAlpha < 255 ? canvas.saveLayerAlpha(0.0f, 0.0f, view.getWidth(), view.getHeight(), iAlpha) : canvas.save();
            view.a(1.0f);
            paintStroke.setColor(iAccent);
            paintStroke.setStrokeWidth(fScale * 1.5f);
            paintStroke.setMaskFilter(null);
            canvas.drawPath(path, paintStroke);
            view.h(canvas, new float[]{430.0f, 12.0f, 476.0f, 0.0f, 684.0f, 0.0f, 730.0f, 12.0f});
            view.h(canvas, new float[]{430.0f, 404.0f, 476.0f, 420.0f, 684.0f, 420.0f, 730.0f, 404.0f});
            paintStroke.setColor(ck0Var.n0);
            paintStroke.setStrokeWidth(fScale);
            view.k(new float[]{150.0f, 46.0f, 434.0f, 23.0f, 480.0f, 11.0f, 680.0f, 11.0f, 726.0f, 23.0f, 1010.0f, 46.0f});
            canvas.drawPath(path, paintStroke);
            view.k(new float[]{150.0f, 374.0f, 434.0f, 398.0f, 480.0f, 409.0f, 680.0f, 409.0f, 726.0f, 398.0f, 1010.0f, 374.0f});
            canvas.drawPath(path, paintStroke);
            paintStroke.setColor(ck0Var.j0);
            canvas.drawLine(view.m(440.0f), view.n(70.0f), view.m(440.0f), view.n(330.0f), paintStroke);
            canvas.drawLine(view.m(720.0f), view.n(70.0f), view.m(720.0f), view.n(330.0f), paintStroke);
            view.k(new float[]{0.0f, 180.0f, 8.0f, 188.0f, 8.0f, 216.0f, 0.0f, 224.0f});
            path.close();
            paintFill.setColor(iAccent);
            canvas.drawPath(path, paintFill);
            canvas.restoreToCount(iSave);
        }
    }

    static void header(TouchSensitivityPanelView view, Canvas canvas, OverlayTheme ck0Var) {
        float f4 = ck0Var.c;
        String strTitle = view.r0;
        float fTitleSpan = (f4 * 34.0f) + view.M.measureText(strTitle);
        float fTitleLeft = view.m(580.0f) - (fTitleSpan / 2.0f);
        float fTitleTop = view.n(20.0f);
        float fTitleMidY = (OverlayTheme.k(view.M, true) / 2.0f) + fTitleTop;
        float fDiamondHalf = 2.5f * f4;
        view.d(canvas, fTitleLeft + fDiamondHalf, fTitleMidY);
        OverlayTheme.d(canvas, view.M, strTitle, (f4 * 17.0f) + fTitleLeft, OverlayTheme.c(view.M, true, fTitleTop));
        view.d(canvas, (fTitleLeft + fTitleSpan) - fDiamondHalf, fTitleMidY);

    }

    static void description(TouchSensitivityPanelView view, Canvas canvas, Path path, OverlayTheme ck0Var,
            Paint paintFill, float fScale2, int iAccent2, int iTextDark, Paint paintIcon) {
        paintIcon.setColor(iAccent2);
        OverlayTheme.i(canvas, "chevron_left", view.m(62.0f), view.n(72.0f), fScale2 * 20.0f, paintIcon);
        OverlayTheme.d(canvas, view.N, view.s0, view.m(76.0f), OverlayTheme.c(view.N, true, pj.d(view.N, true, 2.0f, view.n(72.0f))));
        paintFill.setColor(iAccent2);
        OverlayTheme.h(path, view.m(52.0f), view.n(94.0f), 44.0f * fScale2, 38.0f * fScale2);
        canvas.drawPath(path, paintFill);
        paintIcon.setColor(iTextDark);
        OverlayTheme.i(canvas, "swipe", view.m(74.0f), view.n(113.0f), 22.0f * fScale2, paintIcon);
        OverlayTheme.d(canvas, view.O, view.t0, view.m(110.0f), OverlayTheme.c(view.O, true, view.n(94.125f)));
        OverlayTheme.d(canvas, view.P, view.u0, view.m(110.0f), view.n(127.715f));

        if (view.h0 != null) {
            canvas.save();
            canvas.translate(view.m(52.0f), (0.9750006f * fScale2) + view.n(144.0f));
            view.h0.draw(canvas);
            canvas.restore();
        }
        float fRowY = firstRowTop(view.h0);
        view.r(canvas, 52.0f, 366.0f, fRowY, "public", view.w0, view.x0, view.x.b, view.y.b);
        view.r(canvas, 52.0f, 366.0f, fRowY + 61.1f + 12.0f, "speed", view.y0, view.z0, view.z.b, view.A.b);
    }

    static void panelOutline(TouchSensitivityPanelView view, float f) {
        Path path = view.L;
        path.reset();
        float[] fArr = TouchSensitivityPanelView.j1;
        path.moveTo(view.m(fArr[0]), view.n(fArr[1]));
        for (int i = 2; i < 16; i += 2) {
            path.lineTo(view.m(fArr[i]), view.n(fArr[i + 1]));
        }
        for (int i2 = 0; i2 < 8; i2++) {
            float fM = view.m(TouchSensitivityPanelView.k1[i2]);
            float f2 = TouchSensitivityPanelView.l1[i2];
            path.lineTo(fM, view.n(((TouchSensitivityPanelView.m1[i2] - f2) * f) + f2));
        }
        path.close();
    }

    static void diamond(TouchSensitivityPanelView view, Canvas canvas, float f, float f2) {
        OverlayTheme ck0Var = view.j;
        float f3 = ck0Var.c * 2.5f;
        canvas.save();
        canvas.rotate(45.0f, f, f2);
        int i = ck0Var.q;
        Paint paint = view.J;
        paint.setColor(i);
        canvas.drawRect(f - f3, f2 - f3, f + f3, f2 + f3, paint);
        canvas.restore();
    }

    static void polyline(TouchSensitivityPanelView view, float[] fArr) {
        Path path = view.L;
        path.reset();
        path.moveTo(view.m(fArr[0]), view.n(fArr[1]));
        for (int i = 2; i < fArr.length; i += 2) {
            path.lineTo(view.m(fArr[i]), view.n(fArr[i + 1]));
        }
    }
}
