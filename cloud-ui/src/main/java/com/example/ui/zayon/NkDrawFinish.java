package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.Locale;

/** Remaining color readouts, strip and frame borders. */
final class NkDrawFinish {

    private NkDrawFinish() {}

    static void drawReadout(nk view, Canvas canvas) {
        float scale = view.h;
        Paint fill = view.m;
        Paint label = view.A;
        Path path = view.w;
        ok settings = view.i;
        float left = view.a(370.0f);
        float top = view.b(279.0f);
        OverlayTheme.d(canvas, label, view.T, left, pj.c(label, 0.992f, top));
        fill.setColor(view.c0);
        view.d(path, 370.0f, 297.3f, 157.0f, 36.0f, 8.0f);
        canvas.drawPath(path, fill);
        fill.setColor(view.m0);
        canvas.drawCircle(view.a(388.0f), view.b(315.3f), 9.0f * scale, fill);
        fill.setColor(settings.n);
        canvas.drawCircle(view.a(388.0f), view.b(315.3f), 8.0f * scale, fill);
        wf0.b(canvas, view.H, true, String.format(Locale.US, "#%06X",
                Integer.valueOf(settings.n & 16777215)), view.a(404.0f), view.b(315.3f));
        String brightness = Math.round(view.L0 * 100.0f) + "%";
        OverlayTheme.d(canvas, label, view.U, view.a(146.0f),
                pj.c(label, 0.992f, view.b(345.0f)));
        float right = view.a(527.0f);
        Paint value = view.B;
        OverlayTheme.d(canvas, value, brightness, right - value.measureText(brightness),
                OverlayTheme.c(value, true, view.b(345.275f)));
        drawBrightness(view, canvas);
    }

    private static void drawBrightness(nk view, Canvas canvas) {
        float hue = view.J0;
        float[] hsv = view.I0;
        hsv[0] = hue;
        hsv[1] = view.K0;
        hsv[2] = 1.0f;
        int color = Color.HSVToColor(hsv);
        Paint gradient = view.u;
        if (gradient.getShader() == null || color != view.D0) {
            view.D0 = color;
            gradient.setShader(new LinearGradient(view.a(146.0f), 0.0f,
                    view.a(527.0f), 0.0f, view.z0, color, Shader.TileMode.CLAMP));
        }
        RectF rectF = view.x;
        rectF.set(view.a(146.0f), view.b(365.3f), view.a(527.0f), view.b(387.3f));
        float radius = 11.0f * view.h;
        canvas.drawRoundRect(rectF, radius, radius, gradient);
        view.v(canvas, view.a((view.L0 * 359.0f) + 157.0f), view.b(376.3f));
    }

    static void drawColorStrip(nk view, Canvas canvas) {
        float left = view.a(123.0f);
        float top = view.b(456.0f);
        float right = view.a(550.0f);
        float bottom = view.b(512.0f);
        int layer = canvas.saveLayer(left, top, right, bottom, null);
        int count = view.h();
        int customIndex = count - 1;
        Paint fill = view.m;
        float scale = view.h;
        ok settings = view.i;
        for (int index = 0; index < count; index++) {
            float center = (((index * 50.0f) + 131.0f) + 19.0f) - (view.P0 / scale);
            if (center + 30.0f < 123.0f || center - 30.0f > 550.0f) {
                continue;
            }
            boolean custom = index == customIndex;
            boolean selected = view.H0;
            if (!custom) {
                selected = !selected && index == settings.d;
            }
            float width = selected ? 6.0f : 4.0f;
            fill.setColor(selected ? view.b0 : view.k0);
            canvas.drawCircle(view.a(center), view.b(483.0f), (width + 19.0f) * scale, fill);
            fill.setColor(view.w0);
            canvas.drawCircle(view.a(center), view.b(483.0f), scale * 21.0f, fill);
            if (custom) {
                canvas.save();
                canvas.translate(view.a(center), view.b(483.0f));
                canvas.drawCircle(0.0f, 0.0f, scale * 19.0f, view.r);
                canvas.restore();
            } else {
                fill.setColor(index == ok.o ? settings.k : qk.g[index]);
                canvas.drawCircle(view.a(center), view.b(483.0f), scale * 19.0f, fill);
            }
        }
        LinearGradient mask = new LinearGradient(left, 0.0f, right, 0.0f,
                new int[]{-16777216, -16777216, 0}, new float[]{0.0f, 0.88f, 1.0f},
                Shader.TileMode.CLAMP);
        Paint maskPaint = view.p;
        maskPaint.setShader(mask);
        canvas.drawRect(left, top, right, bottom, maskPaint);
        maskPaint.setShader(null);
        canvas.restoreToCount(layer);
    }

    static void drawMarker(NkViewLabels view, Canvas canvas, float f, float f2) {
        float f3 = view.h;
        Paint paint = view.v;
        if (paint != null) {
            canvas.drawCircle(f, (2.0f * f3) + f2, f3 * 11.0f, paint);
        }
        int i = view.A0;
        Paint paint2 = view.m;
        paint2.setColor(i);
        canvas.drawCircle(f, f2, 12.0f * f3, paint2);
        paint2.setColor(view.y0);
        canvas.drawCircle(f, f2, 11.0f * f3, paint2);
        paint2.setColor(view.i.n);
        canvas.drawCircle(f, f2, f3 * 8.0f, paint2);
    }
}
