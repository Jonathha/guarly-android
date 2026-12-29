package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

final class ResolutionCountdown {
    static void draw(OverlayResolutionView panel, Canvas canvas, long now, Paint fillPaint,
            Paint strokePaint, RectF rectF, Path path, Paint iconPaint, int accent, int onAccent) {
        float barX = panel.toPreviewBarX(0.0f);
        float barY = panel.toPreviewBarY(0.0f);
        float scale = panel.uiScale;
        OverlayResolutionView.buildChamferedRectPath(path, barX, barY, scale * 560.0f, scale * 76.0f, scale * 14.0f);
        fillPaint.setColor(panel.colorPreviewBar);
        canvas.drawPath(path, fillPaint);

        float barInset = panel.uiScale * 0.75f;
        float scale2 = panel.uiScale;
        float barDoubleInset = barInset * 2.0f;
        OverlayResolutionView.buildChamferedRectPath(path, panel.toPreviewBarX(0.0f) + barInset, panel.toPreviewBarY(0.0f)
                + barInset, (560.0f * scale2) - barDoubleInset, (76.0f * scale2) - barDoubleInset, (scale2 * 14.0f) - (barInset * 0.6f));
        strokePaint.setColor(accent);
        strokePaint.setStrokeWidth(panel.uiScale * 1.5f);
        canvas.drawPath(path, strokePaint);

        float dialY = panel.toPreviewBarY(38.0f);
        float dialX = panel.toPreviewBarX(39.0f);
        InterpolatedFloat warnColorTween = panel.countdownWarnTween;
        int coral = panel.colorCoral;
        int dialColor = hd.n(warnColorTween.a(now), accent, coral);
        strokePaint.setStrokeWidth(panel.uiScale * 3.0f);
        strokePaint.setColor(panel.colorAccent15);
        canvas.drawCircle(dialX, dialY, panel.uiScale * 21.0f, strokePaint);

        InterpolatedFloat arcTween = panel.countdownArcTween;
        float sweepAngle = (1.0f - (arcTween.a(now) / 131.9f)) * 360.0f;
        if (sweepAngle > 0.0f) {
            strokePaint.setColor(dialColor);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            float dialRadius = panel.uiScale * 21.0f;
            rectF.set(dialX - dialRadius, dialY - dialRadius, dialX + dialRadius, dialY + dialRadius);
            canvas.drawArc(rectF, -90.0f, sweepAngle, false, strokePaint);
            strokePaint.setStrokeCap(Paint.Cap.BUTT);
        }

        panel.countdownNumberPaint.setColor(dialColor);
        String secText = String.valueOf(panel.countdownSecondsLeft);
        OverlayTheme.d(canvas, panel.countdownNumberPaint, secText, dialX - (panel.countdownNumberPaint.measureText(secText) / 2.0f),
                OverlayTheme.c(panel.countdownNumberPaint, true, pj.d(panel.countdownNumberPaint, true, 2.0f, dialY)));
        OverlayTheme.d(canvas, panel.previewTitlePaint, panel.previewTitleText,
                panel.toPreviewBarX(78.0f), pj.c(panel.previewTitlePaint, 0.992f, panel.toPreviewBarY(19.75f)));
        String previewSub = panel.formatTargetResolution() + panel.previewSubtitleText;
        OverlayTheme.d(canvas, panel.previewSubtitlePaint, OverlayResolutionView.ellipsizeToWidth(panel.previewSubtitlePaint, previewSub,
                panel.toPreviewBarX(256.0f) - panel.toPreviewBarX(78.0f)), panel.toPreviewBarX(78.0f),
                OverlayTheme.c(panel.previewSubtitlePaint, true, panel.toPreviewBarY(41.25f)));

        panel.buildPreviewBarButtonPath(270.0f, 124.0f, 11.0f, 0.0f);
        fillPaint.setColor(coral);
        canvas.drawPath(path, fillPaint);
        panel.buildPreviewBarButtonPath(270.0f, 124.0f, 10.0f, 1.5f);
        fillPaint.setColor(panel.colorCoralInk);
        canvas.drawPath(path, fillPaint);

        float btnIconSize = panel.uiScale * 18.0f;
        float btnGap = panel.uiScale * 6.0f;
        float btnIconPlusGap = btnIconSize + btnGap;
        float revertStartX = panel.toPreviewBarX(332.0f) - ((panel.revertButtonTextPaint.measureText(panel.revertText) + btnIconPlusGap) / 2.0f);
        iconPaint.setColor(coral);
        float halfIcon = btnIconSize / 2.0f;
        OverlayTheme.i(canvas, "undo", revertStartX + halfIcon, dialY, btnIconSize, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.revertButtonTextPaint, false, panel.revertText, revertStartX + btnIconSize + btnGap, dialY);

        panel.buildPreviewBarButtonPath(408.0f, 140.0f, 11.0f, 0.0f);
        fillPaint.setColor(accent);
        canvas.drawPath(path, fillPaint);
        float keepStartX = panel.toPreviewBarX(478.0f) - ((btnIconPlusGap + panel.keepButtonTextPaint.measureText(panel.keepText)) / 2.0f);
        iconPaint.setColor(onAccent);
        OverlayTheme.i(canvas, "check", keepStartX + halfIcon, dialY, btnIconSize, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.keepButtonTextPaint, false, panel.keepText, keepStartX + btnIconSize + btnGap, dialY);

        if (!arcTween.b() && !warnColorTween.b()) {
            return;
        }

        panel.postInvalidateOnAnimation();
    }

    static void drawInputBox(
            OverlayResolutionView panel,
            Canvas canvas,
            float x,
            float y,
            float width,
            int borderColor) {
        float px = panel.toPanelX(x);
        float py = panel.toPanelY(y);
        float scale = panel.uiScale;
        Path path = panel.shapePath;
        OverlayResolutionView.buildChamferedRectPath(path, px, py, width * scale, 58.0f * scale, 10.0f * scale);
        Paint paint = panel.fillPaint;
        paint.setColor(borderColor);
        canvas.drawPath(path, paint);
        float inset = panel.uiScale * 1.5f;
        float doubleInset = inset * 2.0f;
        OverlayResolutionView.buildChamferedRectPath(path, panel.toPanelX(x) + inset, panel.toPanelY(y)
                + inset, (width * scale) - doubleInset, (58.0f * scale) - doubleInset, scale * 9.0f);
        paint.setColor(panel.colorOverlayHex);
        canvas.drawPath(path, paint);
    }

    static void drawDimensionField(
            OverlayResolutionView panel,
            Canvas canvas,
            float x,
            String label) {
        panel.drawInputBox(canvas, x, 226.45f, 296.0f, panel.colorAccent35);
        float centerY = panel.toPanelY(255.45f);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.dimensionLabelPaint, false, label, panel.toPanelX(x + 18.0f), centerY);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.unitTextPaint, false, "px",
                panel.toPanelX((x + 296.0f) - 18.0f) - panel.unitTextPaint.measureText("px"), centerY);
    }
}
