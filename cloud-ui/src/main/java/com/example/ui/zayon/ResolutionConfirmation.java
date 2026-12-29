package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

final class ResolutionConfirmation {
    static void draw(
            OverlayResolutionView panel,
            Canvas canvas,
            Paint fillPaint,
            Paint strokePaint,
            RectF rectF,
            Path path,
            Paint iconPaint,
            int accent,
            int onAccent) {
        tt1 status = panel.validationStatus;
        boolean isWarn = status.h == 1;
        int yellow = panel.colorYellow;
        int headerAccent = isWarn ? yellow : accent;
        canvas.drawColor(panel.colorDim70);

        float cardX = panel.toConfirmCardX(0.0f);
        float cardY = panel.toConfirmCardY(0.0f);
        float scale = panel.uiScale;
        OverlayResolutionView.buildChamferedRectPath(path, cardX, cardY, scale * 620.0f, scale * 420.0f, scale * 20.0f);
        fillPaint.setShader(new LinearGradient(0.0f, panel.toConfirmCardY(0.0f), 0.0f, panel.toConfirmCardY(420.0f),
                panel.colorConfirmCardTop, panel.colorConfirmCardBottom, Shader.TileMode.CLAMP));
        canvas.drawPath(path, fillPaint);
        fillPaint.setShader(null);

        float inset = panel.uiScale * 0.75f;
        float scale2 = panel.uiScale;
        float twiceInset = inset * 2.0f;
        OverlayResolutionView.buildChamferedRectPath(path, panel.toConfirmCardX(0.0f) + inset, panel.toConfirmCardY(0.0f)
                + inset, (620.0f * scale2) - twiceInset, (scale2 * 420.0f) - twiceInset, (scale2 * 20.0f) - (inset * 0.6f));
        strokePaint.setColor(isWarn ? panel.colorYellow70 : accent);
        strokePaint.setStrokeWidth(panel.uiScale * 1.5f);
        canvas.drawPath(path, strokePaint);

        float hexX = panel.toConfirmCardX(30.0f);
        float hexY = panel.toConfirmCardY(26.125f);
        float scale3 = panel.uiScale;
        OverlayTheme.h(path, hexX, hexY, scale3 * 50.0f, scale3 * 44.0f);
        fillPaint.setColor(headerAccent);
        canvas.drawPath(path, fillPaint);

        float hexInset = panel.uiScale * 1.5f;
        float scale4 = panel.uiScale;
        float hexDouble = hexInset * 2.0f;
        OverlayTheme.h(path, panel.toConfirmCardX(30.0f) + hexInset, panel.toConfirmCardY(26.125f) + hexInset, (50.0f * scale4) - hexDouble, (scale4 * 44.0f) - hexDouble);
        fillPaint.setColor(panel.colorConfirmHexInner);
        canvas.drawPath(path, fillPaint);

        iconPaint.setColor(headerAccent);
        OverlayTheme.i(canvas, isWarn ? "warning" : "aspect_ratio", panel.toConfirmCardX(55.0f), panel.toConfirmCardY(48.125f), panel.uiScale * 22.0f, iconPaint);
        OverlayTheme.d(canvas, panel.confirmTitlePaint, panel.confirmTitleText,
                panel.toConfirmCardX(94.0f), pj.c(panel.confirmTitlePaint, 0.992f, panel.toConfirmCardY(26.0f)));
        OverlayTheme.d(canvas, panel.confirmSubtitlePaint, panel.confirmSubtitleText,
                panel.toConfirmCardX(94.0f), pj.c(panel.confirmSubtitlePaint, 0.992f, panel.toConfirmCardY(54.0f)));

        rectF.set(panel.toConfirmCardX(30.0f), panel.toConfirmCardY(88.25f), panel.toConfirmCardX(590.0f), panel.toConfirmCardY(149.25f));
        fillPaint.setColor(panel.colorWhite04);
        float cmpBoxRadius = panel.uiScale * 12.0f;
        canvas.drawRoundRect(rectF, cmpBoxRadius, cmpBoxRadius, fillPaint);
        float cmpBoxHalfStroke = panel.uiScale * 0.5f;
        rectF.inset(cmpBoxHalfStroke, cmpBoxHalfStroke);
        strokePaint.setColor(panel.colorWhite08);
        strokePaint.setStrokeWidth(panel.uiScale);
        float cmpBoxInnerRadius = panel.uiScale * 11.5f;
        canvas.drawRoundRect(rectF, cmpBoxInnerRadius, cmpBoxInnerRadius, strokePaint);

        OverlayTheme.d(canvas, panel.compareLabelPaint, panel.currentLabelText, panel.toConfirmCardX(47.0f),
                pj.c(panel.compareLabelPaint, 0.992f, panel.toConfirmCardY(101.25f)));
        OverlayTheme.d(canvas, panel.currentResolutionPaint, panel.bridge.a(), panel.toConfirmCardX(47.0f),
                OverlayTheme.c(panel.currentResolutionPaint, true, panel.toConfirmCardY(116.25f)));
        OverlayTheme.d(canvas, panel.compareLabelPaint, panel.newLabelText, panel.toConfirmCardX(573.0f) - panel.compareLabelPaint.measureText(panel.newLabelText),
                pj.c(panel.compareLabelPaint, 0.992f, panel.toConfirmCardY(101.25f)));
        String targetText = panel.formatTargetResolution();
        OverlayTheme.d(canvas, panel.newResolutionPaint, targetText, panel.toConfirmCardX(573.0f) - panel.newResolutionPaint.measureText(targetText),
                OverlayTheme.c(panel.newResolutionPaint, true, panel.toConfirmCardY(116.25f)));
        iconPaint.setColor(accent);
        OverlayTheme.i(canvas, "arrow_forward", panel.toConfirmCardX(310.0f), panel.toConfirmCardY(118.75f), panel.uiScale * 22.0f, iconPaint);

        for (int row = 0; row < 3; row++) {
            float rowY = (row * 27.5f) + 163.25f;
            String stepNum = String.valueOf(row + 1);
            OverlayTheme.d(canvas, panel.stepNumberPaint, stepNum, panel.toConfirmCardX(30.0f),
                    OverlayResolutionView.computeTextBaselineY(panel.stepNumberPaint, true, panel.toConfirmCardY(rowY), panel.uiScale * 19.5f));
            float curX = (panel.uiScale * 10.0f) + panel.stepNumberPaint.measureText(stepNum) + panel.toConfirmCardX(30.0f);
            String[] parts = panel.confirmStepParts[row];
            for (int col = 0; col < parts.length; col++) {
                Paint partPaint = col % 2 == 1 ? panel.stepEmphasisPaint : panel.stepTextPaint;
                OverlayTheme.d(canvas, partPaint, parts[col], curX, OverlayResolutionView.computeTextBaselineY(partPaint,
                        false, panel.toConfirmCardY(rowY), panel.uiScale * 19.5f));
                curX += partPaint.measureText(parts[col]);
            }
        }

        if (isWarn) {
            rectF.set(panel.toConfirmCardX(30.0f), panel.toConfirmCardY(249.75f), panel.toConfirmCardX(590.0f), panel.toConfirmCardY(285.75f));
            fillPaint.setColor(panel.colorYellow08);
            float warnBoxRadius = panel.uiScale * 10.0f;
            canvas.drawRoundRect(rectF, warnBoxRadius, warnBoxRadius, fillPaint);
            float warnInset = panel.uiScale * 0.5f;
            rectF.inset(warnInset, warnInset);
            strokePaint.setColor(panel.colorYellow35);
            strokePaint.setStrokeWidth(panel.uiScale);
            float warnBoxInnerRadius = panel.uiScale * 9.5f;
            canvas.drawRoundRect(rectF, warnBoxInnerRadius, warnBoxInnerRadius, strokePaint);
            float warnMidY = panel.toConfirmCardY(267.75f);
            iconPaint.setColor(yellow);
            OverlayTheme.i(canvas, "warning", panel.toConfirmCardX(52.0f), warnMidY, panel.uiScale * 18.0f, iconPaint);
            float warnTextX = panel.toConfirmCardX(69.0f);
            OverlayResolutionView.drawTextCenteredVertically(canvas, panel.confirmWarningTextPaint, false,
                    OverlayResolutionView.ellipsizeToWidth(panel.confirmWarningTextPaint, (String) status.j, panel.toConfirmCardX(577.0f) - warnTextX), warnTextX, warnMidY);
        }
    }
}
