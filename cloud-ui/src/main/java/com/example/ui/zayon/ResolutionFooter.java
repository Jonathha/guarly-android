package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.Locale;

final class ResolutionFooter {
    static boolean draw(
            OverlayResolutionView panel,
            Canvas canvas,
            long now,
            Paint fillPaint,
            Paint strokePaint,
            Paint iconPaint,
            int accent,
            boolean animating,
            float dpiBoxAlpha,
            InterpolatedFloat dpiAlphaTween) {
        Path path = panel.shapePath;
        int white10 = panel.colorWhite10;
        int mute = panel.colorTextMute;
        int borderAccent35 = panel.colorAccent35;
        RectF rectF = panel.tempRect;

        OverlayTheme.d(canvas, panel.sectionLabelPaint, panel.dpiLabelText, panel.toPanelX(34.0f),
                OverlayTheme.c(panel.sectionLabelPaint, false, panel.toPanelY(330.45f)));
        String dpiRangeHint = Math.min(380, panel.baseDisplayInfo.c) + " – 800";
        OverlayTheme.d(canvas, panel.dpiRangeHintPaint, dpiRangeHint,
                panel.toPanelX(368.22223f) - panel.dpiRangeHintPaint.measureText(dpiRangeHint),
                OverlayTheme.c(panel.dpiRangeHintPaint, true, panel.toPanelY(330.725f)));

        int dpiSave = canvas.saveLayerAlpha(panel.toPanelX(34.0f) - 1.0f, panel.toPanelY(354.75f) - 1.0f,
                panel.toPanelX(368.22223f) + 1.0f, panel.toPanelY(412.75f)
                + 1.0f, Math.round(dpiBoxAlpha * 255.0f));
        panel.drawInputBox(canvas, 34.0f, 354.75f, 334.22223f,
                panel.autoDpiEnabled ? white10 : borderAccent35);
        float dpiCenterY = panel.toPanelY(383.75f);
        iconPaint.setColor(panel.colorTextDim);
        OverlayTheme.i(canvas, panel.autoDpiEnabled ? "lock" : "edit",
                panel.toPanelX(62.0f), dpiCenterY, 20.0f * panel.uiScale, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.unitTextPaint, false,
                "dpi", panel.toPanelX(350.22223f) - panel.unitTextPaint.measureText("dpi"), dpiCenterY);
        canvas.restoreToCount(dpiSave);

        panel.drawInputBox(canvas, 384.22223f, 354.75f, 417.77777f, white10);
        int curDpi = panel.getEffectiveDpi();
        String dpiSub = panel.autoDpiEnabled ? String.format(Locale.US,
                panel.dpiAutoFormatText, Integer.valueOf(curDpi)) : panel.dpiManualText;
        OverlayTheme.d(canvas, panel.dpiToggleTitlePaint, panel.useRecommendedDpiText,
                panel.toPanelX(402.22223f), pj.c(panel.dpiToggleTitlePaint, 0.992f, panel.toPanelY(366.175f)));
        OverlayTheme.d(canvas, panel.dpiToggleSubtitlePaint, dpiSub, panel.toPanelX(402.22223f),
                pj.c(panel.dpiToggleSubtitlePaint, 0.992f, panel.toPanelY(386.375f)));

        InterpolatedFloat swColorTween = panel.dpiSwitchColorTween;
        float swColor = swColorTween.a(now);
        InterpolatedFloat swThumbTween = panel.dpiSwitchThumbTween;
        float swThumb = swThumbTween.a(now);
        rectF.set(panel.toPanelX(736.0f), panel.toPanelY(368.75f),
                panel.toPanelX(788.0f), panel.toPanelY(398.75f));
        fillPaint.setColor(hd.n(swColor, panel.colorWhite06, panel.colorAccent25));
        float pillR = panel.uiScale * 15.0f;
        canvas.drawRoundRect(rectF, pillR, pillR, fillPaint);
        float pillInset = panel.uiScale * 0.5f;
        rectF.inset(pillInset, pillInset);
        strokePaint.setColor(hd.n(swColor, panel.colorWhite14, accent));
        strokePaint.setStrokeWidth(panel.uiScale);
        float pillInnerR = panel.uiScale * 14.5f;
        canvas.drawRoundRect(rectF, pillInnerR, pillInnerR, strokePaint);
        fillPaint.setColor(hd.n(swColor, mute, accent));
        canvas.drawCircle(panel.toPanelX(737.0f + (swThumb * 22.0f) + 3.0f
                + 11.0f), panel.toPanelY(383.75f), panel.uiScale * 11.0f, fillPaint);
        animating |= dpiAlphaTween.b() || swColorTween.b() || swThumbTween.b();

        OverlayTheme.d(canvas, panel.keepResolutionTitlePaint, panel.keepResolutionTitleText,
                panel.toPanelX(34.0f), pj.c(panel.keepResolutionTitlePaint, 0.992f, panel.toPanelY(459.4f)));
        OverlayTheme.d(canvas, panel.keepResolutionSubtitlePaint,
                OverlayResolutionView.ellipsizeToWidth(panel.keepResolutionSubtitlePaint,
                panel.keepResolutionSubtitleText, panel.uiScale * 300.0f), panel.toPanelX(34.0f),
                pj.c(panel.keepResolutionSubtitlePaint, 0.992f, panel.toPanelY(478.3f)));

        panel.drawFooterSecondaryButton(canvas, 346.0f);
        float footerIconSize = panel.uiScale * 18.0f;
        float footerGap = panel.uiScale * 6.0f;
        float footerPlus = footerIconSize + footerGap;
        float resetStartX = panel.toPanelX(412.0f) - ((panel.secondaryButtonTextPaint.measureText(panel.resetText)
                + footerPlus) / 2.0f);
        iconPaint.setColor(panel.colorTextSoft);
        float footerHalfIcon = footerIconSize / 2.0f;
        OverlayTheme.i(canvas, "restart_alt", resetStartX + footerHalfIcon,
                panel.toPanelY(476.0f), footerIconSize, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.secondaryButtonTextPaint,
                false, panel.resetText, resetStartX + footerIconSize + footerGap, panel.toPanelY(476.0f));

        panel.drawFooterSecondaryButton(canvas, 490.0f);
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.secondaryButtonTextPaint, false, panel.cancelText,
                panel.toPanelX(556.0f) - (panel.secondaryButtonTextPaint.measureText(panel.cancelText) / 2.0f),
                panel.toPanelY(476.0f));

