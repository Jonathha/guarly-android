package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import com.example.guarly.cloud.resources.R;

public abstract class ResolutionPalette extends ResolutionMotion {
    public final int colorWhite06, colorWhite10, colorWhite14, colorResWhite30, colorAccent10;
    public final int colorAccent16, colorAccent25, colorAccent35, colorGreen, colorRed;
    public final int colorYellow, colorWarnText, colorPanelTop, colorPanelBottom, colorDim25;
    public final int colorDim70, colorConfirmCardTop, colorConfirmCardBottom;
    public final int colorConfirmHexInner, colorYellow08, colorYellow35, colorYellow70;
    public final int colorPreviewBar, colorAccent15, colorWhite04, colorWhite08, colorAccent;
    public final int colorIce, colorOverlayHex, colorResHexInner, colorText, colorTextHigh;
    public final int colorTextSoft, colorTextDim, colorTextMute, colorCoral, colorCoralInk;
    public final int colorOnAccent;
    public final String keepText, revertText, customPresetSubtitleText, titleText, warningText;
    public final String presetLabelText, presetHintText, resolutionLabelText, widthLabelText;
    public final String heightLabelText, dpiLabelText, dpiAutoFormatText, dpiManualText;
    public final String useRecommendedDpiText, keepResolutionTitleText;
    public final String keepResolutionSubtitleText, resetText, cancelText, saveText;
    public final String confirmTitleText, confirmSubtitleText, currentLabelText, newLabelText;
    public final String riskAckText, trialButtonText, previewTitleText, previewSubtitleText;
    public Paint titlePaint, warningTextPaint, sectionLabelPaint, presetHintPaint;
    public Paint presetNamePaint, presetSubtitlePaint, dimensionLabelPaint, unitTextPaint;
    public Paint aspectRatioLabelPaint, statusTitlePaint, statusDetailPaint, dpiRangeHintPaint;
    public Paint dpiToggleTitlePaint, dpiToggleSubtitlePaint, keepResolutionTitlePaint;
    public Paint keepResolutionSubtitlePaint, secondaryButtonTextPaint, primaryButtonTextPaint;
    public Paint confirmTitlePaint, confirmSubtitlePaint, compareLabelPaint;
    public Paint currentResolutionPaint, newResolutionPaint, stepTextPaint, stepEmphasisPaint;
    public Paint stepNumberPaint, confirmWarningTextPaint, riskAckLabelPaint;
    public Paint confirmCancelTextPaint, previewTitlePaint, previewSubtitlePaint;
    public Paint countdownNumberPaint, revertButtonTextPaint, keepButtonTextPaint;
    public final String[][] confirmStepParts;

