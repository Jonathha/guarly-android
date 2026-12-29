package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

/** Draws the existing warning card; the view owns all access and status decisions. */
final class SensitivityPanelWarningRenderer {
    private static final float DETAIL_WIDTH = 308.0f;

    private SensitivityPanelWarningRenderer() {}

    static void backdrop(TouchSensitivityPanelView view, Canvas canvas, OverlayTheme theme) {
        view.b(canvas, 390.0f, 160.0f, 380.0f, 104.0f, 14.0f, theme.z);
    }

    static void outline(TouchSensitivityPanelView view, Canvas canvas, Path path,
            Paint paintStroke, Paint paintIcon, float fWarnScale, int warningColor, boolean awaitingAccess) {
        paintStroke.setColor(warningColor);
        paintStroke.setStrokeWidth(fWarnScale * 1.5f);
        paintStroke.setMaskFilter(null);
        view.c(390.75f, 160.75f, 378.5f, 102.5f, 13.25f);
        canvas.drawPath(path, paintStroke);
        paintIcon.setColor(warningColor);
        if (!awaitingAccess) OverlayTheme.i(canvas, "warning", view.m(418.0f), view.n(180.0f), fWarnScale * 20.0f, paintIcon);
    }

    static void status(TouchSensitivityPanelView view, Canvas canvas, String status) {
        OverlayTheme.d(canvas, view.d0, status, view.m(436.0f), OverlayTheme.c(view.d0, true, view.n(172.0f)));
    }

    static void fittedTitle(TouchSensitivityPanelView view, Canvas canvas, String unsupportedTitle, float fWarnScale) {
        float width = DETAIL_WIDTH * fWarnScale;
        float oldScale = view.d0.getTextScaleX();
        float measured = view.d0.measureText(unsupportedTitle);
        if (measured > width) view.d0.setTextScaleX(oldScale * width / measured);
        OverlayTheme.d(canvas, view.d0, unsupportedTitle, view.m(436.0f), OverlayTheme.c(view.d0, true, view.n(172.0f)));
        view.d0.setTextScaleX(oldScale);
    }

    static StaticLayout detailLayout(String detail, Paint paint, float scale) {
        TextPaint text = new TextPaint(paint);
        return StaticLayout.Builder.obtain(detail, 0, detail.length(), text,
                Math.max(1, Math.round(DETAIL_WIDTH * scale)))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(2).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
    }

    static void drawDetail(TouchSensitivityPanelView view, Canvas canvas, StaticLayout detail) {
        canvas.save();
        canvas.translate(view.m(436.0f), view.n(191.25f));
        detail.draw(canvas);
        canvas.restore();
    }

    static void accessText(TouchSensitivityPanelView view, Canvas canvas) {
        OverlayTheme.d(canvas, view.d0, view.J0, view.m(436.0f), OverlayTheme.c(view.d0, true, view.n(172.0f)));
        OverlayTheme.d(canvas, view.e0, view.K0, view.m(436.0f), OverlayTheme.c(view.e0, false, view.n(191.25f)));
    }

    static void button(TouchSensitivityPanelView view, Canvas canvas, Paint paintFill,
            String warningAction, float fWarnScale, int iWarn) {
        float fBtnW = (24.0f * fWarnScale) + view.f0.measureText(warningAction);
        float fBtnH = 26.0f * fWarnScale;
        float fBtnL = view.m(756.0f) - fBtnW;
        float fBtnT = view.n(250.0f) - fBtnH;
        paintFill.setColor(iWarn);
        RectF rectFBtn = new RectF(fBtnL, fBtnT, fBtnW + fBtnL, fBtnT + fBtnH);
        float fBtnR = fWarnScale * 6.0f;
        canvas.drawRoundRect(rectFBtn, fBtnR, fBtnR, paintFill);
        OverlayTheme.d(canvas, view.f0, warningAction, (fWarnScale * 12.0f) + fBtnL,
                pj.c(view.f0, 0.79f, pj.d(view.f0, true, 2.0f, (fBtnH / 2.0f) + fBtnT)));
    }
}
