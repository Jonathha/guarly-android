package com.example.ui.zayon;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

final class ResolutionDimensions {
    static boolean draw(
            OverlayResolutionView panel,
            Canvas canvas,
            long now,
            Paint fillPaint,
            Paint strokePaint,
            Paint iconPaint,
            int accent,
            boolean animating) {
        OverlayTheme.d(canvas, panel.sectionLabelPaint,
                panel.resolutionLabelText,
                panel.toPanelX(34.0f),
                OverlayTheme.c(panel.sectionLabelPaint,
                false, panel.toPanelY(202.15f)));
        panel.drawDimensionField(canvas,
                34.0f, panel.widthLabelText);
        panel.drawDimensionField(canvas,
                398.0f, panel.heightLabelText);

        float swapX = panel.toPanelX(364.0f);
        float swapY = panel.toPanelY(255.45f);
        fillPaint.setColor(panel.colorAccent10);
        canvas.drawCircle(swapX, swapY,
                panel.uiScale * 22.0f, fillPaint);
        int borderAccent35 = panel.colorAccent35;
        strokePaint.setColor(borderAccent35);
        strokePaint.setStrokeWidth(panel.uiScale);
        canvas.drawCircle(swapX, swapY,
                panel.uiScale * 21.5f, strokePaint);
        canvas.save();
        InterpolatedFloat swapTween =
                panel.swapRotationTween;
        canvas.rotate(swapTween.a(now), swapX, swapY);
        iconPaint.setColor(accent);
        OverlayTheme.i(canvas, "swap_horiz", swapX,
                swapY, panel.uiScale * 22.0f, iconPaint);
        canvas.restore();

        InterpolatedFloat rwTween =
                panel.ratioWidthTween;
        float ratioW = rwTween.a(now);
        InterpolatedFloat rhTween =
                panel.ratioHeightTween;
        float ratioH = rhTween.a(now);
        int curW = panel.targetWidth;
        int curH = panel.targetHeight;
        int gcd = gt0.d(curW, curH);
        if (gcd == 0) {
            gcd = 1;
        }
        int rw = curW / gcd;
        int rh = curH / gcd;
        String ratioLabel;
        if (rw > 40 || rh > 40) {
            ratioLabel = gt0.c(Math.max(curW,
                    curH) / ((float) Math.max(1,
                    Math.min(curW, curH)))).concat(":1");
        } else {
            ratioLabel = rw + ":" + rh;
        }
        float previewStart = ((96.0f - ((ratioW + 10.0f)
                + (panel.aspectRatioLabelPaint.measureText(ratioLabel) / panel.uiScale))) / 2.0f)
                        + 706.0f;
        float halfRh = ratioH / 2.0f;
        float ratioRight = previewStart + ratioW;
        RectF rectF = panel.tempRect;
        rectF.set(panel.toPanelX(previewStart + 0.75f),
                panel.toPanelY((255.45f - halfRh) + 0.75f),
                panel.toPanelX(ratioRight - 0.75f),
                panel.toPanelY((halfRh
                + 255.45f) - 0.75f));
        strokePaint.setColor(accent);
        strokePaint.setStrokeWidth(panel.uiScale * 1.5f);
        float ratioCorner = panel.uiScale * 3.25f;
        canvas.drawRoundRect(rectF, ratioCorner,
                ratioCorner, strokePaint);
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.aspectRatioLabelPaint,
                true, ratioLabel, panel.toPanelX(ratioRight
                + 10.0f), panel.toPanelY(255.45f));
        animating |= swapTween.b()
                || rwTween.b() || rhTween.b();

        tt1 status = panel.validationStatus;
        InterpolatedFloat statusColorTween =
                panel.statusColorTween;
        int statusColor = hd.n(statusColorTween.a(now),
                panel.statusColorFrom,
                panel.statusColorTarget);
        float statusY = panel.toPanelY(305.45f);
        iconPaint.setColor(statusColor);
        int sev = status.h;
        String statusIcon = sev == 0 ? "verified"
                : (sev == 1 ? "warning" : "block");
        OverlayTheme.i(canvas, statusIcon,
                panel.toPanelX(43.0f),
                statusY, panel.uiScale * 18.0f, iconPaint);
        panel.statusTitlePaint.setColor(statusColor);
        float titleX = panel.toPanelX(60.0f);
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.statusTitlePaint, false,
                (String) status.i, titleX, statusY);
        float detailX = (panel.uiScale * 8.0f)
                + panel.statusTitlePaint.measureText((String) status.i)
                        + titleX;
        OverlayResolutionView.drawTextCenteredVertically(canvas,
                panel.statusDetailPaint, false,
                OverlayResolutionView.ellipsizeToWidth(panel.statusDetailPaint,
                (String) status.j,
                panel.toPanelX(802.0f) - detailX),
                detailX, statusY);
        animating |= statusColorTween.b();

        return animating;
    }
}
