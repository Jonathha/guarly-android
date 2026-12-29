package com.example.ui.zayon;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.guarly.cloud.resources.R;
import com.example.data.games.GameLibrary;
import com.example.ui.zayon.gamespace.GameEntry;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/* Overlay-only callback cases extracted from the existing a5 dispatcher. */
public final /* synthetic */ class OverlayForegroundQuery implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;
    public final /* synthetic */ Object k;
    private final long evidenceGeneration;

    public /* synthetic */ OverlayForegroundQuery(int i, Object obj, Object obj2, Object obj3) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
        this.k = obj3;
        this.evidenceGeneration = obj instanceof OverlayPanelTicker ? ((OverlayPanelTicker) obj).i.foregroundEvidenceGeneration : -1L;
    }

    public /* synthetic */ OverlayForegroundQuery(int i, Object obj, Object obj2, String str) {
        this.h = i;
        this.i = obj;
        this.k = obj2;
        this.j = str;
        this.evidenceGeneration = obj instanceof OverlayPanelTicker ? ((OverlayPanelTicker) obj).i.foregroundEvidenceGeneration : -1L;
    }

    @Override // java.lang.Runnable
    public final void run() {
        Object objCall;
        Drawable applicationIcon;
        boolean zConnectTls = false;
        switch (this.h) {
            case 15: {
                OverlayPanelTicker rk0Var = (OverlayPanelTicker) this.i;
                PrivilegeManager v1Var = (PrivilegeManager) this.k;
                String str15 = (String) this.j;
                boolean z15 = true;
                try {
                    iu iuVar15 = v1Var.l("dumpsys -t 2 activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'");
                    if (iuVar15 == null || !iuVar15.a() || !iuVar15.a.contains(" " + str15 + "/")) {
                        z15 = false;
                    }
                    rk0Var.i.m1 = false;
                    if (!z15) {
                        return;
                    }
                    rk0Var.i.l.post(() -> {
                        OverlayPanelController panel = rk0Var.i;
                        if (panel.M || panel.f || panel.foregroundEvidenceGeneration != evidenceGeneration) return;
                        panel.i1 = true;
                        panel.Q(true);
                        panel.P();
                    });
                    return;
                } catch (Throwable th) {
                    rk0Var.i.m1 = false;
                    throw th;
                }
            }
        }
    }
}
