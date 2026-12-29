package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: CaptureResult. No independent state. */
final class OverlayPanelControllerCaptureResult {
    private OverlayPanelControllerCaptureResult() {}

    static void a0(OverlayPanelController controller) {
        RamCleanResult cleanResult;
        if (controller.P0 && controller.Q0 && (cleanResult = controller.R0) != null && controller.S0 == null) {
            if (controller.M || !controller.f) {
                controller.P0 = false;
                return;
            }
            if (!cleanResult.a) {
                controller.P0 = false;
                controller.S();
                controller.X(3, controller.a.getString(com.example.guarly.cloud.resources.R.string.hd_ram_fail));
                return;
            }
            float[] fArrD0 = controller.d0();
            float f = (fArrD0[2] / 2.0f) + fArrD0[0];
            float f2 = controller.j.e;
            RamCleanEffectView ramCleanView = new RamCleanEffectView(controller.j, cleanResult, f * f2, ((fArrD0[3] / 2.0f) + fArrD0[1]) * f2, new eg2(10, controller, cleanResult, false));
            try {
                OverlayTheme theme = controller.j;
                controller.b(ramCleanView, controller.H(theme.f, theme.g, false));
                controller.S0 = ramCleanView;
                ramCleanView.animator.start();
            } catch (RuntimeException unused) {
                controller.P0 = false;
                controller.S();
            }
        }
    }

    static void v(OverlayPanelController controller) {
        fw0 fw0Var = controller.c0;
        if (fw0Var == null) {
            return;
        }
        controller.M(fw0Var);
        controller.M(controller.d0);
        controller.c0 = null;
        controller.d0 = null;
        controller.l.removeCallbacks(controller.f0);
        ec ecVar = controller.w;
        if (ecVar != null) {
            ecVar.setAlpha(controller.H[8]);
        }
        controller.l.removeCallbacks(controller.g0);
        if (!controller.M && !controller.a0) {
            controller.Y = true;
            controller.y();
        }
        Bitmap bitmap = controller.e0;
        if (bitmap != null) {
            bitmap.recycle();
            controller.e0 = null;
        }
    }

    static void y(OverlayPanelController controller) {
        if (controller.M || controller.a0 || !controller.Y || !controller.Z) {
            return;
        }
        controller.a0 = true;
        Uri uri = controller.b0;
        Context context = controller.a;
        if (uri != null) {
            controller.X(1, context.getString(com.example.guarly.cloud.resources.R.string.hd_saved_gallery, hw0.a));
        } else {
            controller.X(2, context.getString(com.example.guarly.cloud.resources.R.string.hd_screenshot_fail));
            xm.i(controller.a, new long[]{0, 40});
        }
    }
}
