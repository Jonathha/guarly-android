package com.example.ui.zayon;

/** Geometry shared by the editor renderer and its hit targets, in dp. */
final class OverlayEditorGeometry {
    private OverlayEditorGeometry() {}

    static float fitScale(float maximum, float width, float height, float availableWidth, float availableHeight) {
        return Math.min(maximum, Math.min(Math.max(1f, availableWidth) / width,
                Math.max(1f, availableHeight) / height));
    }

    static float local(float position, float anchor, float scale) {
        return anchor + (position - anchor) / scale;
    }

    static float anchor(float position, float start, float end, float length) {
        return Math.max(start, Math.min(Math.max(start, end - length), position));
    }

    /** Returns an unoccupied status position or null when only an inline notice fits. */
    static float[] status(float left, float top, float right, float bottom,
                          float panelX, float panelY, float panelW, float panelH,
                          float width, float height) {
        final float gap = 6f;
        float centerX = (left + right - width) / 2f;
        float centerY = (top + bottom - height) / 2f;
        float[][] choices = {{centerX, top}, {centerX, bottom-height},
                {left, centerY}, {right-width, centerY}};
        for (float[] point : choices) {
            float x=point[0], y=point[1];
            if (x < left || y < top || x+width > right || y+height > bottom) continue;
            if (x+width+gap <= panelX || x >= panelX+panelW+gap
                    || y+height+gap <= panelY || y >= panelY+panelH+gap) return point;
        }
        return null;
    }
}
