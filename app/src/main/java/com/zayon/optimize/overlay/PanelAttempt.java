package com.zayon.optimize.overlay;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewTreeObserver;
import com.example.data.logs.AppLogStore;
import com.example.license.GameSpaceSession;
import java.util.function.BooleanSupplier;

/** Main-thread state for a single Game Space dispatch, independent of wallet settlement. */
public final class PanelAttempt {
    static final String EXTRA = "guarly.panel.attempt";
    private static long sequence;
    public static PanelAttempt current;
    public static Runnable onChange;
    private final long id = ++sequence;
    private final String target;
    private final BooleanSupplier valid;
    private boolean opened, visible, failed;
    boolean serviceStarted;
    final long requestedAt = System.currentTimeMillis();

    private PanelAttempt(String target, BooleanSupplier valid) {
        this.target = target;
        this.valid = valid;
    }

    static PanelAttempt from(Intent intent) {
        return current != null && intent != null && intent.getLongExtra(EXTRA, 0) == current.id
                && current.target.equals(intent.getStringExtra("com.zayon.optimize.overlay.PACKAGE")) ? current : null;
    }

    public static boolean begin(Context context, String target, BooleanSupplier valid) {
        current = new PanelAttempt(target, valid);
        return current.start(context);
    }

    private boolean start(Context context) {
        String detail;
        try {
            if (!valid.getAsBoolean()) {
                detail = "GameSpaceBilling.launchGame: validação recusada";
            } else if (!Settings.canDrawOverlays(context)) {
                detail = "Settings.canDrawOverlays=false";
            } else if (!GameSpaceSession.confirmed()) {
                detail = "GameSpaceSession.confirmed=false";
            } else {
                Intent intent = new Intent(context, OverlayService.class)
                        .putExtra("com.zayon.optimize.overlay.PACKAGE", target).putExtra(EXTRA, id);
                boolean foreground = Build.VERSION.SDK_INT >= 26;
                if ((foreground ? context.startForegroundService(intent) : context.startService(intent)) != null) {
                    AppLogStore.milestone("overlay", "PanelAttempt.start: serviço solicitado");
                    return true;
                }
                detail = foreground ? "startForegroundService=null" : "startService=null";
            }
        } catch (RuntimeException error) {
            android.util.Log.e("Guarly", "Falha ao solicitar o painel: " + error.getClass().getSimpleName());
            AppLogStore.error("overlay", "PanelAttempt.start: falha ao solicitar o painel", error);
            detail = error.getClass().getSimpleName();
        }
        failed(context, "PanelAttempt.start: " + detail);
        return false;
    }

    public void gameOpened() {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (this != current) return;
            opened = true;
            AppLogStore.milestone("overlay", "Jogo aberto");
            if (onChange != null) onChange.run();
        });
    }

    boolean canAttach() {
        return current == this && GameSpaceSession.confirmed() && valid.getAsBoolean();
    }

    void watch(View ball) {
        AppLogStore.milestone("overlay", "OverlayService.startPanel: janela adicionada");
        ball.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                if (ball.isAttachedToWindow() && ball.isShown() && ball.getAlpha() > 0 &&
                        ball.getWidth() > 0 && ball.getHeight() > 0) {
                    visible = true;
                    AppLogStore.milestone("overlay", "Bolinha visível");
                    ball.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (current == PanelAttempt.this && onChange != null) onChange.run();
                }
                return true;
            }
        });
    }

    void stopped(Context context, String reason) {
        if (!visible) failed(context, "OverlayService.onDestroy: " + diagnosticStopReason(reason));
        else if (current == this) current = null;
        serviceStarted = false;
    }

    /** Only known internal lifecycle reasons are retained; never accept arbitrary module text. */
    private static String diagnosticStopReason(String reason) {
        if (reason == null) return "service_stopped";
        switch (reason) {
            case "session_expired": case "panel_configuration_failed": case "service_stopped":
            case "game_launch_failed": case "panel_start_failed": case "invalid_attempt":
            case "no_overlay_perm": case "task_removed": case "user_off": case "hidden_8m":
            case "game_crashed": case "game_closed":
                return reason;
            default:
                return "motivo não classificado";
        }
    }

    void failed(Context context, String detail) {
        if (current != this || failed) return;
        failed = true;
        String reason = serviceStarted ? "Não foi possível exibir a bolinha." : "O serviço do painel não iniciou.";
        AppLogStore.warn("overlay", detail + " | " + reason);
        // The game may already be foreground. Preserve the existing Home retry
        // prompt and diagnostic, never put a system toast over the game's screen.
        if (onChange != null) onChange.run();
    }

    public boolean canRetry() {
        // The host checks this on return from the game. The service can still be
        // running even though its window never reached the first visible frame.
        return opened && (failed || serviceStarted) && !visible && canAttach();
    }

    public void retry(Context context) {
        if (!canRetry()) return;
        AppLogStore.milestone("overlay", "Tentar painel acionado");
        current = new PanelAttempt(target, valid);
        current.opened = true;
        current.start(context);
    }
}
