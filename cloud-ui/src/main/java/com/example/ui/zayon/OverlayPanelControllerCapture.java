package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: Capture. No independent state. */
final class OverlayPanelControllerCapture {
    private OverlayPanelControllerCapture() {}

    static void A(OverlayPanelController controller, boolean z, Bitmap bitmap) {
        if (controller.M) {
            if (bitmap != null) {
                bitmap.recycle();
                return;
            }
            return;
        }
        t00 t00Var = controller.h0;
        if (t00Var != null && t00Var.l) {
            t00Var.l = false;
            t00Var.a();
        }
        v10 v10Var = controller.i0;
        if (v10Var != null && v10Var.j) {
            v10Var.j = false;
            u10 u10Var = v10Var.f;
            if (u10Var != null) {
                u10Var.setVisibility(0);
            }
        }
        mk mkVar = controller.l0;
        if (mkVar != null && controller.m0 == null && !controller.o0) {
            mkVar.c(false);
        }
        kc0 kc0Var = controller.q0;
        if (kc0Var != null) {
            kc0Var.d(false);
        }
        for (fr frVar : controller.r0) {
            if (frVar != null) {
                frVar.g = false;
                frVar.a();
            }
        }
        if (controller.f) {
            controller.w.setVisibility(0);
            OverlayPanelController.R(controller.x, true);
            controller.f0(controller.w, controller.x);
        }
        if (!z) {
            if (bitmap != null) {
                bitmap.recycle();
            }
            controller.a0 = true;
            controller.X(2, controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_screenshot_fail));
            xm.i(controller.a, new long[]{0, 40});
            return;
        }
        if (!controller.f) {
            if (bitmap != null) {
                bitmap.recycle();
            }
            controller.Y = true;
            controller.y();
            return;
        }
        Context context = controller.a;
        Handler handler = controller.l;
        float[] fArr = controller.H;
        float f = (fArr[2] / 2.0f) + fArr[0];
        OverlayTheme theme = controller.j;
        float f2 = theme.e;
        float f3 = f * f2;
        float f4 = ((fArr[3] / 2.0f) + fArr[1]) * f2;
        boolean z2 = "left".equals(controller.E) || "right".equals(controller.E);
        controller.e0 = bitmap;
        fw0 fw0Var = new fw0(controller.j, f3, f4, !z2, bitmap, new OverlayDnsFailureCallback(controller));
        controller.c0 = fw0Var;
        try {
            controller.b(fw0Var, controller.H(theme.f, theme.g, false));
            if (!z2) {
                controller.w.setAlpha(0.0f);
                handler.postDelayed(controller.f0, 500L);
            }
            RectF rectF = new RectF();
            controller.c0.a(rectF);
            View view = new View(context);
            view.setOnClickListener(new OverlayClickAction(7, controller));
            WindowManager.LayoutParams layoutParamsH = controller.H(Math.round(rectF.width()), Math.round(rectF.height()), true);
            layoutParamsH.x = Math.round(rectF.left);
            layoutParamsH.y = Math.round(rectF.top);
            try {
                controller.b(view, layoutParamsH);
                controller.d0 = view;
            } catch (RuntimeException unused) {
            }
            xm.i(context, new long[]{0, 10, 40, 10, 40, 18});
            handler.postDelayed(controller.g0, 560L);
        } catch (RuntimeException unused2) {
            controller.c0 = null;
            controller.Y = true;
            controller.y();
        }
    }

    static void T(OverlayPanelController controller, Bitmap bitmap) {
        controller.o0 = false;
        if (controller.M || controller.m0 != null) {
            if (bitmap != null) {
                bitmap.recycle();
                return;
            }
            return;
        }
        nk nkVar = new nk(controller.j, controller.k0, new nk0(controller));
        nkVar.l = bitmap;
        nkVar.invalidate();
        try {
            OverlayTheme theme = controller.j;
            controller.b(nkVar, controller.H(theme.f, theme.g, true));
            controller.m0 = nkVar;
            controller.n0 = bitmap;
            mk mkVar = controller.l0;
            lk lkVar = mkVar.e;
            if (lkVar == null) {
                return;
            }
            try {
                mkVar.b.removeViewImmediate(lkVar);
            } catch (RuntimeException unused) {
            }
            mkVar.e = null;
            mkVar.b();
        } catch (RuntimeException unused2) {
            if (bitmap != null) {
                bitmap.recycle();
            }
            controller.S();
        }
    }

    static Bitmap e(OverlayPanelController controller) {
        Bitmap bitmapA = hw0.a(controller.a);
        if (bitmapA == null) {
            return null;
        }
        try {
            float f = controller.j.e;
            int iMax = Math.max(1, Math.round(111.5f * f));
            int iMax2 = Math.max(1, Math.round(194.0f * f));
            int iMin = Math.min(iMax, bitmapA.getWidth());
            int iMin2 = Math.min(iMax2, bitmapA.getHeight());
            return Bitmap.createBitmap(bitmapA, Math.max(0, Math.min(bitmapA.getWidth() - iMin, (bitmapA.getWidth() / 2) - (iMin / 2))), Math.max(0, Math.min(bitmapA.getHeight() - iMin2, (bitmapA.getHeight() / 2) - (iMin2 / 2))), iMin, iMin2);
        } finally {
            bitmapA.recycle();
        }
    }
}
