package com.example.ui.zayon.gamespace;

import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.Insets;
import androidx.core.view.WindowInsetsCompat;

final class GameSpaceRailLayout {
    private GameSpaceRailLayout() {}

    static WindowInsetsCompat applyInsets(CloudGameSpaceScreen screen, View root, View content,
                                          WindowInsetsCompat insets) {
        Insets cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
        ViewGroup.LayoutParams params = screen.I.getLayoutParams();
        boolean rtl = root.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int railInset = rtl ? cutout.right : cutout.left;
        int contentInset = rtl ? cutout.left : cutout.right;
        int width = Math.round(screen.G * 73.0f) + railInset;
        if (params.width != width) {
            params.width = width;
            screen.I.setLayoutParams(params);
        }
        int vertical = Math.round(screen.G * 20.0f);
        View rail = screen.I;
        int top = cutout.top;
        int end = Math.round(screen.G);
        int bottom = cutout.bottom;
        rail.setPaddingRelative(railInset, vertical + top, end, vertical + bottom);
        content.setPaddingRelative(0, top, contentInset, bottom);
        return insets;
    }
}
