package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import com.zayon.optimize.core.ZyCore;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/r1.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/r1.smali
 *
 * PARTIAL, on purpose. R8-merged 4-case Runnable:
 *   case 0 (:pswitch_2) -> PrivilegeManager root check callback (updates zayon_access/root_ok, calls h())
 *   case 1 (:pswitch_1) -> AdbConnectionKeeper keep-alive / heal call f(boolean)
 *   default             -> ForegroundAppWatcher crash/close notify into OverlayPanelController/GfxProfileApplier
 * Case 2 (:pswitch_0, bw GameLab booster controller) belongs to unrecovered Group C and is omitted.
 * Shared helpers stay by reference (PrivilegeManager, AdbConnectionKeeper, ForegroundAppWatcher,
 * OverlayPanelController, GfxProfileApplier, ku0, z21, ZyCore). Name preserved.
 */
public final /* synthetic */ class r1 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ boolean i;
    public final /* synthetic */ Object j;

    public /* synthetic */ r1(Object obj, boolean z, int i) {
        this.h = i;
        this.j = obj;
        this.i = z;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 0:
                PrivilegeManager privilegeManager = (PrivilegeManager) this.j;
                boolean z = this.i;
                privilegeManager.j = false;
                privilegeManager.i = z ? 4 : 3;
                privilegeManager.a.getSharedPreferences("zayon_access", 0).edit().putBoolean("root_ok", z).apply();
                privilegeManager.h();
                return;
            case 1:
                ((AdbConnectionKeeper) this.j).f(this.i);
                return;
            case 2:
                return;
        }
    }
}
