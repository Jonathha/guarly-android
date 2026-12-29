package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import java.util.Locale;

/** Preview, sliders and position controls without changes to the drawing constants. */
final class NkDrawPreview {

    private NkDrawPreview() {}

    static void draw(nk view, Canvas canvas) {
        drawPreview(view, canvas);
        drawSliders(view, canvas);
        drawPosition(view, canvas);
    }

    private static void drawPreview(nk view, Canvas canvas) {
        canvas.save();
        float scale = view.h;
        Paint paint = view.m;
        Paint bitmapPaint = view.q;
        Path path = view.w;
        RectF rectF = view.x;
        Rect rect = view.y;
        ok settings = view.i;
        view.d(path, 131.0f, 58.0f, 223.0f, 388.0f, 16.0f);
        canvas.clipPath(path);
        rectF.set(view.a(131.0f), view.b(58.0f),
                view.a(354.0f), view.b(446.0f));
        paint.setColor(view.v0);
        canvas.drawRect(rectF, paint);
        Bitmap bitmap = view.l;
        if (bitmap != null && !bitmap.isRecycled()) {
            rect.set(0, 0, view.l.getWidth(), view.l.getHeight());
            canvas.drawBitmap(view.l, rect, rectF, bitmapPaint);
        }
        float radius = Math.round((settings.e * 40.0f) / 10.0f) * 2.2f * scale;
        int layer = canvas.saveLayerAlpha(rectF,
                Math.round((settings.f / 100.0f) * 255.0f));
        view.k.b(canvas, settings.c, rectF.centerX(), rectF.centerY(),
                radius, settings.b(), settings.g, settings.h);
        canvas.restoreToCount(layer);
        paint.setColor(view.b0);
        canvas.drawRect(view.a(334.0f), view.b(64.0f),
                view.a(348.0f), view.b(66.0f), paint);
        canvas.drawRect(view.a(346.0f), view.b(64.0f),
                view.a(348.0f), view.b(78.0f), paint);
        canvas.drawRect(view.a(137.0f), view.b(438.0f),
                view.a(151.0f), view.b(440.0f), paint);
        canvas.drawRect(view.a(137.0f), view.b(426.0f),
                view.a(139.0f), view.b(440.0f), paint);
        view.r(path, 147.0f, 58.0f, 155.0f, 58.0f,
                131.0f, 82.0f, 131.0f, 74.0f);
        path.close();
        canvas.drawPath(path, paint);
        view.i(canvas, 354.0f, 446.0f, 24.0f, 8.0f);
        view.k(canvas, view.J, 151.0f, 66.0f);
        canvas.restore();
    }

    private static void drawSliders(nk view, Canvas canvas) {
        ok settings = view.i;
        view.l(canvas, 58.0f, view.K,
                String.format(Locale.US, "%.1f×", Float.valueOf(settings.e / 10.0f)),
                (settings.e - 5) / 20.0f);
        view.l(canvas, 108.3f, view.L,
                b60.m(settings.f, "%", new StringBuilder()), (settings.f - 20) / 80.0f);
        view.l(canvas, 158.6f, view.M,
                settings.g == 0 ? view.O : b60.m(settings.g, "%", new StringBuilder()),
                settings.g / 100.0f);
        view.l(canvas, 208.90001f, view.N,
                b60.m(settings.h, "°", new StringBuilder()), settings.h / 359.0f);
    }

    private static void drawPosition(nk view, Canvas canvas) {
        String[] icons = {"expand_less", "chevron_left", null, "chevron_right", "expand_more"};
        Paint fill = view.m;
        Paint icon = view.o;
        RectF rectF = view.x;
        Path path = view.w;
        float scale = view.h;
        float iconSize = scale * 22.0f;
        for (int index = 0; index < 5; index++) {
            float[] position = nk.j(index);
            view.d(path, position[0], position[1], 52.666668f, 40.0f, 8.0f);
            rectF.set(view.a(position[0]), view.b(position[1]),
                    view.a(position[0] + 52.666668f), view.b(position[1] + 40.0f));
            if (icons[index] != null) {
                fill.setColor(view.d0);
                canvas.drawPath(path, fill);
                icon.setColor(view.b0);
                OverlayTheme.i(canvas, icons[index], rectF.centerX(), rectF.centerY(),
                        iconSize, icon);
            } else {
                drawCoordinates(view, canvas);
            }
        }
    }

    private static void drawCoordinates(nk view, Canvas canvas) {
        Paint fill = view.m;
        Paint stroke = view.n;
        RectF rectF = view.x;
        Path path = view.w;
        ok settings = view.i;
        float inset = 0.5f * view.h;
        fill.setColor(view.n0);
        canvas.drawPath(path, fill);
        canvas.save();
        canvas.clipPath(path);
        stroke.setColor(view.g0);
        stroke.setStrokeWidth(view.h);
        canvas.drawRect(rectF.left + inset, rectF.top + inset,
                rectF.right - inset, rectF.bottom - inset, stroke);
        canvas.restore();
        String text = settings.i + "," + (-settings.j);
        Paint textPaint = view.D;
        wf0.b(canvas, textPaint, true, text,
                rectF.centerX() - (textPaint.measureText(text) / 2.0f), rectF.centerY());
    }
}
