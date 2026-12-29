package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

final class ResolutionConsent {
    static void draw(
            OverlayResolutionView panel,
            Canvas canvas,
            long now,
            Paint fillPaint,
            Paint strokePaint,
            RectF rectF,
            Path path,
            Paint iconPaint,
            int accent,
            int onAccent) {
        InterpolatedFloat ackTween = panel.riskAckTween;
        float ackProgress = ackTween.a(now);
        rectF.set(panel.toConfirmCardX(30.0f), panel.toConfirmCardY(360.0f),
                panel.toConfirmCardX(52.0f), panel.toConfirmCardY(382.0f));
        fillPaint.setColor(hd.n(ackProgress, accent & 16777215, accent));
        float cbRadius = panel.uiScale * 5.0f;
        canvas.drawRoundRect(rectF, cbRadius, cbRadius, fillPaint);
        float cbInset = panel.uiScale * 0.75f;
        rectF.inset(cbInset, cbInset);
        strokePaint.setColor(hd.n(ackProgress, panel.colorResWhite30, accent));
        strokePaint.setStrokeWidth(panel.uiScale * 1.5f);
        float cbInnerRadius = panel.uiScale * 4.25f;
        canvas.drawRoundRect(rectF, cbInnerRadius, cbInnerRadius, strokePaint);
        if (panel.riskAcknowledged) {
            iconPaint.setColor(onAccent);
            OverlayTheme.i(canvas, "check", panel.toConfirmCardX(41.0f),
                    panel.toConfirmCardY(371.0f), panel.uiScale * 16.0f, iconPaint);
        }
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.riskAckLabelPaint,
                false, panel.riskAckText, panel.toConfirmCardX(62.0f), panel.toConfirmCardY(371.0f));

        panel.buildConfirmButtonPath(288.0f, 120.0f, 12.0f, 0.0f);
        fillPaint.setColor(panel.colorWhite14);
        canvas.drawPath(path, fillPaint);
        panel.buildConfirmButtonPath(288.0f, 120.0f, 11.0f, 1.5f);
        fillPaint.setColor(panel.colorOverlayHex);
        canvas.drawPath(path, fillPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.confirmCancelTextPaint, false, panel.cancelText,
                panel.toConfirmCardX(348.0f) - (panel.confirmCancelTextPaint.measureText(panel.cancelText) / 2.0f),
                panel.toConfirmCardY(371.0f));

        InterpolatedFloat tryTween = panel.trialButtonTween;
        int trySave = canvas.saveLayerAlpha(panel.toConfirmCardX(420.0f) - 1.0f,
                panel.toConfirmCardY(348.0f) - 1.0f,
                panel.toConfirmCardX(590.0f) + 1.0f, panel.toConfirmCardY(394.0f)
                + 1.0f, Math.round(((tryTween.a(now) * 0.6f) + 0.4f) * 255.0f));
        panel.buildConfirmButtonPath(420.0f, 170.0f, 12.0f, 0.0f);
        fillPaint.setColor(accent);
        canvas.drawPath(path, fillPaint);
        float iconSize = panel.uiScale * 18.0f;
        float iconGap = panel.uiScale * 6.0f;
        float tryStartX = panel.toConfirmCardX(505.0f) - (((iconSize + iconGap)
                + panel.primaryButtonTextPaint.measureText(panel.trialButtonText)) / 2.0f);
        iconPaint.setColor(onAccent);
        OverlayTheme.i(canvas, "timer", (iconSize / 2.0f) + tryStartX,
                panel.toConfirmCardY(371.0f), iconSize, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.primaryButtonTextPaint, false,
                panel.trialButtonText, tryStartX + iconSize
                + iconGap, panel.toConfirmCardY(371.0f));
        canvas.restoreToCount(trySave);
        if (!ackTween.b() && !tryTween.b()) {
            return;
        }

        panel.postInvalidateOnAnimation();
    }

    static void drawHexIconBadge(
            OverlayResolutionView panel,
            Canvas canvas,
            float x,
            float y,
            float width,
            float height,
            int accentColor,
            int innerColor,
            String iconName,
            float iconSize) {
        float px = panel.toPanelX(x);
        float py = panel.toPanelY(y);
        float scale = panel.uiScale;
        Path path = panel.shapePath;
        OverlayTheme.h(path, px, py, width * scale, scale * height);
        Paint fillPaint = panel.fillPaint;
        fillPaint.setColor(accentColor);
        canvas.drawPath(path, fillPaint);
        float inset = panel.uiScale * 1.5f;
        float doubleInset = inset * 2.0f;
        OverlayTheme.h(path, panel.toPanelX(x) + inset, panel.toPanelY(y)
                + inset, (width * scale) - doubleInset, (scale * height) - doubleInset);
        fillPaint.setColor(innerColor);
        canvas.drawPath(path, fillPaint);
        Paint iconPaint = panel.iconPaint;
        iconPaint.setColor(accentColor);
        OverlayTheme.i(canvas, iconName, panel.toPanelX((width / 2.0f) + x),
                panel.toPanelY((height / 2.0f) + y), panel.uiScale * iconSize, iconPaint);
    }

    static void drawFooterSecondaryButton(
            OverlayResolutionView panel,
            Canvas canvas,
            float x) {
        Path path = panel.shapePath;
        panel.buildFooterButtonPath(path, x, 132.0f, 12.0f, 0.0f);
        Paint paint = panel.fillPaint;
        paint.setColor(panel.colorWhite14);
        canvas.drawPath(path, paint);
        panel.buildFooterButtonPath(path, x, 132.0f, 11.0f, 1.5f);
        paint.setColor(panel.colorOverlayHex);
        canvas.drawPath(path, paint);
    }
}
