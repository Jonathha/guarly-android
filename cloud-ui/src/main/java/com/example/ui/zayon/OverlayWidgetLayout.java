package com.example.ui.zayon;

import android.content.SharedPreferences;
import android.view.WindowManager;

final class OverlayWidgetLayout {
    private OverlayWidgetLayout() {}

    static void refreshMonitor(t00 t00Var) {
        if (t00Var != null) {
            OverlayTheme theme = t00Var.a;
            a91 a91Var = t00Var.c;
            if (t00Var.e != null) {
                float f = theme.e;
                t00Var.f.e(f);
                WindowManager.LayoutParams layoutParams = t00Var.g;
                int iMax = Math.max(Math.round(theme.b * 48.0f), Math.round(theme.e * 36.0f));
                layoutParams.height = iMax;
                layoutParams.width = iMax;
                WindowManager.LayoutParams layoutParams2 = t00Var.h;
                wf0 wf0Var = t00Var.f;
                layoutParams2.width = Math.max(1, (int) Math.ceil(wf0Var.a(wf0Var.E) * wf0Var.i));
                t00Var.h.height = Math.round(36.0f * f);
                t00Var.e.invalidate();
                t00Var.e(((SharedPreferences) a91Var.i).getFloat("x", 24.0f) * f, ((SharedPreferences) a91Var.i).getFloat("y", 16.0f) * f);
                t00Var.h();
            }
        }
    }

    static void refreshTimer(v10 v10Var) {
        if (v10Var != null) {
            SharedPreferences sharedPreferences = v10Var.d;
            OverlayTheme activeTheme = v10Var.a;
            u10 u10Var = v10Var.f;
            if (u10Var != null) {
                u10Var.c();
                WindowManager.LayoutParams layoutParams3 = v10Var.g;
                u10 u10Var2 = v10Var.f;
                float f2 = u10Var2.S.a.e;
                layoutParams3.width = Math.round((f2 * 41.0f) + (49.0f * f2) + u10Var2.C);
                v10Var.g.height = Math.round(activeTheme.e * 44.0f);
                v10Var.c(sharedPreferences.getFloat("x", 24.0f) * activeTheme.e, sharedPreferences.getFloat("y", v10Var.a()) * activeTheme.e);
                u10 u10Var3 = v10Var.f;
                if (u10Var3 != null) {
                    try {
                        v10Var.b.updateViewLayout(u10Var3, v10Var.g);
                    } catch (RuntimeException unused) {
                    }
                }
            }
        }
    }
}
