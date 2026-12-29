package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Positions the existing texture-sheet controls and handles layout changes. */
final class TextureSheetLayout {
    private TextureSheetLayout() {}

    static void bindPresetIndicator(TextureSheet sheet) {
        sheet.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_seg).addOnLayoutChangeListener((view2, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int iRound = Math.round((right - left) / 4.0f);
            View view3 = sheet.p;
            ViewGroup.LayoutParams layoutParams = view3.getLayoutParams();
            if (layoutParams.width != iRound) {
                layoutParams.width = iRound;
                view3.setLayoutParams(layoutParams);
            }
            int i12 = sheet.N0;
            if (i12 >= 0 && i12 <= 3) {
                ValueAnimator valueAnimator = sheet.T0;
                if (valueAnimator == null || !valueAnimator.isRunning()) {
                    view3.setTranslationX(sheet.N0 * iRound);
                }
            }
        });
    }

    static void bindInsets(TextureSheet sheet) {
        View view2 = sheet.f;
        View panel = view2.findViewById(com.example.guarly.cloud.resources.R.id.tx_fit);
        ViewCompat.setOnApplyWindowInsetsListener(view2, (view, ka1Var) -> {
            Insets a60VarH = ka1Var.getInsets(WindowInsetsCompat.Type.displayCutout());
            FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) panel.getLayoutParams();
            int i2 = a60VarH.left;
            int i3 = a60VarH.bottom;
            int i4 = a60VarH.right;
            int i5 = a60VarH.top;
            if (layoutParams.leftMargin == i2 && layoutParams.topMargin == i5 && layoutParams.rightMargin == i4 && layoutParams.bottomMargin == i3) {
                return ka1Var;
            }
            layoutParams.setMargins(i2, i5, i4, i3);
            panel.setLayoutParams(layoutParams);
            return ka1Var;
        });
    }

    static void spaceVisibleRows(TextureSheet sheet, ViewGroup viewGroup, int i) {
        boolean z = true;
        for (int i2 = 0; i2 < viewGroup.getChildCount(); i2++) {
            View childAt = viewGroup.getChildAt(i2);
            if (childAt.getVisibility() != 8) {
                ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) childAt.getLayoutParams();
                int iC = z ? 0 : sheet.c(i);
                if (marginLayoutParams.topMargin != iC) {
                    marginLayoutParams.topMargin = iC;
                    childAt.setLayoutParams(marginLayoutParams);
                }
                z = false;
            }
        }
    }

    static void positionPreviewDivider(TextureSheet sheet) {
        float width = sheet.x.v * sheet.f.findViewById(com.example.guarly.cloud.resources.R.id.tx_preview_box).getWidth();
        float f = sheet.e;
        sheet.j.setTranslationX(width - f);
        sheet.k.setTranslationX(width - (f * 16.0f));
    }

}
