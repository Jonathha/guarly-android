package com.example.ui.zayon;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ki0.smali (original class name: ki0).
 *
 * Notification blocker of the floating panel (OverlayPanelController field "n", now notificationBlocker).
 * Evidence for the role, all from the smali:
 *   - SharedPreferences file "zayon_notif_block" with the key "restore_to";
 *   - blockNotifications() saves NotificationManager.getCurrentInterruptionFilter() under "restore_to"
 *     and applies a new interruption filter (value returned by ZyCore.ovCmd(14, ...));
 *   - restoreNotifications() puts the saved filter back and removes "restore_to".
 *
 * Original members: a = appContext, b = notificationManager, c = prefs, d = destroyed,
 * a() = blockNotifications(), b() = restoreNotifications().
 */
public final class NotificationBlocker {
    public final Context appContext;
    public final NotificationManager notificationManager;
    public final SharedPreferences prefs;
    /** Set by OverlayPanelController on shutdown (smali field d, volatile); blocks any further blockNotifications(). */
    public volatile boolean destroyed;

    public NotificationBlocker(Context context) {
        Context applicationContext = context.getApplicationContext();
        this.appContext = applicationContext;
        this.notificationManager = (NotificationManager) context.getSystemService("notification");
        this.prefs = applicationContext.getSharedPreferences("zayon_notif_block", 0);
    }

    /** Original method a(). Returns true when the interruption filter was applied. */
    public final boolean blockNotifications() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.blockNotifications(this);
    }

    /** Original method b() (declared synchronized). Restores the saved interruption filter. */
    public final synchronized void restoreNotifications() {
        if (this.notificationManager != null && this.prefs.contains("restore_to")) {
            int savedFilter = this.prefs.getInt("restore_to", 1);
            int restoreFilter = savedFilter == 0 ? 1 : savedFilter;
            try {
                // Already restored can retire the journal even if access was
                // revoked afterwards; otherwise retain it for later recovery.
                if (this.notificationManager.getCurrentInterruptionFilter() != restoreFilter) {
                    if (!this.notificationManager.isNotificationPolicyAccessGranted()) {
                        com.example.data.logs.AppLogStore.warn("permissions", "Restauração de notificações sem acesso à política");
                        return;
                    }
                    this.notificationManager.setInterruptionFilter(restoreFilter);
                }
                if (this.notificationManager.getCurrentInterruptionFilter() == restoreFilter) {
                    this.prefs.edit().remove("restore_to").commit();
                } else {
                    com.example.data.logs.AppLogStore.warn("overlay", "Restauração de notificações não confirmada; backup preservado");
                }
            } catch (RuntimeException unavailable) {
                com.example.data.logs.AppLogStore.error("overlay", "Restauração de notificações não confirmada: " + unavailable.getClass().getSimpleName());
            }
        }
    }
}
