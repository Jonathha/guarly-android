package com.example.ui.zayon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.os.SystemClock;
import com.zayon.optimize.overlay.OverlayService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/*
 * Reconstructed from:
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ct0.smali
 */
public final /* synthetic */ class ReceiverPendingResultRunnable implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Context i;
    public final /* synthetic */ BroadcastReceiver.PendingResult j;

    public /* synthetic */ ReceiverPendingResultRunnable(Context context, BroadcastReceiver.PendingResult pendingResult, int i) {
        this.h = i;
        this.i = context;
        this.j = pendingResult;
    }

    // Android's goAsync broadcast must finish promptly. Keep the process alive
    // for a bounded recovery attempt; a persisted pending snapshot remains
    // available to the access listener or next app launch if access is absent.
    private static final long BROADCAST_BUDGET_MS = 8000L;

    private void recoverWithinBroadcast(long deadline) {
        CountDownLatch completion = new CountDownLatch(1);
        DisplayResolutionApplier.recover(this.i, completion::countDown);
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0 || Thread.currentThread().isInterrupted()) {
            return;
        }
        try {
            completion.await(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private CountDownLatch startOverlayRecovery() {
        CountDownLatch completion = new CountDownLatch(1);
        if (!OverlayService.hasPendingRecovery(this.i) || OverlayService.recoveryBusy()) {
            completion.countDown();
            return completion;
        }
        new Thread(() -> {
            try {
                OverlayService.recoverPending(this.i);
            } catch (RuntimeException | LinkageError unavailable) {
                com.example.data.logs.AppLogStore.warn("overlay", "Recuperação após reinício pendente", unavailable);
            } finally {
                completion.countDown();
            }
        }, "zayon-boot-effects").start();
        return completion;
    }

    private static void awaitOverlayRecovery(CountDownLatch completion,long deadline) {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0 || Thread.currentThread().isInterrupted()) return;
        try {
            completion.await(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override // java.lang.Runnable
    public final void run() {
        long deadline = SystemClock.elapsedRealtime() + BROADCAST_BUDGET_MS;
        try {
            switch (this.h) {
                case 0:
                    // Preserve the existing overlay restoration on app update.
                    // Resolution recovery is independent of that operation.
                    try {
                        OverlayService.d(this.i);
                    } finally {
                        if (DisplayResolutionApplier.needsRecovery(this.i)) {
                            recoverWithinBroadcast(deadline);
                        }
                    }
                    return;
                default:
                    // Register for access changes through the async owner.
                    // Do not poll Shizuku/ADB Binder permission here: an IPC
                    // stall would otherwise defeat the broadcast deadline.
                    CountDownLatch effects = startOverlayRecovery();
                    if (DisplayResolutionApplier.needsRecovery(this.i)) recoverWithinBroadcast(deadline);
                    awaitOverlayRecovery(effects, deadline);
                    return;
            }
        } finally {
            this.j.finish();
        }
    }
}
