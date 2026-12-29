package com.example.ui.zayon;

import android.content.SharedPreferences;

/** Restore-only support for device-global Android settings; no cloud or native dependency.
 * The setting must be selected by the recovery caller, never from persisted data.
 */
public final class EffectRecovery {
    private EffectRecovery() {}

    public static String read(PrivilegeManager shell, String setting, String allowed) {
        try {
            iu result = shell.l("settings get " + setting);
            if (result == null || !result.a() || result.a == null) return null;
            String value = result.a.trim();
            return value.matches(allowed) ? value : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    public static boolean restore(PrivilegeManager shell, SharedPreferences prefs, String key,
                                  String setting, String allowed) {
        try {
            if (!prefs.contains(key)) return false;
            String value = prefs.getString(key, null);
            if (value == null || !value.matches(allowed)) return false;
            if (value.equals(read(shell, setting, allowed))) return true;
            String command = "settings " + ("null".equals(value)
                    ? "delete " + setting : "put " + setting + " '" + value + "'");
            iu result = shell.l(command);
            return result != null && result.a() && value.equals(read(shell, setting, allowed));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }
}
