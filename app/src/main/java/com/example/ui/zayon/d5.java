package com.example.ui.zayon;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import com.example.R;
import com.example.data.logs.AppLogStore;
import com.zayon.optimize.core.ZyCore;
import com.example.ui.zayon.gamespace.GameSpaceActivity;

public final /* synthetic */ class d5 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ boolean i;
    public final /* synthetic */ Object j;
    public final /* synthetic */ Object k;
    public final /* synthetic */ Object l;

    public /* synthetic */ d5(AdbConnectionKeeper f5Var, AdbConnectCallback e5Var, boolean z, String str) {
        this.h = 0;
        this.k = f5Var;
        this.l = e5Var;
        this.i = z;
        this.j = str;
    }

    public /* synthetic */ d5(GameSpaceActivity gameSpaceActivity, boolean z, Context context, String str) {
        this.h = 1;
        this.k = gameSpaceActivity;
        this.i = z;
        this.l = context;
        this.j = str;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 0:
                AdbConnectionKeeper f5Var = (AdbConnectionKeeper) this.k;
                AdbConnectCallback e5Var = (AdbConnectCallback) this.l;
                boolean z = this.i;
                String str = (String) this.j;
                f5Var.d = false;
                f5Var.b.h();
                e5Var.j(str, z);
                return;
            case 1:
                GameSpaceActivity gameSpaceActivity = (GameSpaceActivity) this.k;
                boolean z2 = this.i;
                Context context = (Context) this.l;
                String str2 = (String) this.j;
                CloudGameEffects effects = CloudGameEffects.orNull();
                if (effects == null) {
                    // No signed generation means no new launch preparation.
                    GameSpaceActionRunnable.restoreGraphicsNow(context);
                    gameSpaceActivity.runOnUiThread(() -> {
                        gameSpaceActivity.w0 = false;
                        GameSpaceActivity.launchingOverlay = false;
                        gameSpaceActivity.billing.cancelPrepared();
                        gameSpaceActivity.billing.finishGraphicsPreparation();
                        gameSpaceActivity.setStartEnabled(true);
                        gameSpaceActivity.showLaunchIssue("Recursos da Nuvem indisponíveis. Tente novamente.");
                    });
                    return;
                }
                effects.prepareGameLaunch(gameSpaceActivity, z2, context, str2);
                return;
            default:
                return;
        }
    }
}
