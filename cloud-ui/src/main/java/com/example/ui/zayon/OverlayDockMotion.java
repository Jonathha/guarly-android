package com.example.ui.zayon;

import android.view.animation.PathInterpolator;

final class OverlayDockMotion {
    private OverlayDockMotion() {}

    static void interpolate(float[] fArr2, float[] fArr, float[] fArr3, float fFloatValue) {
        PathInterpolator pathInterpolator = AnimInterpolators.a;
        float interpolation = pathInterpolator.getInterpolation(td1.e(fFloatValue / 350.0f));
        float f = fFloatValue / 300.0f;
        float interpolation2 = pathInterpolator.getInterpolation(td1.e(f));
        PathInterpolator pathInterpolator2 = AnimInterpolators.h;
        float interpolation3 = pathInterpolator2.getInterpolation(td1.e(f));
        float interpolation4 = pathInterpolator2.getInterpolation(td1.e(fFloatValue / 200.0f));
        float[] fArr4 = fArr2;
        float f2 = fArr4[0];
        float[] fArr5 = fArr;
        float fX = OverlayPanelController.x(f2, fArr5[0], interpolation);
        float[] fArr6 = fArr3;
        fArr6[0] = fX;
        fArr6[1] = OverlayPanelController.x(fArr4[1], fArr5[1], interpolation);
        fArr6[2] = OverlayPanelController.x(fArr4[2], fArr5[2], interpolation2);
        fArr6[3] = OverlayPanelController.x(fArr4[3], fArr5[3], interpolation2);
        for (int i = 4; i < 8; i++) {
            fArr6[i] = OverlayPanelController.x(fArr4[i], fArr5[i], interpolation3);
        }
        fArr6[8] = OverlayPanelController.x(fArr4[8], fArr5[8], interpolation3);
        fArr6[9] = OverlayPanelController.x(fArr4[9], fArr5[9], interpolation4);
    }
}
