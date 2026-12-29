package com.example.ui.zayon;

import android.graphics.Bitmap;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;
import com.example.ui.zayon.gamespace.GsCardModel;
import java.util.ArrayList;
import java.util.function.Consumer;

/*
 * Reconstructed from APP-Guarly defpackage/c10.java.
 */
public final /* synthetic */ class c10 implements Consumer {
    public final /* synthetic */ int a;
    public final /* synthetic */ CloudGameSpaceScreen b;
    public final /* synthetic */ GsCardModel c;

    public /* synthetic */ c10(CloudGameSpaceScreen gameSpaceActivity, GsCardModel gsCardModel, int i) {
        this.a = i;
        this.b = gameSpaceActivity;
        this.c = gsCardModel;
    }

    @Override // java.util.function.Consumer
    public final void accept(Object obj) {
        int i = this.a;
        GsCardModel p30Var = this.c;
        Bitmap bitmap = (Bitmap) obj;
        switch (i) {
            case 0:
                CloudGameSpaceScreen gameSpaceActivity = this.b;
                if (!gameSpaceActivity.host.v0 && bitmap != null) {
                    p30Var.b = bitmap;
                    p30Var.a();
                    int width = gameSpaceActivity.N.getWidth();
                    int height = gameSpaceActivity.N.getHeight();
                    if (width <= 0 || height <= 0) {
                        width = gameSpaceActivity.getResources().getDisplayMetrics().widthPixels;
                        height = gameSpaceActivity.getResources().getDisplayMetrics().heightPixels;
                    }
                    Bitmap bitmap2 = p30Var.b;
                    GameCatalogCache l00VarB = GameCatalogCache.b(gameSpaceActivity);
                    l00VarB.submit(new m10(gameSpaceActivity, bitmap2, width, height, 0), new c10(gameSpaceActivity, p30Var, 1));
                    break;
                }
                break;
            default:
                CloudGameSpaceScreen gameSpaceActivity2 = this.b;
                ArrayList arrayList = gameSpaceActivity2.V;
                if (!gameSpaceActivity2.host.v0 && bitmap != null) {
                    gameSpaceActivity2.a0.put(p30Var.a.a, bitmap);
                    int i4 = gameSpaceActivity2.Z;
                    if (i4 >= 0 && i4 < arrayList.size() && arrayList.get(gameSpaceActivity2.Z) == p30Var) {
                        gameSpaceActivity2.N.setImage(bitmap);
                        break;
                    }
                }
                break;
        }
    }
}
