package com.example.ui.zayon;

import android.view.View;

final class TextureSheetTransitions {
    private TextureSheetTransitions() {}

    static void enter(TextureSheet sheet) {
        View root = sheet.f;
        root.setAlpha(0.0f);
        root.setLayerType(2, null);
        root.animate().alpha(1.0f).setDuration(150L).setInterpolator(AnimInterpolators.h)
                .withEndAction(new TextureSheetRunnable(sheet, 4)).start();
    }

    static void setVisible(View view, boolean visible, float alpha, long duration) {
        boolean wasVisible = view.getVisibility() == View.VISIBLE;
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
        view.animate().cancel();
        if (visible) {
            if (!wasVisible || duration == 0) {
                view.setAlpha(alpha);
            } else {
                view.animate().alpha(alpha).setDuration(duration)
                        .setInterpolator(AnimInterpolators.h).start();
            }
        }
    }

    static void showComparison(TextureSheet sheet, boolean held) {
        TexturePreviewView texture = sheet.x;
        texture.s = held;
        texture.invalidate();
        ResolutionPreviewView resolution = sheet.T;
        resolution.u = held;
        resolution.invalidate();
        sheet.q.setBorderColor(held ? sheet.R : sheet.Q);
    }
}
