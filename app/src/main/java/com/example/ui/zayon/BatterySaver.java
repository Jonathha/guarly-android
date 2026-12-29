package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import com.zayon.optimize.core.ZyCore;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ll3.smali (original class name: ll3).
 *
 * Battery saver ("hemat baterai") of the floating panel (OverlayPanelController field "o", now batterySaver).
 *
 * ll3 is an R8-merged class: besides this role the smali also holds the constructor
 * <init>(ji2, s93, if3), the static initializer and b(boolean) (implements ol3), none of which are used by the
 * panel and which stay in ll3. Only the battery-saver slice is recovered here, exactly as in the smali:
 *   - constructor <init>(Context);
 *   - static c(Context)   -> isBatterySaverOn;
 *   - a()  declared-synchronized -> enableBatterySaver;
 *   - d()  declared-synchronized -> disableBatterySaver.
 * Evidence for the role: SharedPreferences file "zayon_hemat_baterai" (keys "on", "applied", "saver_by_us"),
 * feature key "hemat" passed to uv0.a / uv0.q, PowerManager.isPowerSaveMode(), the thread name
 * "zayon-hemat-close" started by OverlayPanelController and the panel string hd_batt_saver_off.
 *
 * Original members: a = closed, b = extraCommandSent, c = appContext (Object in the smali, always a Context here),
 * d = prefs (Object in the smali, always a SharedPreferences here).
 */
public final class BatterySaver {
    /** Smali field a: set by lk0 on shutdown; makes enableBatterySaver() return false. */
    public boolean closed;
    /** Smali field b: set after the first successful command; while false ovCmd(11) is appended once. */
    public boolean extraCommandSent;
    public final Context appContext;
    public final SharedPreferences prefs;

    public BatterySaver(Context context) {
        Context applicationContext = context.getApplicationContext();
        this.appContext = applicationContext;
        this.prefs = applicationContext.getSharedPreferences("zayon_hemat_baterai", 0);
    }

    /** Original static method c(Context): reads the saved "on" flag. */
    public static boolean isBatterySaverOn(Context context) {
        return context.getSharedPreferences("zayon_hemat_baterai", 0).getBoolean("on", false);
    }

    /** Original method a(). Returns true when the saver command was executed. */
    public synchronized boolean enableBatterySaver() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.enableBatterySaver(this);
    }

    /** Original method d(). */
    public synchronized void disableBatterySaver() {
        uv0.q(this.appContext, "hemat");
        if (this.prefs.getBoolean("applied", false)) {
            PrivilegeManager v1Instance = PrivilegeManager.e(this.appContext);
            if (v1Instance.n() == null) {
                com.example.data.logs.AppLogStore.warn("power", "Restauração de economia de bateria aguarda acesso shell");
                return;
            }
            if (this.prefs.getBoolean("saver_by_us", false)) {
                int status = v1Instance.l("settings put global low_power 0").b;
                if (status != 0) com.example.data.logs.AppLogStore.warn("power", "Restauração de economia não confirmada: código " + status);
                if (status != 0) return;
                PowerManager pm = (PowerManager) this.appContext.getSystemService("power");
                if (pm == null || pm.isPowerSaveMode()) return;
            }
            this.prefs.edit().remove("applied").remove("saver_by_us").commit();
        }
    }
}
