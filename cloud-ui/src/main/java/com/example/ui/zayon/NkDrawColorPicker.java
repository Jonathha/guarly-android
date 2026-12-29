package com.example.ui.zayon;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

/** Custom color card, caption, wheel and bitmap preview. */
final class NkDrawColorPicker {
    private NkDrawColorPicker() {}
    static void draw(nk view, Canvas canvas) {
        drawCard(view, canvas);
        drawTitle(view, canvas);
        drawWheel(view, canvas);
        drawPreview(view, canvas);
    }

    private static void drawCard(nk view, Canvas canvas) {
        Paint paint = view.m;
        Path path = view.w;
        paint.setColor(view.h0);
        view.d(path, 131.0f, 58.0f, 411.0f, 388.0f, 16.0f);
        canvas.drawPath(path, paint);
        paint.setAlpha(255);
        paint.setShader(view.C0);
        view.d(path, 132.0f, 59.0f, 409.0f, 386.0f, 15.0f);
        canvas.drawPath(path, paint);
        paint.setShader(null);
    }

    private static void drawTitle(nk view, Canvas canvas) {
        Paint fill = view.m;
        Paint icon = view.o;
        Path path = view.w;
        float scale = view.h;
        fill.setColor(view.d0);
        view.t(path, 146.0f, 73.0f, view.V, 40.0f);
        canvas.drawPath(path, fill);
        icon.setColor(view.b0);
        float iconSize = scale * 20.0f;
        OverlayTheme.i(canvas, "arrow_back", view.a(170.0f), view.b(93.0f),
                iconSize, icon);
        wf0.b(canvas, view.F, false, view.Q, view.a(186.0f), view.b(93.0f));
        float rightButton = 527.0f - view.W;
        fill.setColor(view.b0);
        view.t(path, rightButton, 73.0f, view.W, 40.0f);
        canvas.drawPath(path, fill);
        icon.setColor(view.q0);
        float iconOffset = rightButton + 16.0f;
        OverlayTheme.i(canvas, "check", view.a(iconOffset + 10.0f), view.b(93.0f),
                iconSize, icon);
        wf0.b(canvas, view.G, false, view.R,
                view.a(iconOffset + 20.0f + 6.0f), view.b(93.0f));
        drawCaption(view, canvas, rightButton);
    }

    private static void drawCaption(nk view, Canvas canvas, float rightButton) {
        float left = view.V + 146.0f + 10.0f;
        float right = rightButton - 10.0f;
        float available = (right - left) * view.h;
        String caption = view.P;
        Paint paint = view.E;
        float textWidth = paint.measureText(caption);
        if (available <= 0.0f) {
            return;
        }
        float factor = Math.min(1.0f, available / textWidth);
        float center = view.a((right + left) / 2.0f);
        canvas.save();
        canvas.scale(factor, factor, center, view.b(93.0f));
        wf0.b(canvas, paint, false, view.P, center - (textWidth / 2.0f), view.b(93.0f));
        canvas.restore();
    }

    private static void drawWheel(nk view, Canvas canvas) {
        float centerX = view.a(250.0f);
        float centerY = view.b(229.0f);
        float radius = view.h * 104.0f;
        canvas.drawCircle(centerX, centerY, radius, view.s);
        canvas.drawCircle(centerX, centerY, radius, view.t);
        Paint fill = view.m;
        fill.setColor(OverlayTheme.b(view.z0, 1.0f - view.L0));
        canvas.drawCircle(centerX, centerY, radius, fill);
        double radians = Math.toRadians(view.J0);
        view.v(canvas,
                view.a((((float) Math.sin(radians)) * view.K0 * 104.0f) + 250.0f),
                view.b(229.0f - ((((float) Math.cos(radians)) * view.K0) * 104.0f)));
    }

    private static void drawPreview(nk view, Canvas canvas) {
        Path path = view.w;
        Paint fill = view.m;
        RectF rectF = view.x;
        Paint bitmapPaint = view.q;
        ok settings = view.i;
        canvas.save();
        view.d(path, 370.0f, 125.0f, 157.0f, 144.0f, 12.0f);
        canvas.clipPath(path);
        rectF.set(view.a(370.0f), view.b(125.0f),
                view.a(527.0f), view.b(269.0f));
        fill.setColor(view.v0);
        canvas.drawRect(rectF, fill);
        drawImage(view, canvas, bitmapPaint, rectF);
        int layer = canvas.saveLayerAlpha(rectF,
                Math.round((settings.f / 100.0f) * 255.0f));
        view.k.b(canvas, settings.c, rectF.centerX(), rectF.centerY(),
                view.h * 72.0f, settings.n, settings.g, settings.h);
        canvas.restoreToCount(layer);
        view.i(canvas, 527.0f, 269.0f, 18.0f, 6.0f);
        view.k(canvas, view.S, 384.0f, 133.0f);
        canvas.restore();
    }

    private static void drawImage(nk view, Canvas canvas, Paint paint, RectF rectF) {
        Bitmap bitmap = view.l;
        Rect rect = view.y;
        if (bitmap != null && !bitmap.isRecycled()
                && view.l.getWidth() > 0 && view.l.getHeight() > 0) {
            float width = (223.0f * view.h) / view.l.getWidth();
            int croppedWidth = Math.max(1, Math.min(view.l.getWidth(),
                    Math.round(rectF.width() / width)));
            int croppedHeight = Math.max(1, Math.min(view.l.getHeight(),
                    Math.round(rectF.height() / width)));
            int left = (view.l.getWidth() - croppedWidth) / 2;
            int top = (view.l.getHeight() - croppedHeight) / 2;
            rect.set(left, top, croppedWidth + left, croppedHeight + top);
            canvas.drawBitmap(view.l, rect, rectF, paint);
        }
    }
}
