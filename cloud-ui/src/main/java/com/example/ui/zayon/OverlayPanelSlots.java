package com.example.ui.zayon;

import android.content.SharedPreferences;
import android.os.SystemClock;

final class OverlayPanelSlots {

    // Owns slot lookup, the editing state, assignment persistence and catalog selection.
    static int indexOf(OverlayPanelView panel, int i) {
        for (int i2 = 0; i2 < panel.v; i2++) {
            if (panel.u[i2] == i) {
                return i2;
            }
        }
        return -1;
    }

    static void setEditing(OverlayPanelView panel, boolean z) {
        OverlayFeatureSlotsView hm0Var;
        if (panel.w == z) {
            return;
        }
        panel.w = z;
        long jUptimeMillis = SystemClock.uptimeMillis();
        int i = 0;
        while (true) {
            hm0Var = panel.G;
            OverlayPanelView dm0Var = hm0Var.h;
            if (i >= dm0Var.v) {
                break;
            }
            boolean z2 = dm0Var.u[i] >= 0;
            long j = -1;
            hm0Var.k[i] = (z && z2) ? jUptimeMillis : -1L;
            long[] jArr = hm0Var.l;
            if (z && z2) {
                j = jUptimeMillis;
            }
            jArr[i] = j;
            i++;
        }
        hm0Var.invalidate();
        OverlayControlsView yl0Var = panel.J;
        boolean z3 = yl0Var.editing();
        yl0Var.s = !z3;
        yl0Var.r = jUptimeMillis;
        if (!z3) {
            yl0Var.q = jUptimeMillis;
        }
        yl0Var.invalidate();
        if (z) {
            panel.t.C();
        }
        panel.Q = 0L;
        panel.postOnAnimation(panel.R);
    }

    static void assign(OverlayPanelView panel, int i, int i2) {
        int[] iArr = panel.u;
        int i3 = iArr[i];
        iArr[i] = i2;
        long jUptimeMillis = SystemClock.uptimeMillis();
        OverlayFeatureSlotsView hm0Var = panel.G;
        hm0Var.j[i] = jUptimeMillis;
        OverlayPanelView dm0Var = hm0Var.h;
        boolean z = dm0Var.u[i] >= 0;
        long[] jArr = hm0Var.k;
        boolean z2 = dm0Var.w;
        long j = -1;
        jArr[i] = (z2 && z) ? jUptimeMillis : -1L;
        long[] jArr2 = hm0Var.l;
        if (z2 && z) {
            j = jUptimeMillis;
        }
        jArr2[i] = j;
        if (!z) {
            hm0Var.m[i] = jUptimeMillis;
        }
        hm0Var.invalidate();
        OverlayFeatureCatalogView zl0Var = panel.H;
        if (i3 >= 0 && i3 < zl0Var.j) {
            zl0Var.l[i3] = zl0Var.h.e(i3) < 0;
            zl0Var.k[i3] = jUptimeMillis;
        }
        if (i2 >= 0 && i2 < zl0Var.j) {
            zl0Var.l[i2] = zl0Var.h.e(i2) < 0;
            zl0Var.k[i2] = jUptimeMillis;
        }
        persistAssignments(panel, iArr);
        panel.f();
    }

    private static void persistAssignments(OverlayPanelView panel, int[] iArr) {
        gp3 gp3Var = panel.t.k;
        gp3Var.getClass();
        StringBuilder sb = new StringBuilder();
        for (int i4 = 0; i4 < iArr.length; i4++) {
            if (i4 > 0) {
                sb.append(',');
            }
            sb.append(iArr[i4]);
        }
        ((SharedPreferences) gp3Var.i).edit().putString("slots", sb.toString()).apply();
    }

    static void releaseCatalog(OverlayPanelView panel, float x3, float y3) {
        int iA2 = panel.H.a(x3, y3);
        int i11 = panel.T;
        if (iA2 == i11) {
            int iE = panel.e(i11);
            if (iE >= 0) {
                panel.m(iE, -1);
            } else {
                int iE2 = panel.e(-1);
                if (iE2 < 0) {
                    panel.K.a(0, panel.s.a.getString(com.example.guarly.cloud.resources.R.string.tp_pl_menu_full));
                } else {
                    panel.m(iE2, i11);
                }
            }
        }
    }
}
