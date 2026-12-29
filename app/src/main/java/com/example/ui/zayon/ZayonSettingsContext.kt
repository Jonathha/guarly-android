package com.example.ui.zayon

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList

private fun settingsPrefs(c: Context) = c.getSharedPreferences("ff_zayon_settings", Context.MODE_PRIVATE)

fun zayonSettingsContext(base: Context): Context {
    if (Build.VERSION.SDK_INT >= 33) return base
    val prefs = settingsPrefs(base)
    val config = Configuration()
    var changed = false
    if (Build.VERSION.SDK_INT < 31 && prefs.contains("night")) {
        config.uiMode = if (prefs.getBoolean("night", false)) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        changed = true
    }
    if (prefs.contains("locale")) {
        config.setLocales(LocaleList.forLanguageTags(prefs.getString("locale", "").orEmpty()))
        changed = true
    }
    return if (changed) base.createConfigurationContext(config) else base
}

