package com.example.ui.zayon;

import android.graphics.Rect;
import java.util.ArrayList;

final class OverlayDockGeometry {
    private OverlayDockGeometry() {}

    static float updateBounds(OverlayPanelController panel, float[] frame) {
        OverlayTheme theme = panel.j;
        float scale = theme.e;
        float left = frame[0];
        float right = frame[2] + left;
        if ("left".equals(panel.E) || "right".equals(panel.E)) {
            float screenWidth = theme.f / scale;
            if ("left".equals(panel.E)) {
                right = Math.max(right, 32.0f);
                left = 0.0f;
            } else {
                left = Math.min(left, screenWidth - 32.0f);
                right = Math.max(right, screenWidth);
            }
        }
        panel.x.x = Math.round(left * scale);
        panel.x.y = Math.round(frame[1] * scale);
        panel.x.width = Math.max(1, Math.round((right - left) * scale));
        panel.x.height = Math.max(1, Math.round(frame[3] * scale));
        return scale;
    }

    static void updateShape(ec shape, float[] frame, float scale, int windowLeft) {
        float offset = (frame[0] * scale) - windowLeft;
        float width = frame[2] * scale;
        float height = frame[3] * scale;
        float corner0 = frame[4] * scale;
        float corner1 = frame[5] * scale;
        float corner2 = frame[6] * scale;
        float corner3 = frame[7] * scale;
        float progress = frame[9];
        shape.l = offset;
        shape.m = width;
        shape.n = height;
        float[] corners = shape.o;
        corners[0] = corner0;
        corners[1] = corner1;
        corners[2] = corner2;
        corners[3] = corner3;
        shape.p = progress;
        shape.q = 1.0f - progress;
        shape.invalidate();
    }

    static float[] dockedFrame(OverlayPanelController panel) {
        OverlayTheme theme = panel.j;
        float screenWidth = theme.f / theme.e;
        float halfSize = panel.F / 2.0f;
        if ("top".equals(panel.E)) {
            float topX = panel.C;
            float topSize = panel.F;
            return new float[]{topX, -halfSize, topSize, topSize, halfSize, halfSize, halfSize, halfSize, panel.G * 0.6f, 1.0f};
        }
        if (!"left".equals(panel.E) && !"right".equals(panel.E)) {
            float freeX = panel.C;
            float freeY = panel.D;
            float freeSize = panel.F;
            return new float[]{freeX, freeY, freeSize, freeSize, halfSize, halfSize, halfSize, halfSize, panel.G, 1.0f};
        }
        boolean leftEdge = "left".equals(panel.E);
        float top = (panel.D + halfSize) - 32.0f;
        float scale = theme.e;
        float marginPx = theme.b * 8.0f;
        float topPx = top * scale;
        float heightPx = 64.0f * scale;
        float leftPx = leftEdge ? 0.0f : theme.f - (scale * 32.0f);
        float rightPx = (32.0f * scale) + leftPx;
        ArrayList<?> cutouts = panel.J;
        int size = cutouts.size();
        for (int i = 0; i < size; i++) {
            Rect rect = (Rect) cutouts.get(i);
            if ((leftEdge ? rect.left <= 0 : rect.right >= theme.f)
                    && rect.right >= leftPx
                    && rect.left <= rightPx
                    && topPx + heightPx + marginPx > rect.top
                    && topPx < rect.bottom + marginPx) {
                float above = (rect.top - marginPx) - heightPx;
                float below = rect.bottom + marginPx;
                boolean fitsAbove = above >= 0.0f;
                boolean fitsBelow = below + heightPx <= ((float) theme.g);
                topPx = (((heightPx / 2.0f) + topPx >= ((float) (rect.top + rect.bottom)) / 2.0f || !fitsAbove) && fitsBelow) ? below : above;
            }
        }
        float y = topPx / scale;
        float x = leftEdge ? 4.0f : (screenWidth - 4.0f) - 7.0f;
        return new float[]{x, y, 7.0f, 64.0f, 3.5f, 3.5f, 3.5f, 3.5f, 0.75f, 0.0f};
    }
}
