package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;
import java.util.HashSet;

public abstract class uv0 {
    public static synchronized boolean a(Context context, String str) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.applyScanGuard(context, str);
    }

    public static synchronized void q(Context context, String str) {
        try {
            SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_scan_guard", 0);
            HashSet<String> hashSet = new HashSet<>(sharedPreferences.getStringSet("holders", new HashSet<>()));
            if (hashSet.remove(str)) {
                sharedPreferences.edit().putStringSet("holders", hashSet).commit();
            }
            if (hashSet.isEmpty() && sharedPreferences.getBoolean("saved", false)) {
                PrivilegeManager v1VarE = PrivilegeManager.e(context);
                if (v1VarE.n() == null) {
                    return;
                }
                if (!EffectRecovery.restore(v1VarE, sharedPreferences, "prev_wifi", "global wifi_scan_always_enabled", "null|[01]")
                        || !EffectRecovery.restore(v1VarE, sharedPreferences, "prev_ble", "global ble_scan_always_enabled", "null|[01]")) {
                    return;
                }
                sharedPreferences.edit().remove("saved").remove("prev_wifi").remove("prev_ble").commit();
            }
        } catch (Throwable th) {
            throw th;
        }
    }
}
