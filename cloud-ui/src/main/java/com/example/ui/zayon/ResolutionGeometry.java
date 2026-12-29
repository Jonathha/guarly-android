package com.example.ui.zayon;

import android.graphics.Path;

final class ResolutionGeometry {
    static void buildChamferedRectPath(Path path, float left,
            float top, float width,
                    float height, float chamfer) {
        path.reset();
        float leftInset = left + chamfer;
        path.moveTo(leftInset, top);
        float right = width + left;
        float rightInset = right - chamfer;
        path.lineTo(rightInset, top);
        float topInset = top + chamfer;
        path.lineTo(right, topInset);
        float bottom = top + height;
        float bottomInset = bottom - chamfer;
        path.lineTo(right, bottomInset);
        path.lineTo(rightInset, bottom);
        path.lineTo(leftInset, bottom);
        path.lineTo(left, bottomInset);
        path.lineTo(left, topInset);
        path.close();
    }

    static void buildFooterButtonPath(OverlayResolutionView panel,
            Path path, float left, float width,
                    float skew, float inset) {
        float startX = panel.toPanelX(left + inset);
        float topY = panel.toPanelY(452.0f + inset);
        float endX = panel.toPanelX((left + width) - inset);
        float bottomY = panel.toPanelY(500.0f - inset);
        path.reset();
        path.moveTo((panel.uiScale * skew) + startX, topY);
        path.lineTo(endX, topY);
        path.lineTo(endX - (skew * panel.uiScale), bottomY);
        path.lineTo(startX, bottomY);
        path.close();
    }

    static void buildPreviewBarButtonPath(
            OverlayResolutionView panel,
            float left,
            float width,
            float skew,
            float inset) {
        float startX = panel.toPreviewBarX(left + inset);
        float topY = panel.toPreviewBarY(16.0f + inset);
        float endX = panel.toPreviewBarX((left + width) - inset);
        float bottomY = panel.toPreviewBarY(60.0f - inset);
        Path path = panel.shapePath;
        path.reset();
        path.moveTo((panel.uiScale * skew) + startX, topY);
        path.lineTo(endX, topY);
        path.lineTo(endX - (skew * panel.uiScale), bottomY);
        path.lineTo(startX, bottomY);
        path.close();
    }

    static void buildConfirmButtonPath(
            OverlayResolutionView panel,
            float left,
            float width,
            float skew,
            float inset) {
        float startX = panel.toConfirmCardX(left + inset);
        float topY = panel.toConfirmCardY(348.0f + inset);
        float endX = panel.toConfirmCardX((left + width) - inset);
        float bottomY = panel.toConfirmCardY(394.0f - inset);
        Path path = panel.shapePath;
        path.reset();
        path.moveTo((panel.uiScale * skew) + startX, topY);
        path.lineTo(endX, topY);
        path.lineTo(endX - (skew * panel.uiScale), bottomY);
        path.lineTo(startX, bottomY);
        path.close();
    }

    static boolean isPointInRect(
            float x,
            float y,
            float left,
            float top,
            float width,
            float height) {
        return x >= left && x <= left + width
                && y >= top && y <= top + height;
    }

    static float toPanelX(OverlayResolutionView panel, float x) {
        float scale = panel.uiScale;
        return (x * scale) + (420.0f * scale);
    }

    static float toPanelY(OverlayResolutionView panel, float y) {
        float height = panel.getHeight();
        float scale = panel.uiScale;
        return (y * scale) + pj.b(scale, 528.0f, height, 2.0f);
    }

    static float toConfirmCardX(OverlayResolutionView panel, float x) {
        float width = panel.getWidth();
        float scale = panel.uiScale;
        return (x * scale) + pj.b(scale, 620.0f, width, 2.0f);
    }

    static float toConfirmCardY(OverlayResolutionView panel, float y) {
        float height = panel.getHeight();
        float scale = panel.uiScale;
        return (y * scale) + pj.b(scale, 420.0f, height, 2.0f);
    }

    static float toPreviewBarX(OverlayResolutionView panel, float x) {
        float width = panel.getWidth();
        float scale = panel.uiScale;
        return (x * scale) + pj.b(scale, 560.0f, width, 2.0f);
    }

    static float toPreviewBarY(OverlayResolutionView panel, float y) {
        return (y + 20.0f) * panel.uiScale;
    }
}
