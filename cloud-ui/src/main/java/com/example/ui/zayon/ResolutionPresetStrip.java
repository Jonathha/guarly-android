package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

final class ResolutionPresetStrip {
    static boolean draw(
            OverlayResolutionView panel,
            Canvas canvas,
            long now,
            Paint fillPaint,
            Paint strokePaint,
            Paint iconPaint,
            int accent) {
        Path path = panel.shapePath;

        OverlayTheme.d(canvas, panel.sectionLabelPaint,
                panel.presetLabelText, panel.toPanelX(34.0f),
                OverlayTheme.c(panel.sectionLabelPaint,
                false, panel.toPanelY(89.85f)));
        OverlayTheme.d(canvas, panel.presetHintPaint, panel.presetHintText,
                panel.toPanelX(802.0f) - panel.presetHintPaint.measureText(panel.presetHintText),
                OverlayTheme.c(panel.presetHintPaint,
                false, panel.toPanelY(89.85f)));

        float clipLeft = panel.toPanelX(34.0f);
        float clipTop = panel.toPanelY(114.149994f);
        float clipRight = panel.toPanelX(802.0f);
        float clipBottom = panel.toPanelY(186.15f) + 1.0f;
        int presetsLayer = canvas.saveLayer(clipLeft,
                clipTop, clipRight, clipBottom, null);
        InterpolatedFloat presetTween = panel.presetSelectionTween;
        float presetAnim = presetTween.a(now);
        int mute = panel.colorTextMute;
        int white10 = panel.colorWhite10;

        for (int idx = 0; idx < 8; idx++) {
            float itemX = ((idx * 160.0f)
                    + 34.0f) - (panel.presetScrollX / panel.uiScale);
            if (itemX + 150.0f >= 33.0f && itemX <= 803.0f) {
                float selWeight;
                if (idx == panel.selectedPresetIndex) {
                    selWeight = presetAnim;
                } else {
                    selWeight = idx == panel.previousPresetIndex
                            ? 1.0f - presetAnim : 0.0f;
                }
                ft0 preset = gt0.d[idx];
                float cardX = panel.toPanelX(itemX);
                float cardY = panel.toPanelY(114.149994f);
                float ps = panel.uiScale;
                OverlayResolutionView.buildChamferedRectPath(path,
                        cardX, cardY, ps * 150.0f,
                        ps * 72.0f, ps * 10.0f);
                fillPaint.setColor(hd.n(selWeight, white10, accent));
                canvas.drawPath(path, fillPaint);

                float pInset = panel.uiScale * 1.5f;
                float pDoubleInset = pInset * 2.0f;
                OverlayResolutionView.buildChamferedRectPath(path,
                        panel.toPanelX(itemX) + pInset,
                        panel.toPanelY(114.149994f) + pInset,
                        (150.0f * ps) - pDoubleInset,
                        (72.0f * ps) - pDoubleInset, ps * 9.0f);
                fillPaint.setColor(panel.colorOverlayHex);
                canvas.drawPath(path, fillPaint);

                if (selWeight > 0.0f) {
                    int fillHl = panel.colorAccent16;
                    fillPaint.setColor(fillHl);
                    fillPaint.setAlpha(Math.round(Color.alpha(fillHl) * selWeight));
                    canvas.drawPath(path, fillPaint);
                    fillPaint.setAlpha(255);
                }

                iconPaint.setColor(hd.n(selWeight, mute, accent));
                float iconCenterLeft = itemX + 12.0f;
                OverlayTheme.i(canvas, preset.e,
                        panel.toPanelX(iconCenterLeft
                        + 12.0f), panel.toPanelY(150.15f),
                                panel.uiScale * 24.0f, iconPaint);
                float textX = iconCenterLeft + 24.0f + 10.0f;
                panel.presetNamePaint.setColor(hd.n(selWeight,
                        panel.colorTextHigh, accent));
                OverlayTheme.d(canvas, panel.presetNamePaint,
                        OverlayResolutionView.ellipsizeToWidth(panel.presetNamePaint,
                        preset.a,
                        (138.0f - (textX - itemX)) * panel.uiScale),
                        panel.toPanelX(textX),
                        pj.c(panel.presetNamePaint, 0.992f,
                        panel.toPanelY(133.325f)));
                int presetW = preset.b;
                String subText = presetW == 0
                        ? panel.customPresetSubtitleText
                        : (presetW + "×" + preset.c
                                + " · " + preset.d);
                OverlayTheme.d(canvas, panel.presetSubtitlePaint,
                        subText, panel.toPanelX(textX),
                        OverlayTheme.c(panel.presetSubtitlePaint,
                        true, panel.toPanelY(153.22499f)));
            }
        }

        LinearGradient fadeMask =
                new LinearGradient(clipLeft, 0.0f, clipRight, 0.0f,
                new int[]{-16777216, -16777216, 0}, new float[]{0.0f,
                0.88f, 1.0f}, Shader.TileMode.CLAMP);
        Paint maskPaint = panel.fadeMaskPaint;
        maskPaint.setShader(fadeMask);
        canvas.drawRect(clipLeft, clipTop,
                clipRight, clipBottom, maskPaint);
        maskPaint.setShader(null);
        canvas.restoreToCount(presetsLayer);

        boolean animating = presetTween.b();

        return animating;
    }
}
