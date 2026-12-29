package com.example.ui.zayon;

import com.example.license.GameSpaceSession;
import com.zayon.optimize.overlay.OverlayService;

/** Recheck on the main thread after LicenseGate publishes a replacement grant. */
public final class OverlayServiceRunnable implements Runnable {
    private final OverlayService service;
    private final Runnable check;

    public OverlayServiceRunnable(OverlayService service) {
        this.service = service;
        this.check = service::a;
    }

    @Override public void run() {
        schedule(0L);
    }

    public void schedule(long delayMs) {
        service.i.removeCallbacks(check);
        service.i.postDelayed(check, delayMs);
    }

    public void cancel() {
        if (GameSpaceSession.onGrantChanged == this) GameSpaceSession.onGrantChanged = null;
        service.i.removeCallbacks(check);
    }
}
