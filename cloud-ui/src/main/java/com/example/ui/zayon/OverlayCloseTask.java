package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import com.zayon.optimize.core.ZyCore;

/** The watcher has already proved that the target process stopped. */
public final class OverlayCloseTask implements Runnable {
    private final ForegroundAppWatcher watcher;
    private final boolean crashed;
    private final long token;

    public OverlayCloseTask(ForegroundAppWatcher watcher, boolean crashed, long token) {
        this.watcher = watcher;
        this.crashed = crashed;
        this.token = token;
    }

    @Override public void run() {
        if (!watcher.ownsExit(token)) return;
        OverlayPanelController panel = (OverlayPanelController) watcher.c.h;
        if (!crashed || System.currentTimeMillis() - panel.d >= 20000L) {
            watcher.finishExit(token, crashed);
            return;
        }

        // The original crash hint does not need the UI thread. Never hold up panel
        // dismissal while querying the package/backend or waiting for its lock.
        Runnable finish = () -> watcher.finishExit(token, true);
        watcher.d.postDelayed(finish, 1500L);
        Thread diagnostic = new Thread(() -> {
            try {
                if (!watcher.ownsExit(token)) return;
                Context context = panel.a;
                String pkg = panel.b;
                CloudGameEffects effects = CloudGameEffects.orNull();
                if (effects == null) return;
                effects.warmGraphicsCapabilities(context);
                if (CloudGameEffects.orNull() != effects) return;
                int reason = ZyCore.vxReason();
                if (reason != 4 && reason != 5) return;
                SharedPreferences prefs = context.getApplicationContext().getSharedPreferences("zayon_gfx_keep", 0);
                synchronized (GfxProfileApplier.j) {
                    if (watcher.ownsExit(token) && CloudGameEffects.orNull() == effects && pkg != null
                            && prefs.getBoolean("applied", false)
                            && pkg.equals(prefs.getString("pkg", null))
                            && (prefs.getInt("mask", 0) & 2) != 0) {
                        prefs.edit().putString("tcf", Build.FINGERPRINT).apply();
                        int hint = GfxProfileApplier.i | 4;
                        if (CloudGameEffects.orNull() != effects) return;
                        ZyCore.vxHint(hint);
                        GfxProfileApplier.i = hint;
                    }
                }
            } catch (RuntimeException | LinkageError failure) {
                com.example.data.logs.AppLogStore.warn("overlay", "Diagnóstico do encerramento indisponível", failure);
            } finally {
                watcher.d.post(() -> {
                    watcher.d.removeCallbacks(finish);
                    finish.run();
                });
            }
        }, "guarly-panel-exit");
        diagnostic.setDaemon(true);
        diagnostic.start();
    }
}
