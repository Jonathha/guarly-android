package com.example.ui.zayon;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicBoolean;

final class OverlayPanelDeviceActions {
    static void featureFour(OverlayPanelView panel) {
        OverlayPanelController dl0Var12 = panel.t;
        if (dl0Var12.m0 == null && !dl0Var12.o0 && !dl0Var12.M && dl0Var12.l0 != null) {
            dl0Var12.o0 = true;
            if (dl0Var12.z != null) {
                dl0Var12.l.removeCallbacks(dl0Var12.z1);
                dl0Var12.M(dl0Var12.z);
                dl0Var12.z = null;
                dl0Var12.B = false;
                dl0Var12.g0(false);
            }
            if (PrivilegeManager.e(dl0Var12.a).n() == null) {
                dl0Var12.T(null);
            } else {
                dl0Var12.l0.c(true);
                t00 t00Var2 = dl0Var12.h0;
                if (t00Var2 != null && !t00Var2.l) {
                    t00Var2.l = true;
                    t00Var2.a();
                }
                kc0 kc0Var2 = dl0Var12.q0;
                if (kc0Var2 != null) {
                    kc0Var2.d(true);
                }
                for (fr frVar2 : dl0Var12.r0) {
                    if (frVar2 != null) {
                        frVar2.g = true;
                        frVar2.a();
                    }
                }
                dl0Var12.l.postDelayed(new dk0(dl0Var12, 4), 200L);
            }
        }
    }

    static void batteryConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var13 = panel.t;
        if (!dl0Var13.J0 && !dl0Var13.M) {
            if (dl0Var13.batterySaver.prefs.getBoolean("on", false)) {
                dl0Var13.J0 = true;
                dl0Var13.m.execute(new dk0(dl0Var13, 8));
            } else if (PrivilegeManager.e(dl0Var13.batterySaver.appContext).n() != null) {
                dl0Var13.J0 = true;
                dl0Var13.K0 = false;
                dl0Var13.L0 = null;
                dk0 dk0Var2 = new dk0(dl0Var13, 9);
                if (dl0Var13.z == null || dl0Var13.B) {
                    dk0Var2.run();
                } else {
                    dl0Var13.w(dk0Var2, false);
                }
                dl0Var13.m.execute(new dk0(dl0Var13, 10));
            } else {
                OverlayPanelView dm0Var6 = dl0Var13.z;
                if (dm0Var6 != null) {
                    dm0Var6.n(2, dl0Var13.a.getString(com.example.guarly.cloud.resources.R.string.hd_enable_access));
                }
            }
        }
    }

    static void featureEleven(OverlayPanelView panel) {
        OverlayPanelController dl0Var18 = panel.t;
        Context context3 = dl0Var18.a;
        Handler handler2 = dl0Var18.l;
        long jUptimeMillis = SystemClock.uptimeMillis();
        if (!dl0Var18.V && dl0Var18.c0 == null && jUptimeMillis - dl0Var18.W >= 800) {
            if (PrivilegeManager.e(context3).n() == null) {
                OverlayPanelView dm0Var8 = dl0Var18.z;
                if (dm0Var8 != null) {
                    dm0Var8.n(2, context3.getString(com.example.guarly.cloud.resources.R.string.hd_enable_access));
                }
            } else {
                dl0Var18.V = true;
                dl0Var18.W = jUptimeMillis;
                dl0Var18.a0 = false;
                dl0Var18.Z = false;
                dl0Var18.Y = false;
                dl0Var18.b0 = null;
                if (dl0Var18.z != null) {
                    handler2.removeCallbacks(dl0Var18.z1);
                    dl0Var18.M(dl0Var18.z);
                    dl0Var18.z = null;
                    dl0Var18.B = false;
                    dl0Var18.g0(false);
                }
                dl0Var18.w.setVisibility(4);
                OverlayPanelController.R(dl0Var18.x, false);
                dl0Var18.f0(dl0Var18.w, dl0Var18.x);
                t00 t00Var3 = dl0Var18.h0;
                if (t00Var3 != null && !t00Var3.l) {
                    t00Var3.l = true;
                    t00Var3.a();
                }
                mk mkVar = dl0Var18.l0;
                if (mkVar != null) {
                    mkVar.c(true);
                }
                v10 v10Var2 = dl0Var18.i0;
                if (v10Var2 != null && !v10Var2.j) {
                    v10Var2.j = true;
                    u10 u10Var = v10Var2.f;
                    if (u10Var != null) {
                        u10Var.setVisibility(4);
                    }
                }
                kc0 kc0Var3 = dl0Var18.q0;
                if (kc0Var3 != null) {
                    kc0Var3.d(true);
                }
                for (fr frVar3 : dl0Var18.r0) {
                    if (frVar3 != null) {
                        frVar3.g = true;
                        frVar3.a();
                    }
                }
                String str = dl0Var18.b;
                AtomicBoolean atomicBoolean = new AtomicBoolean();
                handler2.postDelayed(new OverlayDispatch(dl0Var18, 1, atomicBoolean), 8200L);
                handler2.postDelayed(new kk0(dl0Var18, atomicBoolean, str, 0), 200L);
            }
        }
    }
}
