package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.PathInterpolator;
import java.util.ArrayList;

/** Updates only the local resolution preview, without applying device settings. */
final class TextureSheetResolutionPreview {
    private TextureSheetResolutionPreview() {}

    static void update(ResolutionPreviewView hg0Var, boolean zM,
                       int i3, int i4, int i2) {
        boolean z3 = zM != hg0Var.t || i3 != hg0Var.x || i4 != hg0Var.y;
        hg0Var.t = zM;
        hg0Var.x = i3;
        hg0Var.y = i4;
        if (z3 || !hg0Var.v) {
            Paint paint = hg0Var.i;
            if (i3 == 0 && i4 == 10) {
                paint.setColorFilter(null);
            } else {
                ColorMatrix colorMatrix = new ColorMatrix();
                int i5 = hg0Var.x;
                if (i5 == 1) {
                    ColorMatrix colorMatrix2 = new ColorMatrix();
                    colorMatrix2.setScale(1.14f, 1.14f, 1.14f, 1.0f);
                    colorMatrix.postConcat(colorMatrix2);
                    ColorMatrix colorMatrix3 = new ColorMatrix();
                    colorMatrix3.setSaturation(1.2f);
                    colorMatrix.postConcat(colorMatrix3);
                } else if (i5 == 2) {
                    ColorMatrix colorMatrix4 = new ColorMatrix();
                    colorMatrix4.setScale(1.1f, 1.1f, 1.1f, 1.0f);
                    colorMatrix.postConcat(colorMatrix4);
                    colorMatrix.postConcat(new ColorMatrix(new float[]{
                        1.22f, 0.0f, 0.0f, 0.0f, -28.050003f,
                        0.0f, 1.22f, 0.0f, 0.0f, -28.050003f,
                        0.0f, 0.0f, 1.22f, 0.0f, -28.050003f,
                        0.0f, 0.0f, 0.0f, 1.0f, 0.0f
                    }));
                    ColorMatrix colorMatrix5 = new ColorMatrix();
                    colorMatrix5.setSaturation(1.3f);
                    colorMatrix.postConcat(colorMatrix5);
                }
                int i6 = hg0Var.y;
                if (i6 != 10) {
                    ColorMatrix colorMatrix6 = new ColorMatrix();
                    colorMatrix6.setSaturation(i6 / 10.0f);
                    colorMatrix.postConcat(colorMatrix6);
                }
                paint.setColorFilter(new ColorMatrixColorFilter(colorMatrix));
            }
        }
        float fMax = Math.max(1, Math.min(100, i2));
        if (!hg0Var.v) {
            hg0Var.v = true;
            ValueAnimator valueAnimator2 = hg0Var.A;
            if (valueAnimator2 != null) {
                valueAnimator2.cancel();
            }
            hg0Var.s = fMax;
            hg0Var.r = fMax;
            String str = hg0Var.m;
            Typeface typeface = hg0Var.n;
            Typeface typeface2 = hg0Var.o;
            Runnable previewReady = hg0Var::c;
            if (ResolutionPreviewView.B != null && str.equals(ResolutionPreviewView.C)) {
                previewReady.run();
            } else {
                ResolutionPreviewView.E.add(previewReady);
                if (!str.equals(ResolutionPreviewView.D)) {
                    ResolutionPreviewView.D = str;
                    Handler handler = new Handler(Looper.getMainLooper());
                    new Thread(() -> {
                        Bitmap bitmapA;
                        try {
                            bitmapA = ResolutionPreviewView.a(str, typeface, typeface2);
                        } catch (Throwable unused) {
                            bitmapA = null;
                        }
                        final Bitmap resultBitmap = bitmapA;
                        handler.post(() -> {
                            if (str.equals(ResolutionPreviewView.D)) {
                                ResolutionPreviewView.D = null;
                                ArrayList arrayList = ResolutionPreviewView.E;
                                ArrayList arrayListCopy = new ArrayList(arrayList);
                                arrayList.clear();
                                if (resultBitmap == null) {
                                    return;
                                }
                                ResolutionPreviewView.B = resultBitmap;
                                ResolutionPreviewView.C = str;
                                for (int iIdx = 0; iIdx < arrayListCopy.size(); iIdx++) {
                                    ((Runnable) arrayListCopy.get(iIdx)).run();
                                }
                            }
                        });
                    }, "zayon-mr-preview").start();
                }
            }
        } else if (fMax != hg0Var.s) {
            ValueAnimator valueAnimator = hg0Var.A;
            if (valueAnimator != null) {
                valueAnimator.cancel();
            }
            hg0Var.s = fMax;
            float f3 = hg0Var.r;
            ValueAnimator valueAnimatorOfFloat = ValueAnimator.ofFloat(0.0f, 1.0f);
            hg0Var.A = valueAnimatorOfFloat;
            valueAnimatorOfFloat.setDuration(340L);
            hg0Var.A.setInterpolator(new PathInterpolator(0.33f, 1.0f, 0.68f, 1.0f));
            hg0Var.A.addUpdateListener(new ViewValueAnimatorListener(hg0Var, f3, fMax, 0));
            hg0Var.A.start();
        } else if (z3) {
            hg0Var.c();
        }
    }
}
