package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;

final class OverlayEditorGuides {
    private OverlayEditorGuides() {}

    static void border(Canvas canvas, Paint paint, int color, float width, float height) {
        paint.setColor(color);
        canvas.drawRect(8.5f, 8.5f, (width - 8.0f) - 0.5f, (height - 8.0f) - 0.5f, paint);
    }

    static void crosshair(ic0 view, Canvas canvas, Paint paint, float x, float y) {
        paint.setColor(view.C0);
        canvas.drawLine(x, 0.0f, x, view.p, paint);
        canvas.drawLine(0.0f, y, view.o, y, paint);
    }

    static void target(Canvas canvas, Paint fill, Paint stroke, int background, int accent,
                       float x, float y) {
        fill.setColor(background);
        canvas.drawCircle(x, y, 13.0f, fill);
        stroke.setColor(accent);
        stroke.setStrokeWidth(1.5f);
        canvas.drawCircle(x, y, 12.25f, stroke);
        fill.setColor(accent);
        canvas.drawCircle(x, y, 3.0f, fill);
    }

    static void ring(Canvas canvas, Paint fill, Paint stroke, int background, int accent,
                     float x, float y, float radius) {
        fill.setColor(background);
        canvas.drawCircle(x, y, radius, fill);
        stroke.setColor(accent);
        stroke.setStrokeWidth(2.0f);
        canvas.drawCircle(x, y, radius - 1.0f, stroke);
    }
}
