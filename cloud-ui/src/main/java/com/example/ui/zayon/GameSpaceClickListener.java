package com.example.ui.zayon;

import android.view.View;
import android.view.ViewGroup;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import com.example.ui.zayon.gamespace.GsCardModel;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/v00.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/v00.smali
 */
public final /* synthetic */ class GameSpaceClickListener implements View.OnClickListener {
    public final /* synthetic */ int h;
    public final /* synthetic */ CloudGameSpaceScreen i;

    public /* synthetic */ GameSpaceClickListener(CloudGameSpaceScreen gameSpaceActivity, int i) {
        this.h = i;
        this.i = gameSpaceActivity;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        int i;
        switch (this.h) {
            case 0:
                CloudGameSpaceScreen gameSpaceActivity = this.i;
                boolean z = CloudGameSpaceScreen.V0;
                gameSpaceActivity.y(true);
                break;
            case 1:
                CloudGameSpaceScreen gameSpaceActivity2 = this.i;
                boolean z2 = CloudGameSpaceScreen.V0;
                gameSpaceActivity2.finish();
                break;
            case 2:
                CloudGameSpaceScreen gameSpaceActivity3 = this.i;
                boolean z3 = CloudGameSpaceScreen.V0;
                gameSpaceActivity3.F();
                break;
            case 3:
                CloudGameSpaceScreen gameSpaceActivity4 = this.i;
                boolean z4 = CloudGameSpaceScreen.V0;
                gameSpaceActivity4.A();
                if (!gameSpaceActivity4.host.w0 && gameSpaceActivity4.J0 == null && gameSpaceActivity4.E0 == null
                        && (i = gameSpaceActivity4.X) >= 0 && i < gameSpaceActivity4.V.size()) {
                    GsCardModel p30Var = (GsCardModel) gameSpaceActivity4.V.get(gameSpaceActivity4.X);
                    gameSpaceActivity4.E0 = new TextureSheet(
                            gameSpaceActivity4.host,
                            (ViewGroup) gameSpaceActivity4.findViewById(com.example.guarly.cloud.resources.R.id.gs_root),
                            p30Var.a,
                            p30Var.b,
                            !gameSpaceActivity4.H0,
                            gameSpaceActivity4.I0,
                            new ba3(6, gameSpaceActivity4));
                    break;
                }
                break;
            case 4:
                CloudGameSpaceScreen gameSpaceActivity5 = this.i;
                boolean FloatTweenCallback = CloudGameSpaceScreen.V0;
                gameSpaceActivity5.A();
                break;
            default:
                CloudGameSpaceScreen gameSpaceActivity6 = this.i;
                boolean z6 = CloudGameSpaceScreen.V0;
                gameSpaceActivity6.x();
                break;
        }
    }
}
