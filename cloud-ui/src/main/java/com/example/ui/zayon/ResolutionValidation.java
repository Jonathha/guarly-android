package com.example.ui.zayon;

import android.content.Context;
import android.os.SystemClock;
import com.example.guarly.cloud.resources.R;
import java.util.Locale;

final class ResolutionValidation {
    static void updateValidationStatus(OverlayResolutionView panel) {
        tt1 status;
        Context context = panel.getContext();
        int width = panel.targetWidth;
        int height = panel.targetHeight;
        int dpi = panel.getEffectiveDpi();
        gt0 baseInfo = panel.baseDisplayInfo;
        int baseDpi = baseInfo.c;
        int minDim = Math.min(width, height);
        int maxDim = Math.max(width, height);
        float ratio = ResolutionUiState.ratio(width, height);
        int baseW = baseInfo.a;
        int baseH = baseInfo.b;
        float areaScale =
                ((float) width * height) / ((float) baseW * baseH);
        int recDpi = baseInfo.e(width, height);

        if (width == 0 || height == 0) {
            status = new tt1(context.getString(R.string.mo_res_st_incomplete_title),
                    2, context.getString(R.string.mo_res_st_incomplete_msg));
        } else if (minDim < 480 || maxDim > 4320) {
            status = new tt1(context.getString(R.string.mo_res_st_unsafe_title),
                    2, context.getString(R.string.mo_res_st_size_msg));
        } else if (ratio > 2.8f) {
            status = new tt1(context.getString(R.string.mo_res_st_unsafe_title), 2,
                    context.getString(R.string.mo_res_st_ratio_long_msg,
                    gt0.c(ratio)));
        } else if (dpi < Math.min(380, baseDpi) || dpi > 800) {
            status = new tt1(context.getString(R.string.mo_res_st_dpi_range_title), 2,
                    context.getString(R.string.mo_res_st_dpi_range_msg,
                    Integer.valueOf(Math.min(380, baseDpi))));
        } else if (areaScale > 2.4f) {
            status = new tt1(context.getString(R.string.mo_res_st_heavy_title), 1,
                    context.getString(R.string.mo_res_st_heavy_msg,
                    String.format(Locale.US, "%.1f",
                    Float.valueOf(areaScale))));
        } else if (areaScale < 0.45f) {
            status = new tt1(context.getString(R.string.mo_res_st_small_title),
                    1, context.getString(R.string.mo_res_st_small_msg));
        } else if (Math.abs(ratio - (baseH / ((float) Math.max(1,
                baseW)))) > 0.4f) {
            status = new tt1(context.getString(R.string.mo_res_st_ratio_diff_title), 1,
                    context.getString(R.string.mo_res_st_ratio_diff_msg,
                    gt0.c(ratio),
                    gt0.c(baseH / ((float) Math.max(1, baseW)))));
        } else if (Math.abs(dpi - recDpi) / ((float) recDpi) > 0.35f) {
            status = new tt1(context.getString(R.string.mo_res_st_dpi_odd_title), 1,
                    context.getString(R.string.mo_res_st_dpi_odd_msg,
                    Integer.valueOf(recDpi)));
        } else {
            status = new tt1(context.getString(R.string.mo_res_st_ok_title),
                    0, context.getString(R.string.mo_res_st_ok_msg));
        }
        panel.validationStatus = status;
    }

    static void onResolutionInputChanged(OverlayResolutionView panel) {
        panel.resolutionDraftRevision++;
        long now = SystemClock.uptimeMillis();
        panel.ratioWidthTween.c(panel.computeRatioPreviewWidth(), now);
        panel.ratioHeightTween.c(panel.computeRatioPreviewHeight(), now);
        panel.updateValidationStatus();
        tt1 status = panel.validationStatus;
        int severity = status.h;
        int targetColor;
        if (severity == 0) {
            targetColor = panel.colorGreen;
        } else {
            targetColor = severity == 1
                    ? panel.colorYellow : panel.colorRed;
        }
        int curTarget = panel.statusColorTarget;
        if (targetColor != curTarget) {
            InterpolatedFloat colorTween =
                    panel.statusColorTween;
            panel.statusColorFrom = hd.n(colorTween.a(now),
                    panel.statusColorFrom, curTarget);
            panel.statusColorTarget = targetColor;
            colorTween.d = 0.0f;
            colorTween.e = 1.0f;
            colorTween.f = now;
        }
        panel.saveDisabledTween.c(severity != 2
                ? 0.0f : 1.0f, now);
        panel.invalidate();
    }

    static int getEffectiveDpi(OverlayResolutionView panel) {
        if (!panel.autoDpiEnabled) {
            return panel.manualDpi;
        }
        return panel.baseDisplayInfo.e(panel.targetWidth,
                panel.targetHeight);
    }

    static float computeRatioPreviewHeight(OverlayResolutionView panel) {
        return ResolutionUiState.previewDimension(panel.targetHeight,
                panel.targetWidth);
    }

    static float computeRatioPreviewWidth(OverlayResolutionView panel) {
        return ResolutionUiState.previewDimension(panel.targetWidth,
                panel.targetHeight);
    }

    static void selectOriginalResolution(OverlayResolutionView panel) {
        panel.startPresetSelectionTween(0);
        panel.selectedPresetIndex = 0;
        panel.targetWidth = panel.baseDisplayInfo.a;
        panel.targetHeight = panel.baseDisplayInfo.b;
        panel.manualDpi = panel.baseDisplayInfo.c;
        panel.syncEditTextsFromState();
        panel.onResolutionInputChanged();
    }
}
