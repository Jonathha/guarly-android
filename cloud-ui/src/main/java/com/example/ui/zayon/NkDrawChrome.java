package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;

/** Frame, rail, heading and animated toggle drawing in their original order. */
final class NkDrawChrome {

    private NkDrawChrome() {}

    static boolean draw(nk view, Canvas canvas) {
        final long now = SystemClock.uptimeMillis();
        boolean animating = view.M0.computeScrollOffset();
        if (animating) {
            view.O0 = view.M0.getCurrY();
        }
        if (view.N0.computeScrollOffset()) {
            view.P0 = view.N0.getCurrX();
            animating = true;
        }
        if (view.B0 == null) {
            view.onSizeChanged(view.getWidth(), view.getHeight(), 0, 0);
        }
        Path path = view.w;
        Paint paint = view.m;
        view.r(path, 22.0f, 0.0f, 538.0f, 0.0f, 560.0f, 22.0f,
                560.0f, 498.0f, 538.0f, 520.0f, 22.0f, 520.0f,
                0.0f, 498.0f, 0.0f, 22.0f);
        path.close();
        canvas.save();
        canvas.clipPath(path);
        paint.setAlpha(255);
        paint.setShader(view.B0);
        canvas.drawRect(view.a(0.0f), view.b(0.0f),
                view.a(560.0f), view.b(520.0f), paint);
        paint.setShader(null);
        paint.setColor(view.r0);
        canvas.drawRect(view.a(0.0f), view.b(0.0f),
                view.a(112.0f), view.b(520.0f), paint);
        drawRail(view, canvas);
        drawHeading(view, canvas, now);
        return animating | (view.G0 >= 0);
    }

    private static void drawRail(nk view, Canvas canvas) {
        Paint paint = view.m;
        Path path = view.w;
        canvas.save();
        canvas.clipRect(view.a(0.0f), view.b(0.0f),
                view.a(112.0f), view.b(520.0f));
        for (int index = 0; index < qk.i; index++) {
            float top = ((index * 80.0f) + 14.0f) - (view.O0 / view.h);
            if (top + 72.0f < 0.0f || top > 520.0f) {
                continue;
            }
            boolean selected = index == view.i.c;
            paint.setColor(selected ? view.b0 : view.j0);
            view.d(path, 10.0f, top, 92.0f, 72.0f, 12.0f);
            canvas.drawPath(path, paint);
            view.d(path, 11.5f, top + 1.5f, 89.0f, 69.0f, 11.0f);
            paint.setColor(view.n0);
            canvas.drawPath(path, paint);
            if (selected) {
                paint.setColor(view.e0);
                canvas.drawPath(path, paint);
            }
            view.k.b(canvas, index, view.a(56.0f), view.b(top + 36.0f),
                    view.h * 30.0f, selected ? view.i.b() : view.o0,
                    selected ? view.i.g : 0, 0.0f);
        }
        canvas.restore();
    }

    private static void drawHeading(nk view, Canvas canvas, long now) {
        Paint paint = view.m;
        Path path = view.w;
        paint.setColor(view.d0);
        canvas.drawRect(view.a(112.0f), view.b(0.0f),
                view.a(113.0f), view.b(520.0f), paint);
        view.r(path, 134.6397f, 22.0f, 139.6397f, 22.0f, 132.3603f,
                42.0f, 127.3603f, 42.0f);
        path.close();
        paint.setColor(view.b0);
        canvas.drawPath(path, paint);
        wf0.b(canvas, view.z, false, view.I, view.a(146.0f), view.b(32.0f));
        Paint icon = view.o;
        icon.setColor(view.p0);
        float iconSize = view.h * 22.0f;
        OverlayTheme.i(canvas, "restart_alt", view.a(463.0f), view.b(32.0f),
                iconSize, icon);
        drawToggle(view, canvas, now);
    }

    private static void drawToggle(nk view, Canvas canvas, long now) {
        RectF rect = view.x;
        Paint fill = view.m;
        Paint stroke = view.n;
        ok settings = view.i;
        float scale = view.h;
        rect.set(view.a(484.0f), view.b(16.0f),
                view.a(542.0f), view.b(48.0f));
        fill.setColor(settings.b ? view.f0 : view.i0);
        float radius = scale * 16.0f;
        canvas.drawRoundRect(rect, radius, radius, fill);
        float inset = 0.5f * scale;
        rect.inset(inset, inset);
        stroke.setColor(settings.b ? view.b0 : view.l0);
        stroke.setStrokeWidth(scale);
        float innerRadius = 15.5f * scale;
        canvas.drawRoundRect(rect, innerRadius, innerRadius, stroke);
        float interpolation = view.F0;
        long start = view.G0;
        if (start >= 0) {
            float fraction = td1.e((now - start) / 300.0f);
            float previous = view.E0;
            interpolation = (AnimInterpolators.b.getInterpolation(fraction)
                    * (view.F0 - previous)) + previous;
            if (fraction >= 1.0f) {
                view.G0 = -1L;
            }
        }
        fill.setColor(settings.b ? view.b0 : view.p0);
        canvas.drawCircle(view.a(interpolation + 485.0f + 11.0f),
                view.b(32.0f), 11.0f * scale, fill);
    }
}
