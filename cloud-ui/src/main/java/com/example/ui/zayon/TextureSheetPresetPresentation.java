package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.View;
import android.widget.TextView;
import java.util.Objects;

/** Keeps preset tabs, texture level indicators and their animations in sync. */
final class TextureSheetPresetPresentation {
    private TextureSheetPresetPresentation() {}

    static void update(TextureSheet sheet, boolean animate) {
        updatePresetTabs(sheet, animate);
        updateLevelSelection(sheet, animate);
        sheet.z.a(sheet.L0, false, animate);
        sheet.A.a(sheet.M0, false, animate);
    }

    private static void updatePresetTabs(TextureSheet sheet, boolean animate) {
        int i30 = sheet.N;
        int i36 = sheet.N0;
        boolean z13 = i36 >= 0 && i36 <= 3;
        for (int i37 = 0; i37 < 4; i37++) {
            int i38 = i37 == sheet.N0 ? sheet.M : i30;
            int[] iArr = sheet.Y0;
            TextView[] textViewArr = sheet.F;
            ValueAnimator[] valueAnimatorArr = sheet.W0;
            if (!animate) {
                hd.d(valueAnimatorArr[i37]);
                textViewArr[i37].setTextColor(i38);
            } else if (i38 != iArr[i37]) {
                hd.d(valueAnimatorArr[i37]);
                int currentTextColor = textViewArr[i37].getCurrentTextColor();
                TextView textView2 = textViewArr[i37];
                Objects.requireNonNull(textView2);
                valueAnimatorArr[i37] = hd.g(currentTextColor, i38, 250L, AnimInterpolators.h, new q10(textView2, 3));
            }
            iArr[i37] = i38;
        }
        View view4 = sheet.p;
        float width = view4.getWidth();
        if (!animate) {
            hd.d(sheet.T0);
            hd.d(sheet.U0);
            hd.d(sheet.V0);
            view4.setAlpha(z13 ? 1.0f : 0.0f);
            view4.setScaleX(1.0f);
            view4.setScaleY(1.0f);
            if (z13) {
                view4.setTranslationX(sheet.N0 * width);
            }
            sheet.S0 = sheet.N0;
        } else if (sheet.N0 != sheet.S0) {
            sheet.S0 = sheet.N0;
            hd.d(sheet.U0);
            if (z13) {
                hd.d(sheet.T0);
                if (view4.getAlpha() < 0.01f) {
                    view4.setTranslationX(sheet.N0 * width);
                }
                sheet.T0 = hd.t(view4.getTranslationX(), sheet.N0 * width, 420L, 0L, TextureSheet.d1, new ViewPropertyTweenCallback(view4, 4));
                sheet.U0 = hd.t(view4.getAlpha(), 1.0f, 200L, 0L, AnimInterpolators.h, new ViewPropertyTweenCallback(view4, 0));
                hd.d(sheet.V0);
                sheet.V0 = hd.t(0.9f, 1.0f, 280L, 0L, AnimInterpolators.b, new TextureScaleTweenCallback(sheet, 1));
            } else {
                sheet.U0 = hd.t(view4.getAlpha(), 0.0f, 200L, 0L, AnimInterpolators.h, new ViewPropertyTweenCallback(view4, 0));
            }
        }
    }

    private static void updateLevelSelection(TextureSheet sheet, boolean animate) {
        TextureLevelSliderView a31Var = sheet.B;
        int i40 = sheet.O0;
        a31Var.getClass();
        int iMax = Math.max(0, Math.min(4, i40));
        a31Var.s = iMax;
        float f5 = iMax / 4.0f;
        ValueAnimator valueAnimator3 = a31Var.w;
        if (animate) {
            a31Var.w = a31Var.a(valueAnimator3, a31Var.u, f5, TextureLevelSliderView.y, val -> a31Var.u = val);
            a31Var.x = a31Var.a(a31Var.x, a31Var.v, f5, TextureLevelSliderView.z, val -> a31Var.v = val);
        } else {
            if (valueAnimator3 != null) {
                valueAnimator3.cancel();
            }
            ValueAnimator valueAnimator4 = a31Var.x;
            if (valueAnimator4 != null) {
                valueAnimator4.cancel();
            }
            a31Var.v = f5;
            a31Var.u = f5;
            a31Var.invalidate();
        }
        sheet.D.setText(TextureSheet.a1[sheet.O0]);
        for (int i41 = 0; i41 < 5; i41++) {
            int i43 = i41 == sheet.O0 ? 1 : 0;
            int[] iArr2 = sheet.Z0;
            if (iArr2[i41] != i43) {
                iArr2[i41] = i43;
                sheet.H[i41].setImageResource(TextureSheet.b1[i41][i43 ^ 1]);
                sheet.I[i41].setTextColor(i43 != 0 ? sheet.O : sheet.P);
            }
            float f6 = i43 != 0 ? 1.12f : 1.0f;
            float f7 = i43 != 0 ? 1.0f : 0.0f;
            ValueAnimator[] valueAnimatorArr2 = sheet.X0;
            hd.d(valueAnimatorArr2[i41]);
            ZyBox[] zyBoxArr = sheet.G;
            if (animate) {
                zyBoxArr[i41].animate().scaleX(f6).scaleY(f6).setDuration(300L).setInterpolator(AnimInterpolators.b).start();
                if (zyBoxArr[i41].getShadowMix() != f7) {
                    float shadowMix = zyBoxArr[i41].getShadowMix();
                    ZyBox zyBox4 = zyBoxArr[i41];
                    Objects.requireNonNull(zyBox4);
                    valueAnimatorArr2[i41] = hd.t(shadowMix, f7, 250L, 0L, AnimInterpolators.h, new ZyBoxAnimationCallback(zyBox4, 5));
                }
            } else {
                zyBoxArr[i41].animate().cancel();
                zyBoxArr[i41].setScaleX(f6);
                zyBoxArr[i41].setScaleY(f6);
                zyBoxArr[i41].setShadowMix(f7);
            }
        }
    }
}
