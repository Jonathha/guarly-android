package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;

/** The editor's chrome, kept separate from its interaction and state handling. */
final class OverlayEditorChromeDrawing {
    private OverlayEditorChromeDrawing() {}

    static void settingsFooter(ic0 ic0Var3, Canvas canvas, Paint paint12,
                               float fI, float fMax, float f64, int i27, int i28) {
        float f76 = ((fMax + 296.0f) - 14.0f) - 32.0f;
        float f77 = f76 + 16.0f;
        Paint paint30 = ic0Var3.h0;
        OverlayTheme.d(canvas, paint30, "RESET DEFAULT", f64, ic0.o(paint30, f77));
        float f78 = fI + 288.0f;
        int iQ2 = ic0.q(f78, f77, canvas, ic0Var3.n1 == 22);
        paint12.setColor(i27);
        canvas.drawRect(fI + 242.0f, f76, fI + 334.0f, f76 + 32.0f, paint12);
        Paint paint31 = ic0Var3.i0;
        paint31.setColor(i28);
        ic0.c(canvas, paint31, ic0Var3.W0, f78, ic0.o(paint31, f77));
        canvas.restoreToCount(iQ2);
        float f79 = fI + 394.0f;
        int iQ3 = ic0.q(f79, f77, canvas, ic0Var3.n1 == 23);
        ic0Var3.b(canvas, fI + 342.0f, f76, 104.0f, 32.0f, 9.0f, ic0Var3.k0);
        paint31.setColor(ic0Var3.p0);
        ic0.c(canvas, paint31, ic0Var3.X0, f79, ic0.o(paint31, f77));
        canvas.restoreToCount(iQ3);
    }

    static void mainHeader(ic0 view, Canvas canvas, float f80, float f82, float f83, float f84,
                           float f2, float f21, boolean inlineStatus, String status,
                           int statusColor, java.util.List<?> items, int limit) {
        view.l(canvas, "drag_indicator", f84 + f2, f83, 16.0f, view.m0);
        float f85 = f84 + 16.0f + 4.0f;
        Paint paint32 = view.M;
        if (inlineStatus) OverlayEditorTextDrawing.drawFittedStatus(canvas, paint32, status, f85, f83, 150f, statusColor);
        else OverlayTheme.d(canvas, paint32, "MACRO", f85, ic0.o(paint32, f83));
        StringBuilder sb2 = new StringBuilder();
        sb2.append(items.size());
        sb2.append("/");
        sb2.append(limit);
        String string3 = sb2.toString();
        float fMeasureText8 = paint32.measureText("MACRO") + f85 + 4.0f;
        Paint paint33 = view.N;
        if (!inlineStatus) OverlayTheme.d(canvas, paint33, string3, fMeasureText8, ic0.o(paint33, f83));
        float f86 = f80 + 192.0f;
        float f87 = f80 + 224.0f;
        float f88 = f86 + f21;
        int iQ4 = ic0.q(f88, f83, canvas, view.n1 == 1);
        view.b(canvas, f86, f82, 26.0f, 22.0f, 5.0f, view.o0);
        view.l(canvas, "close", f88, f83, 16.0f, view.l0);
        canvas.restoreToCount(iQ4);
        float f89 = f87 + f21;
        int iQ5 = ic0.q(f89, f83, canvas, view.n1 == 2);
        view.b(canvas, f87, f82, 26.0f, 22.0f, 5.0f, view.k0);
        view.l(canvas, "check", f89, f83, 16.0f, view.p0);
        canvas.restoreToCount(iQ5);
    }

    static void sizePrefix(ic0 ic0Var, Canvas canvas, Paint paint17,
                           float f80, float f81, float f84, float f98, float f99) {
        OverlayTheme.d(canvas, paint17, ic0Var.j1, f84, OverlayTheme.c(paint17, false, pj.d(paint17, false, 2.0f, f81 + 131.0f)));
        float f100 = f80 + 28.0f;
        int iQ9 = ic0.q(f100, f99, canvas, ic0Var.n1 == 8);
        ic0Var.b(canvas, f84, f98, 28.0f, 28.0f, 6.0f, ic0Var.o0);
        ic0Var.l(canvas, "remove", f100, f99, 16.0f, ic0Var.l0);
        canvas.restoreToCount(iQ9);
    }

    static void sizeRange(ic0 ic0Var, Canvas canvas, float f80, float f98, float f99,
                          int i36, float f102, Paint paint35) {
        ic0Var.w(canvas, f80 + 48.0f, f99, 128.0f, 6.0f, 3.0f, 11.0f, (i36 - 40) / 80.0f, 0.0f);
        float f101 = f80 + 196.0f;
        int iQ10 = ic0.q(f101, f99, canvas, ic0Var.n1 == 9);
        ic0Var.b(canvas, f80 + 182.0f, f98, 28.0f, 28.0f, 6.0f, ic0Var.o0);
        ic0Var.l(canvas, "add", f101, f99, 16.0f, ic0Var.l0);
        canvas.restoreToCount(iQ10);
        String str15 = i36 + "dp";
        OverlayTheme.d(canvas, paint35, str15, f102 - paint35.measureText(str15), ic0.o(paint35, f99));
    }

    static void visibilityRow(ic0 ic0Var, Canvas canvas3, Paint paint17, Paint paint35,
                              float f81, float f84, float f102) {
        OverlayTheme.d(canvas3, paint17, ic0Var.i1, f84, OverlayTheme.c(paint17, false, pj.d(paint17, false, 2.0f, f81 + 180.0f)));
        float f103 = f81 + 198.0f;
        ic0Var.w(canvas3, f84, f103, 200.0f, 6.0f, 3.0f, 11.0f, ic0Var.E / 100.0f, 0.0f);
        String strM2 = b60.m(ic0Var.E, "%", new StringBuilder());
        OverlayTheme.d(canvas3, paint35, strM2, f102 - paint35.measureText(strM2), ic0.o(paint35, f103));
    }

    static void statusBadge(ic0 view, Canvas canvas3, Paint paint3, float[] statusPosition,
                            String status, float statusWidth, int statusColor) {
        float sx = statusPosition[0], sy = statusPosition[1];
        paint3.setColor(statusColor);
        canvas3.drawPath(view.d(sx, sy, statusWidth, 26.5f, 6f), paint3);
        OverlayEditorTextDrawing.drawFittedStatus(canvas3, view.j0, status, sx+14f, sy+13.25f,
                Math.max(1f,statusWidth-28f), view.B ? view.j0.getColor() : view.h.e0);
    }
}
