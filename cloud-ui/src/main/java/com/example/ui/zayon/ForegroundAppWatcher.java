package com.example.ui.zayon;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/jx.smali */
public final class ForegroundAppWatcher {
    public final Context a;
    public final String b;
    public final ku0 c;
    public ShellProcessHandle e;
    public final long f;
    public volatile boolean g;
    public volatile boolean h;
    public volatile boolean i;
    public volatile int crashedPid = -1;
    private final ForegroundExitCheck exitCheck = new ForegroundExitCheck();
    private GameSpaceRestartProbe.Request exitRequest;
    private Runnable exitRetry;
    public final Handler d = new Handler(Looper.getMainLooper());
    public final ForegroundWatcherRetryRunnable k = new ForegroundWatcherRetryRunnable(this, 0);

    public ForegroundAppWatcher(Context context, String str, long j, boolean z, boolean z2, ku0 ku0Var) {
        this.a = context.getApplicationContext();
        this.b = str;
        this.f = j;
        this.i = z;
        this.g = z2;
        this.c = ku0Var;
    }

    /** All exit decisions belong to this watcher's main Handler. A log event is only a hint. */
    private boolean ownsPanel() {
        OverlayPanelController panel = (OverlayPanelController) this.c.h;
        return !this.h && !panel.M && panel.g1 == this && panel.ownsPanelGeneration();
    }

    public void targetResumed() {
        OverlayPanelController panel = (OverlayPanelController) c.h;
        boolean retracted = panel.host.retractTerminalExitEvidence(panel);
        cancelExitCheck(false);
        if (retracted) panel.saveVisualState();
    }

    public void cancelExitCheck() {
        cancelExitCheck(true);
    }

    private void cancelExitCheck(boolean retract) {
        if (retract) {
            OverlayPanelController panel = (OverlayPanelController) c.h;
            panel.host.retractTerminalExitEvidence(panel);
        }
        exitCheck.invalidate();
        if (exitRequest != null) exitRequest.cancel();
        exitRequest = null;
        if (exitRetry != null) d.removeCallbacks(exitRetry);
        exitRetry = null;
    }

    public void processDied(boolean crashed) {
        if (!ownsPanel()) return;
        long token = exitCheck.begin();
        if (token != 0L) confirmExit(token, crashed, false);
    }

    private void confirmExit(long token, boolean crashed, boolean retried) {
        if (!ownsPanel() || !exitCheck.current(token)) return;
        exitRequest = GameSpaceRestartProbe.confirmCurrentProcess(a, b, d, result -> {
            if (!ownsPanel() || !exitCheck.current(token)) return;
            exitRequest = null;
            ForegroundExitCheck.Decision decision = exitCheck.decide(token,
                    result == GameSpaceRestartProbe.Result.RUNNING ? ForegroundExitCheck.Proof.RUNNING
                    : result == GameSpaceRestartProbe.Result.STOPPED ? ForegroundExitCheck.Proof.STOPPED
                    : ForegroundExitCheck.Proof.UNKNOWN, retried);
            switch (decision) {
                case STOP:
                    // The existing probe has already supplied STOPPED evidence.
                    // Journal it before crash diagnostics or window cleanup so
                    // an Android low-memory death during that handoff can recover.
                    OverlayPanelController panel = (OverlayPanelController) c.h;
                    panel.host.noteTerminalExitEvidence(panel);
                    new OverlayCloseTask(this, crashed, token).run();
                    break;
                case RETRY:
                    exitRetry = () -> {
                        exitRetry = null;
                        confirmExit(token, crashed, true);
                    };
                    d.postDelayed(exitRetry, 2000L);
                    break;
                case KEEP_UNKNOWN:
                    // No terminal proof: normal foreground visibility and existing hidden timeout
                    // remain in control. A running/loading game must not lose its panel.
                    com.example.data.logs.AppLogStore.warn("overlay", "Encerramento do jogo não confirmado");
                    break;
                default:
                    break;
            }
        });
    }

    boolean ownsExit(long token) {
        return ownsPanel() && exitCheck.current(token);
    }

    void finishExit(long token, boolean crashed) {
        if (!ownsExit(token)) return;
        cancelExitCheck(false); // Keep the durable witness for the verified terminal callback.
        ((OverlayPanelController) c.h).c.accept(crashed ? "game_crashed" : "game_closed");
    }

    public final void a() {
        this.h = true;
        cancelExitCheck();
        this.d.removeCallbacks(this.k);
        ShellProcessHandle cc1Var = this.e;
        if (cc1Var != null) {
            new Thread(new ShellProcessCloseRunnable(cc1Var, 0), "zayon-fg-close").start();
        }
        this.e = null;
        ku0 ku0Var = this.c;
        OverlayPanelController dl0Var = (OverlayPanelController) ku0Var.h;
        dl0Var.g1 = null;
        if (dl0Var.M) {
            return;
        }
        OverlayPanelController dl0Var2 = (OverlayPanelController) ku0Var.h;
        dl0Var2.l.removeCallbacks(dl0Var2.p1);
        OverlayPanelController dl0Var3 = (OverlayPanelController) ku0Var.h;
        dl0Var3.l.postDelayed(dl0Var3.p1, 2000L);
    }
}
