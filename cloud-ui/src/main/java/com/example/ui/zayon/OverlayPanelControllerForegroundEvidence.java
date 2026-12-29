package com.example.ui.zayon;

import android.os.Handler;
import java.util.Locale;

/** Extracted controller operations: ForegroundEvidence. No independent state. */
final class OverlayPanelControllerForegroundEvidence {
    private OverlayPanelControllerForegroundEvidence() {}

    static void P(OverlayPanelController controller) {
        Handler handler = controller.l;
        OverlayPanelTicker hideTimeoutTicker = controller.o1;
        handler.removeCallbacks(hideTimeoutTicker);
        if (controller.f) {
            return;
        }
        handler.postDelayed(hideTimeoutTicker, Math.max(0L, 480000 - (System.currentTimeMillis() - controller.h)));
    }

    static boolean shouldRunForegroundEffects(OverlayPanelController controller, boolean enabled) {
        return controller.ownsPanelGeneration() && !controller.M && controller.f == enabled
                && (!enabled || controller.hasForegroundEffectAccess());
    }

    static void queueForegroundEffects(OverlayPanelController controller, boolean enabled) {
        if (!controller.M) controller.m.execute(new lk0(controller, enabled, 0));
    }

    static boolean e0(OverlayPanelController controller) {
        if (controller.g1 != null || controller.M || controller.b == null) {
            if (controller.g1 != null) {
                return true;
            }
        } else if (PrivilegeManager.e(controller.a).n() != null) {
            boolean z = controller.i1;
            controller.g1 = new ForegroundAppWatcher(controller.a, controller.b, z ? Math.max(System.currentTimeMillis(), controller.d + 5000) : controller.d, z, controller.j1, new ku0(controller));
            controller.l.removeCallbacks(controller.p1);
            ForegroundAppWatcher appWatcher = controller.g1;
            // Replaying another app's resume before this launch cancels the intro in Q(false).
            long jMax = Math.max(controller.d, appWatcher.f - 5000);
            Thread thread = new Thread(new ForegroundAppUpdateRunnable(appWatcher, String.format(Locale.US, "logcat -b events -v brief -T %d.%03d", Long.valueOf(jMax / 1000), Long.valueOf(jMax % 1000)).concat(" -s wm_set_resumed_activity:I am_set_resumed_activity:I am_crash:I am_proc_died:I"), 0), "zayon-fg-watch");
            thread.setDaemon(true);
            thread.start();
            return true;
        }
        return false;
    }
}