        InterpolatedFloat saveDisableTween = panel.saveDisabledTween;
        float saveDisable = saveDisableTween.a(now);
        int saveLayer = canvas.saveLayerAlpha(panel.toPanelX(634.0f) - 1.0f, panel.toPanelY(452.0f) - 1.0f,
                panel.toPanelX(802.0f) + 1.0f, panel.toPanelY(500.0f) + 1.0f,
                Math.round((1.0f - (saveDisable * 0.5f)) * 255.0f));
        panel.buildFooterButtonPath(path, 634.0f, 168.0f, 12.0f, 0.0f);
        fillPaint.setColor(hd.n(saveDisable, accent, borderAccent35));
        canvas.drawPath(path, fillPaint);
        float saveStartX = panel.toPanelX(718.0f) - ((footerPlus
                + panel.primaryButtonTextPaint.measureText(panel.saveText)) / 2.0f);
        iconPaint.setColor(panel.colorOnAccent);
        OverlayTheme.i(canvas, "check", saveStartX + footerHalfIcon,
                panel.toPanelY(476.0f), footerIconSize, iconPaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas, panel.primaryButtonTextPaint,
                false, panel.saveText, saveStartX + footerIconSize + footerGap, panel.toPanelY(476.0f));
        canvas.restoreToCount(saveLayer);

        boolean anyAnimating = saveDisableTween.b() | animating;

        return anyAnimating;
    }
}
