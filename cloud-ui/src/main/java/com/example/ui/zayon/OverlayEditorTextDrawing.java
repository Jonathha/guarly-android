package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;

final class OverlayEditorTextDrawing {
    static void drawCenteredText(Canvas canvas, Paint paint, String str, float f, float f2) {
        OverlayTheme.d(canvas, paint, str, f - (paint.measureText(str) / 2.0f), f2);
    }

    static float centerTextBaseline(Paint paint, float f) {
        return OverlayTheme.c(paint, true, pj.d(paint, true, 2.0f, f));
    }

    static void drawIconGlyph(ic0 view, Canvas canvas, String str, float f, float f2, float f3, int i) {
        Paint paint = view.I;
        paint.setColor(i);
        OverlayTheme.i(canvas, str, f, f2, f3, paint);
    }

    static void drawFittedLabel(Canvas canvas, Paint paint, String value,
                                float left, float baseline, float width) {
        float measured = paint.measureText(value);
        if (measured <= width) {
            OverlayTheme.d(canvas, paint, value, left, baseline);
        } else {
            float size = paint.getTextSize();
            paint.setTextSize((width * size) / measured);
            OverlayTheme.d(canvas, paint, value, left, baseline);
            paint.setTextSize(size);
        }
    }

    static void drawFittedStatus(Canvas canvas, Paint paint, String value, float left, float center, float width, int color) {
        float size=paint.getTextSize();
        int originalColor=paint.getColor();
        float measured=paint.measureText(value);
        if (measured > width && measured>0) paint.setTextSize(size*width/measured);
        paint.setColor(color);
        OverlayTheme.d(canvas,paint,value,left,ic0.o(paint,center));
        paint.setColor(originalColor);
        paint.setTextSize(size);
    }
}
