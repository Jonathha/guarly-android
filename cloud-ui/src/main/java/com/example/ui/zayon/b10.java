package com.example.ui.zayon;

import android.content.Context;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/b10.smali */
public final /* synthetic */ class b10 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ CloudGameSpaceScreen i;
    public final /* synthetic */ Context j;

    public /* synthetic */ b10(CloudGameSpaceScreen gameSpaceActivity, Context context, int i) {
        this.h = i;
        this.i = gameSpaceActivity;
        this.j = context;
    }

    @Override // java.lang.Runnable
    public final void run() {
        int i = this.h;
        Context context = this.j;
        CloudGameSpaceScreen gameSpaceActivity = this.i;
        switch (i) {
            case 0:
                if (!gameSpaceActivity.host.hasSessionAccess()) return;
                GfxDeviceCapabilities caps = null;
                boolean available = false;
                boolean textureSupported = false;
                try {
                    CloudGameEffects effects = CloudGameEffects.orNull();
                    textureSupported = effects != null && effects.textureBadgeSupported(context);
                } catch (RuntimeException | LinkageError failure) {
                    com.example.data.logs.AppLogStore.warn("gamespace", "Consulta inicial de textura indisponível", failure);
                }
                try {
                    caps = GfxProfileApplier.o(context);
                    available = PrivilegeManager.e(context).n() != null;
                } catch (RuntimeException | LinkageError failure) {
                    com.example.data.logs.AppLogStore.warn("gamespace", "Consulta de capacidades gráficas indisponível", failure);
                }
                final GfxDeviceCapabilities snapshot = caps;
                final boolean shell = available, texture = textureSupported;
                gameSpaceActivity.F.post(() -> gameSpaceActivity.capabilities(shell,snapshot,texture));
                break;
            default:
                boolean z2 = CloudGameSpaceScreen.V0;
                final float pingMs = gq.d(gq.e(context));
                gameSpaceActivity.F.post(() -> {
                    gameSpaceActivity.u0 = false;
                    if (!gameSpaceActivity.host.v0 && gameSpaceActivity.p0 != null) {
                        gameSpaceActivity.p0.setText(pingMs >= 0.0f ? Math.round(pingMs) + " ms" : "–");
                    }
                });
                break;
        }
    }
}
