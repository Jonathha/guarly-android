package com.example.ui.zayon;

import android.view.View;
import java.util.Locale;

/**
 * Presents the selected tab, previews, and controls using the owner's decisions.
 * Access checks, selected profile state and application of settings stay in TextureSheet.
 */
final class TextureSheetContentPresentation {
    private TextureSheetContentPresentation() {}

    static void selectTab(TextureSheet sheet, int tab, boolean textureTab, boolean animated) {
        sheet.W.a(tab, animated);
        sheet.x.setVisibility(textureTab ? View.VISIBLE : View.INVISIBLE);
        sheet.T.setVisibility(textureTab ? View.INVISIBLE : View.VISIBLE);
    }

    static void showTexture(TextureSheet sheet, boolean checked, boolean locked,
                            boolean enabled, boolean demo, boolean animated, long duration) {
        sheet.y.a(checked, locked, animated);
        if (demo) {
            sheet.x.g(true, 2, true, false);
        } else {
            sheet.x.g(enabled, sheet.O0, sheet.L0, sheet.M0);
        }
        TextureSheet.e(sheet.h, !demo, enabled ? 1.0f : 0.38f, duration);
        sheet.B.setEnabled(enabled);
        sheet.o0.setVisibility(View.GONE);
    }

    static void showResolutionControls(TextureSheet sheet, boolean visible, boolean enabled, long duration) {
        TextureSheet.e(sheet.o0, visible, enabled ? 1.0f : 0.38f, duration);
        sheet.U.setEnabled(enabled);
        sheet.V.setEnabled(enabled);
    }

    static void updateReadouts(TextureSheet sheet, boolean animated) {
        sheet.U.c((sheet.z0 - 50) / 5, animated);
        sheet.f0.setText(sheet.z0 + "%");
        sheet.V.c(sheet.A0 - 8, animated);
        sheet.g0.setText(String.format(Locale.US, "%.1fx", Float.valueOf(sheet.A0 / 10.0f)));
        sheet.X.a(sheet.B0, animated);
        sheet.Y.a(sheet.C0, animated);
    }

    static void moveDivider(TextureSheet sheet, float x) {
        sheet.x.v = Math.max(0.02f, Math.min(0.98f, x));
        sheet.x.invalidate();
        sheet.T.z = Math.max(0.02f, Math.min(0.98f, x));
        sheet.T.invalidate();
        sheet.l();
    }

}
