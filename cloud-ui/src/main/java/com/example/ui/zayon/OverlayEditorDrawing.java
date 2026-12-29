package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

final class OverlayEditorDrawing {
    static void settingsFrame(ic0 view, Canvas canvas, Paint fill, Paint stroke,
                              int borderColor, float left, float top) {
        fill.setColor(view.H0);
        canvas.drawPath(view.d(left, top, 460.0f, 296.0f, 16.0f), fill);
        stroke.setColor(borderColor);
        stroke.setStrokeWidth(1.0f);
        canvas.drawPath(view.d(left + 0.75f, top + 0.75f, 458.5f, 294.5f, 15.25f), stroke);
    }

    static void mainFrame(ic0 view, Canvas canvas, Paint fill, Paint stroke,
                          int borderColor, float left, float top, float inset) {
        fill.setColor(view.G0);
        canvas.drawPath(view.d(left, top, 264.0f, 214.0f, 12.0f), fill);
        stroke.setColor(borderColor);
        stroke.setStrokeWidth(1.0f);
        canvas.drawPath(view.d(left + inset, top + inset, 263.0f, 213.0f, 12.0f), stroke);
    }

    static Path beveledPath(ic0 view, float f, float f2, float f3, float f4, float f5) {
        Path path = view.L;
        path.reset();
        path.moveTo(f + f5, f2);
        float f6 = f3 + f;
        path.lineTo(f6, f2);
        float f7 = f4 + f2;
        path.lineTo(f6, f7 - f5);
        path.lineTo(f6 - f5, f7);
        path.lineTo(f, f7);
        path.lineTo(f, f2 + f5);
        path.close();
        return path;
    }

    static void drawIconButton(ic0 view, Canvas canvas, float f, float f2, String str, boolean z) {
        float f3 = f + 13.0f;
        int iQ = ic0.q(f3, f2, canvas, z);
        float f4 = f2 - 13.0f;
        Path path = view.L;
        path.reset();
        float f5 = 6.5f + f;
        float f6 = f4 + 0.75f;
        path.moveTo(f5, f6);
        float f7 = 19.5f + f;
        path.lineTo(f7, f6);
        float f8 = 13.0f + f4;
        path.lineTo(f + 25.25f, f8);
        float f9 = f4 + 25.25f;
        path.lineTo(f7, f9);
        path.lineTo(f5, f9);
        path.lineTo(f + 0.75f, f8);
        path.close();
        int i = view.o0;
        Paint paint = view.G;
        paint.setColor(i);
        canvas.drawPath(path, paint);
        view.l(canvas, str, f3, f2, 16.0f, view.l0);
        canvas.restoreToCount(iQ);
    }

    static void drawSlider(ic0 view, Canvas canvas, float f, float f2, float f3, float f4, float f5, float f6, float f7, float f8) {
        float fE = ic0.e(f7, 0.0f, 1.0f);
        float f9 = f2 - (f4 / 2.0f);
        Path path = view.L;
        path.reset();
        path.moveTo(f + f5, f9);
        float f10 = f + f3;
        path.lineTo(f10, f9);
        float f11 = f9 + f4;
        path.lineTo(f10 - f5, f11);
        path.lineTo(f, f11);
        path.close();
        int i = view.v0;
        Paint paint = view.G;
        paint.setColor(i);
        canvas.drawPath(path, paint);
        canvas.save();
        canvas.clipPath(path);
        if (f8 > 0.0f) {
            paint.setColor(OverlayTheme.a(view.h.J, 0.38f));
            canvas.drawRect(f, f9, (f3 * f8) + f, f11, paint);
        }
        int i2 = view.k0;
        paint.setColor(i2);
        if (fE > f8) {
            canvas.drawRect((f3 * f8) + f, f9, (f3 * fE) + f, f11, paint);
        }
        canvas.restore();
        float f12 = (fE * f3) + f;
        float f13 = f6 / 2.0f;
        canvas.save();
        canvas.rotate(45.0f, f12, f2);
        Paint paint2 = view.J;
        paint2.setColor(i2);
        paint2.setShadowLayer(5.0f, 0.0f, 0.0f, view.z0);
        float f14 = f12 - f13;
        float f15 = f2 - f13;
        float f16 = f12 + f13;
        float f17 = f13 + f2;
        canvas.drawRect(f14, f15, f16, f17, paint2);
        paint2.clearShadowLayer();
        int i3 = view.p0;
        Paint paint3 = view.H;
        paint3.setColor(i3);
        paint3.setStrokeWidth(2.0f);
        canvas.drawRect(f14 + 1.0f, f15 + 1.0f, f16 - 1.0f, f17 - 1.0f, paint3);
        canvas.restore();
    }

    static void drawLabelButton(ic0 view, float f, float f2, Canvas canvas, String str, String str2, boolean z, boolean z2) {
        float f3 = f2 + 16.0f;
        int iQ = ic0.q(f + 56.5f, f3, canvas, z2);
        view.b(canvas, f, f2, 113.0f, 32.0f, 7.0f, z ? view.v0 : view.o0);
        int i = z ? view.k0 : view.n0;
        Paint paint = view.O;
        paint.setColor(i);
        String[] strArr = {str2};
        int iIndexOf = str2.indexOf(32);
        float f4 = 80.0f;
        if (paint.measureText(str2) > 80.0f && iIndexOf > 0) {
            strArr = new String[]{str2.substring(0, iIndexOf), str2.substring(iIndexOf + 1)};
        }
        String[] strArr2 = strArr;
        float textSize = paint.getTextSize();
        float fMax = 0.0f;
        for (String str3 : strArr2) {
            fMax = Math.max(fMax, paint.measureText(str3));
        }
        if (fMax > 80.0f) {
            paint.setTextSize((textSize * 80.0f) / fMax);
        } else {
            f4 = fMax;
        }
        float f5 = ((113.0f - (f4 + 23.0f)) / 2.0f) + f;
        view.l(canvas, str, f5 + 8.5f, f3, 17.0f, i);
        float fK = OverlayTheme.k(paint, true) * 0.92f;
        float length = f3 - ((strArr2.length * fK) / 2.0f);
        for (int i2 = 0; i2 < strArr2.length; i2++) {
            OverlayTheme.d(canvas, paint, strArr2[i2], f5 + 23.0f, ic0.o(paint, ((i2 + 0.5f) * fK) + length));
        }
        paint.setTextSize(textSize);
        canvas.restoreToCount(iQ);
    }

    static int saveButtonScale(float f, float f2, Canvas canvas, boolean z) {
        int iSave = canvas.save();
        if (z) {
            canvas.scale(0.96f, 0.96f, f, f2);
        }
        return iSave;
    }

    static void drawFilledPath(ic0 view, Canvas canvas, float f, float f2, float f3, float f4, float f5, int i) {
        Paint paint = view.G;
        paint.setColor(i);
        canvas.drawPath(view.d(f, f2, f3, f4, f5), paint);
    }
}
