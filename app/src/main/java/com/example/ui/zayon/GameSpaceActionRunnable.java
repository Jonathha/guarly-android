package com.example.ui.zayon;

import android.content.Context;
import android.provider.Settings;
import com.example.data.logs.AppLogStore;
import com.example.license.GameSpaceSession;
import com.example.ui.zayon.gamespace.GameSpaceActivity;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/e10.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/e10.smali
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/h10.smali
 *
 * Fixes JADX inversion on PrivilegeManager.e(context).n() != null (verified against e10.smali:231).
 */
public final /* synthetic */ class GameSpaceActionRunnable implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ GameSpaceActivity i;
    public final /* synthetic */ Context j;
    public final /* synthetic */ String k;
    private final long selection;

    public /* synthetic */ GameSpaceActionRunnable(GameSpaceActivity gameSpaceActivity, String str, Context context) {
        this.h = 2;
        this.i = gameSpaceActivity;
        this.k = str;
        this.j = context;
        this.selection = 0L;
    }

    public /* synthetic */ GameSpaceActionRunnable(GameSpaceActivity gameSpaceActivity, Context context, String str, int i) {
        this(gameSpaceActivity, context, str, i, 0L);
    }

    public GameSpaceActionRunnable(GameSpaceActivity gameSpaceActivity, Context context, String str, int i, long selection) {
        this.h = i;
        this.i = gameSpaceActivity;
        this.j = context;
        this.k = str;
        this.selection = selection;
    }

    public static void restoreGraphicsNow(Context context) {
        try {
            new e4(context, 3).run();
        } catch (RuntimeException | LinkageError error) {
            AppLogStore.error("gamespace", "Falha ao restaurar perfil gráfico", error);
        }
    }

    private static void openWithoutGraphics(GameSpaceActivity activity, String pkg, long selection, Throwable error) {
        AppLogStore.error("gamespace", "Falha ao consultar perfil gráfico", error);
        activity.runOnUiThread(() -> {
            if (activity.completeLaunchSelection(selection, pkg)) {
                // Non-fatal profile fallback is already logged, and must not cover launch confirmation.
                activity.G(pkg, false);
            }
        });
    }

    @Override // java.lang.Runnable
    public final void run() {
        // Case 2 dispatches the already-authorized intent on the main thread.
        // Do not roll back a possibly dispatched game as if preparation failed.
        if (this.h == 2) {
            runInternal();
            return;
        }
        try {
            runInternal();
        } catch (RuntimeException | LinkageError error) {
            openWithoutGraphics(this.i, this.k, this.selection, error);
        }
    }

    private void runInternal() {
        switch (this.h) {
            case 0: {
                CloudGameEffects effects = CloudGameEffects.orNull();
                if (effects != null) effects.selectGameSpace(this.i, this.j, this.k, this.selection);
                else this.i.runOnUiThread(() -> this.i.completeLaunchSelection(this.selection, this.k));
                break;
            }
            case 1: {
                CloudGameEffects effects = CloudGameEffects.orNull();
                if (effects != null) effects.restartGameSpace(this.i, this.k);
                break;
            }
            default: {
                GameSpaceActivity gameSpaceActivity3 = this.i;
                String str3 = this.k;
                Context context3 = this.j;
                gameSpaceActivity3.w0 = false;
                Runnable graphicsCompletion = gameSpaceActivity3.billing.graphicsCompletion();
                java.util.function.IntConsumer finished = result -> {
                    if (result != 2) {
                        GameSpaceActivity.launchingOverlay = false;
                        try {
                            new Thread(() -> {
                                try { restoreGraphicsNow(context3); }
                                finally { graphicsCompletion.run(); }
                            }, "zayon-gfx-undo").start();
                        } catch (RuntimeException error) {
                            AppLogStore.error("gamespace", "Não foi possível iniciar restauração gráfica", error);
                            graphicsCompletion.run();
                        }
                    } else {
                        graphicsCompletion.run();
                    }
                    if (result != 0 && !gameSpaceActivity3.isFinishing() && !gameSpaceActivity3.isDestroyed())
                        gameSpaceActivity3.finish();
                };
                if (gameSpaceActivity3.v0) {
                    gameSpaceActivity3.billing.cancelPrepared();
                    finished.accept(0);
                } else {
                    gameSpaceActivity3.billing.launchGame(str3, finished);
                }
                break;
            }
        }
    }
}
