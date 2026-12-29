package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import com.zayon.optimize.core.ZyCore;
import com.zayon.optimize.overlay.OverlayService;

public final /* synthetic */ class e4 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Context i;

    public /* synthetic */ e4(Context context, int i) {
        this.h = i;
        this.i = context;
    }

    @Override // java.lang.Runnable
    public final void run() {
        String string;
        Context context = this.i;
        switch (this.h) {
            case 3:
                boolean z = GameSpaceActivity.V0;
                GfxProfileApplier.s(context, new OverlayServiceStateSupplier(1));
                return;
            case 4:
                OverlayService.d(context);
                return;
            case 5:
                SystemClock.sleep(5000L);
                Context applicationContext = context.getApplicationContext();
                synchronized (OverlayStopLog.class) {
                    SharedPreferences sharedPreferences = applicationContext.getApplicationContext().getSharedPreferences("zayon_stop_log", 0);
                    long j = sharedPreferences.getLong("live_at", 0L);
                    if (j != 0 && !OverlayService.c()) {
                        OverlayStopLog.k(applicationContext, sharedPreferences, j);
                    }
                }
                synchronized (OverlayStopLog.class) {
                    string = applicationContext.getApplicationContext().getSharedPreferences("zayon_stop_log", 0).getString("queue", null);
                }
                if (string == null || CloudGameEffects.orNull() == null) return;
                try {
                    if (!ZyCore.overlayStats(string)) return;
                } catch (RuntimeException | LinkageError unavailable) {
                    return;
                }
                synchronized (OverlayStopLog.class) {
                    SharedPreferences sharedPreferences2 = applicationContext.getApplicationContext().getSharedPreferences("zayon_stop_log", 0);
                    if (string.equals(sharedPreferences2.getString("queue", null))) {
                        sharedPreferences2.edit().remove("queue").commit();
                    }
                }
                return;
            case 7:
                OverlayService.e(context);
                return;
            case 8:
                OverlayService.d(context);
                return;
            case 9:
                if (OverlayService.recoveryBusy() || !OverlayService.hasPendingRecovery(context)) {
                    return;
                }
                new Thread(new e4(context, 10), "zayon-restore").start();
                return;
            case 10:
                OverlayService.e(context);
                return;
            default:
                // Resolution recovery is serialized and verified by the owner.
                DisplayResolutionApplier.b(context);
                return;
        }
    }
}
