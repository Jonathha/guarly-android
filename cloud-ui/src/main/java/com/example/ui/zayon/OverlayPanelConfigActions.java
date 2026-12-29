package com.example.ui.zayon;

import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.WindowManager;
import java.util.Iterator;
import java.util.TreeSet;

final class OverlayPanelConfigActions {
    static void touchControlConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var4 = panel.t;
        if (dl0Var4.p0 == null && !dl0Var4.M && dl0Var4.f) {
            if (dl0Var4.openConfig(panel,
                    () -> new ic0(dl0Var4.j, dl0Var4.k.J(), dl0Var4.k.I(), dl0Var4.s.c.d(), new ok0(dl0Var4)),
                    view -> dl0Var4.H(dl0Var4.j.f, dl0Var4.j.g, true),
                    view -> dl0Var4.p0 = view)) {
                kc0 kc0Var = dl0Var4.q0;
                if (kc0Var != null && !kc0Var.b) {
                    kc0Var.b = true;
                    kc0Var.b();
                }
            }
        }
    }

    static void refreshRateConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var5 = panel.t;
        if (dl0Var5.t0 == null && !dl0Var5.M && dl0Var5.f) {
            dl0Var5.openConfig(panel, () -> {
                int[] iArr;
                OverlayTheme ck0Var2 = dl0Var5.j;
                Context context = dl0Var5.a;
                int[] iArr2 = GfxProfileApplier.a;
                DisplayManager displayManager = (DisplayManager) context.getSystemService("display");
                Display display = displayManager != null ? displayManager.getDisplay(0) : null;
                if (display == null) {
                    iArr = new int[0];
                } else {
                    Display.Mode mode = display.getMode();
                    TreeSet treeSet = new TreeSet();
                    for (Display.Mode mode2 : display.getSupportedModes()) {
                        if (mode2.getPhysicalWidth() == mode.getPhysicalWidth() && mode2.getPhysicalHeight() == mode.getPhysicalHeight()) {
                            treeSet.add(Integer.valueOf(Math.round(mode2.getRefreshRate())));
                        }
                    }
                    int size = treeSet.size();
                    int[] iArr3 = new int[size];
                    Iterator it = treeSet.iterator();
                    while (it.hasNext()) {
                        size--;
                        iArr3[size] = ((Integer) it.next()).intValue();
                    }
                    iArr = iArr3;
                }
                int selected = BatterySaver.isBatterySaverOn(dl0Var5.a)
                        ? GfxProfileApplier.n(dl0Var5.a, dl0Var5.b).a
                        : GfxProfileApplier.confirmedRefreshRate(dl0Var5.a, dl0Var5.b);
                return new hs0(ck0Var2, iArr, selected, dl0Var5.s.c.d(), new pk0(dl0Var5));
            }, view -> dl0Var5.H(dl0Var5.j.f, dl0Var5.j.g, true),
                    view -> dl0Var5.t0 = view);
        }
    }

    static void ballAppearanceConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var6 = panel.t;
        if (dl0Var6.u0 == null && !dl0Var6.M && dl0Var6.f) {
            dl0Var6.openConfig(panel,
                    () -> new ml0(dl0Var6.j, dl0Var6.k.F(), new qk0(dl0Var6)),
                    view -> dl0Var6.H(dl0Var6.j.f, dl0Var6.j.g, true),
                    view -> dl0Var6.u0 = view);
        }
    }

    static void resolutionConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var9 = panel.t;
        if (dl0Var9.T0 == null && !dl0Var9.M) {
            WindowManager.LayoutParams[] openedParams = new WindowManager.LayoutParams[1];
            dl0Var9.openConfig(panel,
                    () -> new OverlayResolutionView(dl0Var9.j, gt0.a(dl0Var9.a), DisplayResolutionApplier.a(dl0Var9.a), DisplayResolutionApplier.i(dl0Var9.a).getBoolean("set_rec", true), new OverlayResolutionBridge(dl0Var9)),
                    view -> {
                        WindowManager.LayoutParams params = dl0Var9.H(-1, -1, true);
                        params.softInputMode = 50;
                        openedParams[0] = params;
                        return params;
                    }, view -> {
                        dl0Var9.T0 = view;
                        dl0Var9.U0 = openedParams[0];
                    });
        }
    }

    static void monitoringConfig(OverlayPanelView panel) {
        t00 t00Var;
        OverlayPanelController dl0Var11 = panel.t;
        if (dl0Var11.j0 == null && !dl0Var11.M && (t00Var = dl0Var11.h0) != null) {
            yf0[] yf0VarArr = new yf0[1];
            dl0Var11.openConfig(panel, () -> {
                yf0 yf0Var = new yf0(dl0Var11.j, t00Var.q, (boolean[]) t00Var.p.clone(), new vx2(10, dl0Var11, yf0VarArr, false));
                yf0VarArr[0] = yf0Var;
                return yf0Var;
            }, view -> dl0Var11.H(dl0Var11.j.f, dl0Var11.j.g, true),
                    view -> dl0Var11.j0 = view);
        }
    }

    static void returnToApp(OverlayPanelView panel) {
        OverlayPanelController dl0Var16 = panel.t;
        dl0Var16.Q(false);
        Context context2 = dl0Var16.a;
        Intent launchIntentForPackage = context2.getPackageManager().getLaunchIntentForPackage(context2.getPackageName());
        if (launchIntentForPackage != null) {
            launchIntentForPackage.addFlags(270532608);
            try {
                context2.startActivity(launchIntentForPackage);
            } catch (RuntimeException unused) {
            }
        }
    }

    static void dismissPanel(OverlayPanelView panel) {
        panel.t.w(null, true);
    }
}
