package com.example.ui.zayon;

import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.DisplayCutout;
import android.view.WindowManager;
import java.util.ArrayList;

/** Extracted controller operations: DisplayGeometry. No independent state. */
final class OverlayPanelControllerDisplayGeometry {
    private OverlayPanelControllerDisplayGeometry() {}

    static void E(OverlayPanelController controller) {
        controller.z();
        OverlayWidgetLayout.refreshMonitor(controller.h0);
        OverlayWidgetLayout.refreshTimer(controller.i0);
        mk mkVar = controller.l0;
        if (mkVar != null && mkVar.e != null) {
            mkVar.b();
        }
        kc0 kc0Var = controller.q0;
        if (kc0Var != null && !((ArrayList) kc0Var.h).isEmpty()) {
            kc0Var.c();
            kc0Var.b();
        }
        int i = 0;
        while (true) {
            fr[] frVarArr = controller.r0;
            if (i >= frVarArr.length) {
                break;
            }
            fr frVar = frVarArr[i];
            if (frVar != null) {
                if (frVar.d != null) {
                    frVar.f();
                    frVar.e();
                }
                controller.J(controller.k.b(i));
            }
            i++;
        }
        EdgeDockGuideView g51Var = controller.u;
        OverlayTheme panelTheme = controller.j;
        OverlayDockPresentation.refreshLauncher(controller, g51Var, panelTheme);
        // The open editor owns a full-screen touch window too. Rotate its actual
        // window rather than only the launcher's panel, keeping the draft alive.
        ic0 editor = controller.p0;
        if (editor != null && editor.getLayoutParams() instanceof WindowManager.LayoutParams) {
            WindowManager.LayoutParams params = (WindowManager.LayoutParams) editor.getLayoutParams();
            params.width = panelTheme.f;
            params.height = panelTheme.g;
            try {
                controller.i.updateViewLayout(editor, params);
                editor.requestApplyInsets();
            } catch (RuntimeException failure) {
                com.example.data.logs.AppLogStore.error("overlay", "Falha ao redimensionar editor de macro", failure);
                controller.k();
            }
        }
    }

    static void f(OverlayPanelController controller) {
        if (controller.M) {
            return;
        }
        DisplayMetrics displayMetrics = new DisplayMetrics();
        controller.i.getDefaultDisplay().getRealMetrics(displayMetrics);
        if (controller.i.getDefaultDisplay().getRotation() == controller.K) {
            int i = displayMetrics.widthPixels;
            OverlayTheme theme = controller.j;
            if (i == theme.f && displayMetrics.heightPixels == theme.g) {
                controller.updateResolutionTouchMappingState(controller.K, i, displayMetrics.heightPixels);
                return;
            }
        }
        controller.E();
    }

    static int q(OverlayPanelController controller) {
        return brightness(controller.a, controller.L);
    }

    static int brightness(Context context, float f) {
        if (f >= 0.0f) {
            return Math.round(f * 100.0f);
        }
        try {
            int i = Settings.System.getInt(context.getContentResolver(), "screen_brightness");
            int identifier = context.getResources().getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android");
            int i2 = 255;
            int integer = identifier != 0 ? context.getResources().getInteger(identifier) : 255;
            if (integer > 0) {
                i2 = integer;
            }
            return Math.max(0, Math.min(100, Math.round((i * 100.0f) / i2)));
        } catch (Exception unused) {
            return 64;
        }
    }

    static void refreshResolutionTouchMapping(OverlayPanelController controller) {
        if (controller.M) return;
        try {
            Display display = controller.i.getDefaultDisplay();
            DisplayMetrics metrics = new DisplayMetrics();
            display.getRealMetrics(metrics);
            controller.updateResolutionTouchMappingState(display.getRotation(), metrics.widthPixels, metrics.heightPixels);
        } catch (RuntimeException | LinkageError failure) {
            com.example.data.logs.AppLogStore.error("overlay", "Falha ao atualizar geometria após resolução", failure);
        }
    }

    static void z(OverlayPanelController controller) {
        EdgeDockGuideView g51Var;
        DisplayCutout displayCutout;
        int safeInsetRight;
        DisplayMetrics displayMetrics = new DisplayMetrics();
        WindowManager windowManager = controller.i;
        windowManager.getDefaultDisplay().getRealMetrics(displayMetrics);
        int i = displayMetrics.widthPixels;
        OverlayTheme theme = controller.j;
        theme.f = i;
        theme.g = displayMetrics.heightPixels;
        theme.e = i / 1280.0f;
        int rotation = windowManager.getDefaultDisplay().getRotation();
        controller.K = rotation;
        int i2 = theme.f;
        int i3 = theme.g;
        int safeInsetLeft = 0;
        controller.updateResolutionTouchMappingState(rotation, i2, i3);
        ArrayList arrayList = controller.J;
        arrayList.clear();
        int i4 = Build.VERSION.SDK_INT;
        if (i4 >= 29) {
            DisplayCutout cutout = windowManager.getDefaultDisplay().getCutout();
            if (cutout != null) {
                arrayList.addAll(cutout.getBoundingRects());
                safeInsetLeft = cutout.getSafeInsetLeft();
                safeInsetRight = cutout.getSafeInsetRight();
            } else {
                safeInsetRight = 0;
            }
        } else if (i4 < 28 || (g51Var = controller.u) == null || g51Var.getRootWindowInsets() == null || (displayCutout = controller.u.getRootWindowInsets().getDisplayCutout()) == null) {
            safeInsetRight = 0;
        } else {
            arrayList.addAll(displayCutout.getBoundingRects());
            safeInsetLeft = displayCutout.getSafeInsetLeft();
            safeInsetRight = displayCutout.getSafeInsetRight();
        }
        scalePanel(theme, safeInsetLeft, safeInsetRight);
    }

    static void scalePanel(OverlayTheme theme, int safeInsetLeft, int safeInsetRight) {
        theme.h = safeInsetLeft;
        theme.i = safeInsetRight;
        float fMax = Math.max(0.0f, ((Math.max(safeInsetLeft, safeInsetRight) > 0 ? (theme.b * 8.0f) + Math.max(safeInsetLeft, safeInsetRight) : 0.0f) - ((theme.f / 1280.0f) * 28.0f)) / 0.95625f);
        theme.d = fMax;
        theme.c = pj.b(fMax, 2.0f, theme.f, 1280.0f);
    }
}
