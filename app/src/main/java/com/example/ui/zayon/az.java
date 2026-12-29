package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;
import org.json.JSONObject;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/az.smali (original class name: az), cross-checked
 * against the smali.
 *
 * Preserved Zayon responsibilities:
 *  - Show-touches toggle & revert (Context, 3): a(), f() via ZyCore.ovCmd(12/20) & zayon_show_touches
 *  - Maintenance JSON model (String, boolean, String): b(String)
 */
public final class az {
    public boolean h;
    public Object i;
    public Object j;

    public az(Context context, int i) {
        Context applicationContext = context.getApplicationContext();
        this.i = applicationContext;
        this.j = applicationContext.getSharedPreferences("zayon_show_touches", 0);
    }

    public static az b(String str) {
        if (str != null && !str.isEmpty()) {
            try {
                JSONObject jSONObjectOptJSONObject = new JSONObject(str).optJSONObject("maintenance");
                if (jSONObjectOptJSONObject == null) {
                    return new az("", false, "");
                }
                return new az(jSONObjectOptJSONObject.optString("message", ""), jSONObjectOptJSONObject.optBoolean("enabled", false), jSONObjectOptJSONObject.optString("eta", ""));
            } catch (Exception unused) {
            }
        }
        return null;
    }

    public synchronized boolean a() {
        ShowTouchesHelper helper = new ShowTouchesHelper((Context) this.i);
        helper.closed = this.h; return helper.applyShowTouches();
    }

    public synchronized void f() {
        new ShowTouchesHelper((Context) this.i).restoreShowTouches();
    }

    public az(String str, boolean z, String str2) {
        this.h = z;
        this.i = str;
        this.j = str2;
    }
}
