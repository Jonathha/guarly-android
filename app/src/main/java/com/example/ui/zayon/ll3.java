package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import com.zayon.optimize.core.ZyCore;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ll3.smali (original class name: ll3), cross-checked
 * against the smali.
 *
 * Battery saver ("hemat baterai"): ll3(Context), c(Context), a(), d() via ZyCore.ovCmd(10/11/26),
 * uv0.a/q("hemat"), PowerManager.isPowerSaveMode(), and "zayon_hemat_baterai" SharedPreferences
 * (used by GfxProfileApplier.c/ll3.c, rc, q20).
 */
public final class ll3 {
    public boolean a;
    public boolean b;
    public Object c;
    public Object d;

    public ll3(Context context) {
        Context applicationContext = context.getApplicationContext();
        this.c = applicationContext;
        this.d = applicationContext.getSharedPreferences("zayon_hemat_baterai", 0);
    }

    public static boolean c(Context context) {
        return context.getSharedPreferences("zayon_hemat_baterai", 0).getBoolean("on", false);
    }

    public synchronized boolean a() {
        BatterySaver helper = new BatterySaver((Context) this.c);
        helper.closed = this.a; helper.extraCommandSent = this.b;
        boolean result = helper.enableBatterySaver(); this.b = helper.extraCommandSent; return result;
    }

    public synchronized void d() {
        new BatterySaver((Context) this.c).disableBatterySaver();
    }
}
