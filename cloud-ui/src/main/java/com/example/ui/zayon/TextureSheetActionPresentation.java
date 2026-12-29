package com.example.ui.zayon;

import com.example.guarly.cloud.resources.R;

final class TextureSheetActionPresentation {
    private TextureSheetActionPresentation() {}

    static void resetAppearance(TextureSheet sheet, boolean showHelp, boolean textureTab) {
        int icon = showHelp ? R.drawable.ic_help : R.drawable.ic_restart_alt;
        if (icon != sheet.E0) {
            sheet.E0 = icon;
            sheet.i0.setImageResource(icon);
        }
        sheet.d0.setText(showHelp ? R.string.gs_rc_why
                : textureTab ? R.string.gs_tex_reset : R.string.gs_mr_reset);
    }

    static void updateActions(TextureSheet sheet, boolean resetEnabled, long duration, int state) {
        ZyBox reset = sheet.t;
        reset.animate().cancel();
        reset.animate().alpha(resetEnabled ? 1.0f : 0.38f).setDuration(duration)
                .setInterpolator(AnimInterpolators.h).start();

        int label;
        if (state == 2) {
            label = R.string.gs_rc_open_pair;
        } else {
            label = state == 1 ? R.string.gs_mr_use : R.string.gs_tex_save;
        }
        sheet.e0.setText(label);
    }
}
