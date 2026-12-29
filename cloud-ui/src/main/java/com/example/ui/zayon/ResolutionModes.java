package com.example.ui.zayon;

import android.os.SystemClock;
import android.widget.EditText;

final class ResolutionModes {
    static void setScreenMode(OverlayResolutionView panel, int mode) {
        long now = SystemClock.uptimeMillis();
        panel.screenMode = mode;
        panel.dialogTouchTarget = 0;
        panel.mainTouchTarget = 0;
        float mainAlpha;
        if (mode == 0) {
            mainAlpha = 1.0f;
        } else {
            mainAlpha = mode == 1 ? 0.35f : 0.0f;
        }
        panel.panelAlphaTween.c(mainAlpha, now);
        panel.panelSlideTween.c(mode == 2 ? 40.0f : 0.0f, now);
        panel.sideDimTween.c(mode == 2 ? 0.0f : 1.0f, now);
        if (mode != 2) {
            panel.countdownSecondsLeft = 8;
            InterpolatedFloat arcTween = panel.countdownArcTween;
            arcTween.e = 0.0f;
            arcTween.d = 0.0f;
            arcTween.f = -1L;
            InterpolatedFloat warnTween = panel.countdownWarnTween;
            warnTween.e = 0.0f;
            warnTween.d = 0.0f;
            warnTween.f = -1L;
        }
        panel.invalidate();
    }

    static void setAutoDpi(OverlayResolutionView panel, boolean autoDpi) {
        long now = SystemClock.uptimeMillis();
        if (!autoDpi) {
            panel.manualDpi = panel.baseDisplayInfo.e(panel.targetWidth, panel.targetHeight);
        }
        panel.autoDpiEnabled = autoDpi;
        EditText dpiEdit = panel.dpiEditText;
        if (autoDpi && dpiEdit.hasFocus()) {
            panel.dismissKeyboardAndClearFocus();
        }
        dpiEdit.setEnabled(!autoDpi);
        panel.dpiSwitchColorTween.c(autoDpi ? 1.0f : 0.0f, now);
        panel.dpiSwitchThumbTween.c(autoDpi ? 1.0f : 0.0f, now);
        panel.dpiBoxAlphaTween.c(autoDpi ? 0.55f : 1.0f, now);
    }

    static void startPresetSelectionTween(OverlayResolutionView panel, int presetIndex) {
        int prev = panel.selectedPresetIndex;
        if (presetIndex != prev) {
            panel.previousPresetIndex = prev;
            InterpolatedFloat tween = panel.presetSelectionTween;
            tween.d = 0.0f;
            tween.e = 1.0f;
            tween.f = SystemClock.uptimeMillis();
        }
    }

    static int hitTestDialog(OverlayResolutionView panel, float rawX, float rawY) {
        int mode = panel.screenMode;
        if (mode != 1) {
            if (mode != 2) {
                return 0;
            }
            float width = panel.getWidth();
            float scale = panel.uiScale;
            float barX = (rawX - ((width - (560.0f * scale)) / 2.0f)) / scale;
            float barY = (rawY / scale) - 20.0f;
            if (OverlayResolutionView.isPointInRect(barX, barY, 270.0f, 16.0f, 124.0f, 44.0f)) {
                return 4;
            }
            return OverlayResolutionView.isPointInRect(barX,
                    barY, 408.0f, 16.0f, 140.0f, 44.0f) ? 5 : 0;
        }
        float width2 = panel.getWidth();
        float scale2 = panel.uiScale;
        float cardX = (rawX - ((width2 - (620.0f * scale2)) / 2.0f)) / scale2;
        float height = panel.getHeight();
        float scale3 = panel.uiScale;
        float cardY = (rawY - ((height - (420.0f * scale3)) / 2.0f)) / scale3;
        if (OverlayResolutionView.isPointInRect(cardX, cardY, 30.0f, 348.0f, 246.0f, 46.0f)) {
            return 1;
        }
        if (OverlayResolutionView.isPointInRect(cardX, cardY, 288.0f, 348.0f, 120.0f, 46.0f)) {
            return 2;
        }
        return OverlayResolutionView.isPointInRect(cardX,
                cardY, 420.0f, 348.0f, 170.0f, 46.0f) ? 3 : 0;
    }

    static int hitTestMainPanel(OverlayResolutionView panel, float rawX, float rawY) {
        float scale = panel.uiScale;
        float x = pj.b(scale, 420.0f, rawX, scale);
        float height = panel.getHeight();
        float scale2 = panel.uiScale;
        float y = (rawY - ((height - (528.0f * scale2)) / 2.0f)) / scale2;
        if (OverlayResolutionView.isPointInRect(x, y, 756.0f, 29.925f, 46.0f, 40.0f)) {
            return 1;
        }
        if (OverlayResolutionView.isPointInRect(x, y, 34.0f, 114.149994f, 768.0f, 72.0f)) {
            return 2;
        }
        float dx = x - 364.0f;
        float dy = y - 255.45f;
        if ((dy * dy) + (dx * dx) <= 484.0f) {
            return 3;
        }
        if (OverlayResolutionView.isPointInRect(x, y, 384.22223f, 354.75f, 417.77777f, 58.0f)) {
            return 4;
        }
        if (OverlayResolutionView.isPointInRect(x, y, 346.0f, 452.0f, 132.0f, 48.0f)) {
            return 6;
        }
        if (OverlayResolutionView.isPointInRect(x, y, 490.0f, 452.0f, 132.0f, 48.0f)) {
            return 7;
        }
        return OverlayResolutionView.isPointInRect(x,
                y, 634.0f, 452.0f, 168.0f, 48.0f) ? 8 : 0;
    }
}