    ResolutionPalette(OverlayTheme theme, gt0 baseInfo, int[] currentMetrics, boolean autoDpi, OverlayResolutionBridge bridge) {
        super(theme, baseInfo, currentMetrics, autoDpi, bridge);
        this.colorAccent = resolveColor(R.color.zy_accent);
        this.colorIce = resolveColor(R.color.zy_ice);
        this.colorOverlayHex = resolveColor(R.color.zy_ov_hex);
        this.colorResHexInner = resolveColor(R.color.zy_res_hex_in);
        this.colorText = resolveColor(R.color.zy_text);
        this.colorTextHigh = resolveColor(R.color.zy_text_hi);
        this.colorTextSoft = resolveColor(R.color.zy_text_soft);
        this.colorTextDim = resolveColor(R.color.zy_text_dim);
        this.colorTextMute = resolveColor(R.color.zy_text_mute);
        this.colorCoral = resolveColor(R.color.zy_ov_coral);
        this.colorCoralInk = resolveColor(R.color.zy_ov_coral_ink);
        this.colorOnAccent = resolveColor(R.color.zy_on_accent);
        this.colorWhite06 = resolveColor(R.color.zy_white_06);
        this.colorWhite10 = resolveColor(R.color.zy_white_10);
        this.colorWhite14 = resolveColor(R.color.zy_white_14);
        this.colorResWhite30 = resolveColor(R.color.zy_res_white_30);
        this.colorAccent10 = resolveColor(R.color.zy_accent_10);
        this.colorAccent16 = resolveColor(R.color.zy_accent_16);
        this.colorAccent25 = resolveColor(R.color.zy_accent_25);
        this.colorAccent35 = resolveColor(R.color.zy_accent_35);
        this.colorGreen = resolveColor(R.color.zy_ov_green);
        this.colorRed = resolveColor(R.color.zy_ov_red);
        this.colorYellow = resolveColor(R.color.zy_res_yellow);
        this.colorWarnText = resolveColor(R.color.zy_res_warn_text);
        this.colorPanelTop = resolveColor(R.color.zy_rec_panel_0);
        this.colorPanelBottom = resolveColor(R.color.zy_res_panel_1);
        this.colorDim25 = resolveColor(R.color.zy_res_dim_25);
        this.colorDim70 = resolveColor(R.color.zy_res_dim_70);
        this.colorConfirmCardTop = resolveColor(R.color.zy_res_cf_0);
        this.colorConfirmCardBottom = resolveColor(R.color.zy_res_cf_1);
        this.colorConfirmHexInner = resolveColor(R.color.zy_res_cf_hex_in);
        this.colorYellow08 = resolveColor(R.color.zy_res_yellow_08);
        this.colorYellow35 = resolveColor(R.color.zy_res_yellow_35);
        this.colorYellow70 = resolveColor(R.color.zy_res_yellow_70);
        this.colorPreviewBar = resolveColor(R.color.zy_res_bar);
        this.colorAccent15 = resolveColor(R.color.zy_accent_15);
        this.colorWhite04 = resolveColor(R.color.zy_white_04);
        this.colorWhite08 = resolveColor(R.color.zy_white_08);

        panel().rebuildPaints();
        Context ctx = getContext();
        this.titleText = ctx.getString(R.string.hd_res_title);
        this.warningText = ctx.getString(R.string.hd_res_warn);
        this.presetLabelText = ctx.getString(R.string.hd_res_preset_label);
        this.presetHintText = ctx.getString(R.string.hd_res_preset_hint);
        this.resolutionLabelText = ctx.getString(R.string.hd_res_resolution);
        this.widthLabelText = ctx.getString(R.string.hd_res_width);
        this.heightLabelText = ctx.getString(R.string.hd_res_height);
        this.dpiLabelText = ctx.getString(R.string.hd_res_dpi_label);
        this.dpiAutoFormatText = ctx.getString(R.string.hd_res_dpi_auto);
        this.dpiManualText = ctx.getString(R.string.hd_res_dpi_manual);
        this.useRecommendedDpiText = ctx.getString(R.string.hd_res_use_rec);
        this.keepResolutionTitleText = ctx.getString(R.string.hd_res_stays_title);
        this.keepResolutionSubtitleText = ctx.getString(R.string.hd_res_stays_sub);
        this.resetText = ctx.getString(R.string.hd_res_reset);
        this.cancelText = ctx.getString(R.string.hd_res_cancel);
        this.saveText = ctx.getString(R.string.hd_res_save);
        this.confirmTitleText = ctx.getString(R.string.hd_res_cf_title_change);
        this.confirmSubtitleText = ctx.getString(R.string.hd_res_cf_sub);
        this.currentLabelText = ctx.getString(R.string.hd_res_now);
        this.newLabelText = ctx.getString(R.string.hd_res_new);
        this.riskAckText = ctx.getString(R.string.hd_res_ack);
        this.trialButtonText = ctx.getString(R.string.hd_res_try);
        this.previewTitleText = ctx.getString(R.string.hd_res_pv_title);
        this.previewSubtitleText = ctx.getString(R.string.hd_res_pv_sub);
        this.keepText = ctx.getString(R.string.hd_res_keep);
        this.revertText = ctx.getString(R.string.hd_res_revert);
        this.customPresetSubtitleText = ctx.getString(R.string.mo_res_preset_custom_sub);
        this.confirmStepParts = new String[][]{
            new String[]{ctx.getString(R.string.hd_res_step1a), ctx.getString(R.string.hd_res_step1b), "."},
            new String[]{ctx.getString(R.string.hd_res_step2a), this.keepText, ctx.getString(R.string.hd_res_step2c), this.revertText, "."},
            new String[]{ctx.getString(R.string.hd_res_step3a), ctx.getString(R.string.hd_res_step3b), ctx.getString(R.string.hd_res_step3c)}
        };
    }

    public final int resolveColor(int resId) {
        return HueShiftContextWrapper.a(getContext(), resId);
    }

    public final void drawHexIconBadge(Canvas canvas, float x, float y, float width, float height, int accentColor, int innerColor, String iconName, float iconSize) {
        ResolutionConsent.drawHexIconBadge(panel(), canvas, x, y, width, height, accentColor, innerColor, iconName, iconSize);
    }
    public final void drawFooterSecondaryButton(Canvas canvas, float x) {
        ResolutionConsent.drawFooterSecondaryButton(panel(), canvas, x);
    }
    public final void drawInputBox(Canvas canvas, float x, float y, float width, int borderColor) {
        ResolutionCountdown.drawInputBox(panel(), canvas, x, y, width, borderColor);
    }
    public final void drawDimensionField(Canvas canvas, float x, String label) {
        ResolutionCountdown.drawDimensionField(panel(), canvas, x, label);
    }
}
