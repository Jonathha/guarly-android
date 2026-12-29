package com.example.ui.zayon;

import android.view.animation.PathInterpolator;

final class SensitivityPreviewMotion {
    private SensitivityPreviewMotion() {}

    static void updateGeometry(OverlayTheme theme, OverlayControlConfig control, float[] preview) {
        if (theme.f <= 0 || theme.g <= 0 || !Float.isFinite(theme.b) || theme.b <= 0) return;
        float height = theme.g / theme.b;
        preview[0] = fr.b(theme, control) / (theme.f / theme.b);
        preview[1] = fr.c(theme, control) / height;
        preview[2] = (control.d / 2f) / height;
    }

    static void animateZone(TouchSensitivityPanelView view, int zone) {
        float start = TouchSensitivityPanelView.q1[zone];
        FloatValueTween left = view.B;
        PathInterpolator interpolator = TouchSensitivityPanelView.p1;
        left.c(start, 400L, interpolator);
        view.C.c(TouchSensitivityPanelView.r1[zone], 400L, interpolator);
        view.D.c(zone == 3 ? 1.0f : 0.0f, 300L, AnimInterpolators.h);
        for (int index = 0; index < view.G.length; index++) {
            view.G[index].c(index == zone ? 1.0f : 0.0f, 200L, AnimInterpolators.h);
        }
    }
}
