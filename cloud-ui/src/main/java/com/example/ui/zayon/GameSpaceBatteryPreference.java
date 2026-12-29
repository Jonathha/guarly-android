package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;

/** Same saved preference consumed by the installed battery-saver engine. */
final class GameSpaceBatteryPreference {
    private GameSpaceBatteryPreference() {}
    static boolean toggle(Context context) {
        SharedPreferences preferences = context.getApplicationContext().getSharedPreferences(
                "zayon_hemat_baterai", Context.MODE_PRIVATE);
        boolean desired = !preferences.getBoolean("on", false);
        preferences.edit().putBoolean("on", desired).apply();
        return desired;
    }
}
