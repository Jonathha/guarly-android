package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

final class ResolutionText {
    static void drawTextCenteredVertically(
            Canvas canvas,
            Paint paint,
            boolean isNumericText,
            String text,
            float x,
            float centerY) {
        OverlayTheme.d(canvas, paint, text, x, OverlayTheme.c(paint,
                isNumericText, pj.d(paint, isNumericText, 2.0f, centerY)));
    }

    static String ellipsizeToWidth(
            Paint paint,
            String text,
            float maxWidth) {
        return paint.measureText(text) <= maxWidth ? text
                : text.substring(0, paint.breakText(text,
                true, Math.max(0.0f, maxWidth - paint.measureText("…")),
                null)).concat("…");
    }

    static float computeTextBaselineY(
            Paint paint,
            boolean isNumericText,
            float top,
            float lineHeight) {
        float textSize = paint.getTextSize();
        return ((lineHeight - ((isNumericText ? 1.0f : 1.3f) * textSize)) / 2.0f)
                + top + ((isNumericText ? 0.79f : 0.992f) * textSize);
    }

    static void rebuildPaints(OverlayResolutionView panel) {
        OverlayTheme theme = panel.theme;
        float s = panel.uiScale;
        int textColor = panel.colorText;
        panel.titlePaint = OverlayTheme.l(theme.m, 22.0f, 0.0f, textColor, s);
        panel.warningTextPaint = OverlayTheme.l(theme.j,
                12.5f, 0.0f, panel.colorWarnText, panel.uiScale);
        Typeface reg = theme.j;
        int dimColor = panel.colorTextDim;
        panel.sectionLabelPaint = OverlayTheme.l(reg,
                11.0f, 0.24f, dimColor, panel.uiScale);
        panel.presetHintPaint = OverlayTheme.l(reg,
                11.0f, 0.0f, dimColor, panel.uiScale);
        int hiColor = panel.colorTextHigh;
        panel.presetNamePaint = OverlayTheme.l(theme.l,
                13.0f, 0.0f, hiColor, panel.uiScale);
        int muteColor = panel.colorTextMute;
        panel.presetSubtitlePaint = OverlayTheme.l(theme.n,
                11.0f, 0.0f, muteColor, panel.uiScale);
        panel.dimensionLabelPaint = OverlayTheme.l(reg,
                11.0f, 0.2f, dimColor, panel.uiScale);
        panel.unitTextPaint = OverlayTheme.l(reg,
                12.0f, 0.0f, dimColor, panel.uiScale);
        int softColor = panel.colorTextSoft;
        panel.aspectRatioLabelPaint = OverlayTheme.l(theme.o,
                13.0f, 0.0f, softColor, panel.uiScale);
        panel.statusTitlePaint = OverlayTheme.l(theme.l,
                12.5f, 0.0f, panel.colorGreen, panel.uiScale);
        panel.statusDetailPaint = OverlayTheme.l(reg,
                12.0f, 0.0f, muteColor, panel.uiScale);
        panel.dpiRangeHintPaint = OverlayTheme.l(theme.n,
                11.0f, 0.0f, dimColor, panel.uiScale);
        panel.dpiToggleTitlePaint = OverlayTheme.l(theme.l,
                14.0f, 0.0f, hiColor, panel.uiScale);
        panel.dpiToggleSubtitlePaint = OverlayTheme.l(reg,
                11.5f, 0.0f, muteColor, panel.uiScale);
        panel.keepResolutionTitlePaint = OverlayTheme.l(theme.l,
                13.0f, 0.0f, hiColor, panel.uiScale);
        panel.keepResolutionSubtitlePaint = OverlayTheme.l(reg,
                11.0f, 0.0f, muteColor, panel.uiScale);
        panel.secondaryButtonTextPaint = OverlayTheme.l(theme.l,
                14.0f, 0.0f, softColor, panel.uiScale);
        int onAccentColor = panel.colorOnAccent;
        panel.primaryButtonTextPaint = OverlayTheme.l(theme.m,
                14.0f, 0.0f, onAccentColor, panel.uiScale);
        panel.confirmTitlePaint = OverlayTheme.l(theme.m,
                20.0f, 0.0f, textColor, panel.uiScale);
        panel.confirmSubtitlePaint = OverlayTheme.l(reg,
                12.5f, 0.0f, muteColor, panel.uiScale);
        panel.compareLabelPaint = OverlayTheme.l(reg,
                10.0f, 0.2f, dimColor, panel.uiScale);
        panel.currentResolutionPaint = OverlayTheme.l(theme.p,
                16.0f, 0.0f, softColor, panel.uiScale);
        int accentColor = panel.colorAccent;
        panel.newResolutionPaint = OverlayTheme.l(theme.p,
                16.0f, 0.0f, accentColor, panel.uiScale);
        panel.stepTextPaint = OverlayTheme.l(reg,
                13.0f, 0.0f, softColor, panel.uiScale);
        panel.stepEmphasisPaint = OverlayTheme.l(theme.m,
                13.0f, 0.0f, softColor, panel.uiScale);
        panel.stepNumberPaint = OverlayTheme.l(theme.p,
                13.0f, 0.0f, accentColor, panel.uiScale);
        panel.confirmWarningTextPaint = OverlayTheme.l(reg,
                12.5f, 0.0f, panel.colorYellow, panel.uiScale);
        panel.riskAckLabelPaint = OverlayTheme.l(reg,
                13.0f, 0.0f, hiColor, panel.uiScale);
        panel.confirmCancelTextPaint = OverlayTheme.l(theme.l,
                14.0f, 0.0f, softColor, panel.uiScale);
        panel.previewTitlePaint = OverlayTheme.l(theme.m,
                15.0f, 0.0f, textColor, panel.uiScale);
        panel.previewSubtitlePaint = OverlayTheme.l(theme.n,
                12.0f, 0.0f, muteColor, panel.uiScale);
        panel.countdownNumberPaint = OverlayTheme.l(theme.p,
                20.0f, 0.0f, accentColor, panel.uiScale);
        panel.revertButtonTextPaint = OverlayTheme.l(theme.m,
                13.0f, 0.0f, panel.colorCoral, panel.uiScale);
        panel.keepButtonTextPaint = OverlayTheme.l(theme.m,
                13.0f, 0.0f, onAccentColor, panel.uiScale);
        if (panel.widthEditText != null) {
            panel.styleEditText(panel.widthEditText);
            panel.styleEditText(panel.heightEditText);
            panel.styleEditText(panel.dpiEditText);
        }
    }
}
