package com.example.ui.zayon;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import com.example.guarly.cloud.resources.R;

/** Extracted controller operations: Intro. No independent state. */
final class OverlayPanelControllerIntro {
    private OverlayPanelControllerIntro() {}

    static void D(OverlayPanelController controller) {
        if (controller.M) {
            return;
        }
        controller.e = true;
        if (controller.f) {
            r41 r41Var = controller.s;
            if (!r41Var.o) {
                r41Var.o = true;
                r41Var.d();
            }
            OverlayLogoEffectView logoEffectView = controller.y;
            if (logoEffectView != null) {
                controller.y = null;
                controller.w.setVisibility(0);
                OverlayPanelController.R(controller.x, true);
                String str = controller.E;
                controller.E = "";
                controller.d(controller.d0());
                controller.f0(controller.w, controller.x);
                controller.w.post(new OverlayDispatch(controller, 0, logoEffectView));
                if (!"".equals(str)) {
                    controller.E = str;
                    controller.c(controller.d0());
                }
            } else {
                controller.w.setVisibility(0);
                OverlayPanelController.R(controller.x, true);
                controller.d(controller.d0());
            }
            controller.saveVisualState();
            t00 t00Var = controller.h0;
            if (t00Var != null && !t00Var.k) {
                t00Var.k = true;
                t00Var.f();
            }
            mk mkVar = controller.l0;
            if (mkVar != null && !mkVar.g) {
                mkVar.g = true;
                mkVar.b();
            }
            kc0 kc0Var = controller.q0;
            if (kc0Var != null && !kc0Var.a) {
                kc0Var.a = true;
                kc0Var.b();
            }
            for (fr frVar : controller.r0) {
                if (frVar != null && !frVar.e) {
                    frVar.e = true;
                    frVar.e();
                }
            }
            v10 v10Var = controller.i0;
            if (v10Var != null && !v10Var.i) {
                v10Var.i = true;
                v10Var.d();
            }
            HeatMonitor d40Var = controller.w0;
            if (d40Var == null || d40Var.f) {
                return;
            }
            d40Var.f = true;
            d40Var.k = 0;
            d40Var.c();
        }
    }

    static cl0 K(OverlayPanelController controller) {
        cl0 cl0Var = new cl0();
        UsageStatsManager usageStatsManager = (UsageStatsManager) controller.a.getSystemService("usagestats");
        if (usageStatsManager != null) {
            long jCurrentTimeMillis = System.currentTimeMillis();
            long j = controller.g;
            long j2 = 0;
            long j3 = controller.d;
            long jMax = Math.max(j3, j == 0 ? j3 : j - 1000);
            controller.g = jCurrentTimeMillis;
            try {
                UsageEvents usageEventsQueryEvents = usageStatsManager.queryEvents(jMax, jCurrentTimeMillis);
                UsageEvents.Event event = new UsageEvents.Event();
                while (usageEventsQueryEvents.hasNextEvent()) {
                    usageEventsQueryEvents.getNextEvent(event);
                    int eventType = event.getEventType();
                    String packageName = event.getPackageName();
                    long timeStamp = event.getTimeStamp();
                    if (eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                        if (timeStamp >= j2) {
                            cl0Var.b = packageName;
                            j2 = timeStamp;
                        }
                    }
                    // ACTIVITY_DESTROYED (24) is per-Activity, not process death.
                    // It may be emitted when a game changes its screen or rotates.
                    // Actual process death is handled independently by the event-log watcher.
                }
            } catch (RuntimeException unused) {
            }
        }
        return cl0Var;
    }
}
