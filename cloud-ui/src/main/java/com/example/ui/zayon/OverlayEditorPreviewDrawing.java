package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import java.util.Locale;

final class OverlayEditorPreviewDrawing {
    private static final float WIDTH = 266.0f;

    private OverlayEditorPreviewDrawing() {}

    static void timeline(ic0 view, Canvas canvas, Paint fill, float left, float noteY,
                         float duration, float span, float markerBottom, int segmentColor,
                         ArrayList<?> segments, String label) {
        float bottom = noteY - 5.0f;
        float top = bottom - 18.0f;
        float titleY = (top - 5.0f) - 10.0f;
        String title = String.format(Locale.US, view.Y0, label);
        Paint text = view.f0;
        OverlayTheme.d(canvas, text, title, left, OverlayTheme.c(text, true, titleY));
        String time = Math.round(duration) + " ms";
        float right = left + WIDTH;
        OverlayTheme.d(canvas, text, time, right - text.measureText(time),
                OverlayTheme.c(text, true, titleY));

        fill.setColor(view.A0);
        canvas.drawRect(left, top, right, bottom, fill);
        fill.setColor(view.B0);
        canvas.drawRect((0.0f / duration) + left, top + 7.0f,
                ((span * WIDTH) / duration) + left, top + markerBottom, fill);
        fill.setColor(segmentColor);
        for (int index = 0, count = segments.size(); index < count; index++) {
            float[] segment = (float[]) segments.get(index);
            float start = ((segment[0] * WIDTH) / duration) + left;
            float width = Math.max(2.0f, (segment[1] * WIDTH) / duration);
            canvas.drawRect(start, top + 3.0f, Math.min(right, width + start), bottom - 3.0f, fill);
        }
    }

    static void note(Canvas canvas, Paint text, OverlayTheme theme, float left, float y,
                     String value, boolean highlight) {
        int originalColor = text.getColor();
        if (highlight) {
            text.setColor(theme.J);
        }
        OverlayTheme.d(canvas, text, value, left, OverlayTheme.c(text, false, y));
        text.setColor(originalColor);
    }
}
