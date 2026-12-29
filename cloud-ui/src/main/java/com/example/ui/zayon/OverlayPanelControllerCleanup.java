package com.example.ui.zayon;

import android.hardware.display.DisplayManager;

/** Extracted controller operations: Cleanup. No independent state. */
final class OverlayPanelControllerCleanup {
    private OverlayPanelControllerCleanup() {}

    static void emergency(Runnable cleanup) {
        try { cleanup.run(); }
        catch (RuntimeException | LinkageError failure) {
            com.example.data.logs.AppLogStore.error("overlay", "Falha no encerramento auxiliar do painel", failure);
        }
    }

    static void close(OverlayPanelController controller, boolean relaunch, java.util.function.Consumer<Boolean> terminalRestore, Runnable cancelPreview, Runnable stopTouch) {
        try {
            controller.r(relaunch);
        } catch (RuntimeException | LinkageError failure) {
            // Native motor/watchers and module-owned workers must stop even if
            // an individual shutdown call fails. Host owns every actual window
            // and restores Android settings independently on the propagated error.
            controller.M = true;
            terminalRestore.accept(relaunch);
            emergency(() -> DisplayResolutionApplier.leaveGameSession(controller.a, controller.resolutionSessionOwner));
            controller.notificationBlocker.destroyed = true;
            controller.batterySaver.closed = true;
            controller.showTouches.closed = true;
            controller.network.destroyed = true;
            controller.network.active = false;
            emergency(cancelPreview);
            emergency(stopTouch);
            emergency(() -> controller.l.removeCallbacksAndMessages(null));
            emergency(() -> PrivilegeManager.e(controller.a).i(controller.k1));
            emergency(() -> {
                DisplayManager display = (DisplayManager) controller.a.getSystemService("display");
                if (display != null) display.unregisterDisplayListener(controller.O);
            });
            emergency(() -> {
                ForegroundAppWatcher watcher = controller.g1;
                controller.g1 = null;
                if (watcher == null) return;
                watcher.h = true;
                watcher.cancelExitCheck();
                watcher.d.removeCallbacksAndMessages(null);
                ShellProcessHandle handle = watcher.e;
                watcher.e = null;
                if (handle != null) new Thread(new ShellProcessCloseRunnable(handle, 0), "zayon-fg-close").start();
            });
            emergency(controller::m);
            emergency(() -> controller.network.mainHandler.removeCallbacksAndMessages(null));
            emergency(() -> controller.network.workerExecutor.shutdownNow());
            emergency(() -> controller.g0(false));
            emergency(() -> {
                if (controller.w0 != null) {
                    controller.w0.i = true;
                    controller.w0.c();
                }
            });
            emergency(() -> {
                if (controller.h0 != null) {
                    controller.h0.k = false;
                    controller.h0.d.i();
                }
            });
            emergency(() -> {
                if (controller.i0 != null) {
                    controller.i0.i = false;
                    controller.i0.e.removeCallbacksAndMessages(null);
                    controller.i0.e(false);
                }
            });
            emergency(() -> controller.l1.shutdownNow());
            emergency(() -> controller.m.shutdownNow());
            emergency(() -> controller.q1.shutdownNow());
            throw failure;
        }
    }
}
