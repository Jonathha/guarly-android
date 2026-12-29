package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.example.R;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/y4.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/y4.smali
 *
 * PARTIAL, on purpose. R8-merged Runnable dispatcher. Rebuilt cases needed by
 * existing app classes and the floating panel (TouchSensitivityPanelView/OverlayPanelView):
 *   case 1  (:pswitch_1b) -> AdbConnectionKeeper background check (zayon-adb-check)
 *   case 2  (:pswitch_1a) -> ZayonAdbConnectionManager stale disconnect cleanup (zayon-adb-stale)
 *   case 3  -> Game Space charger protocol
 *   case 12 (:pswitch_10) -> s80 direct-launch overlay banner 4000ms animator start
 *   case 23               -> OverlayPanelTicker case 3 screen-state poll: posts ik0(OverlayPanelTicker, 7, OverlayPanelController.K())
 *   case 24 (:pswitch_6)  -> TouchSensitivityPanelView reset hold state i1 and trigger OverlayPanelView.c()
 *   case 25 -> Game Space performance temperature
 *   case 28 (:pswitch_0)  -> OverlayResolutionBridge close resolution window on OverlayPanelController.n()
 * Unrelated cases remain omitted. Name preserved.
 */
public final /* synthetic */ class y4 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ y4(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }

    @Override // java.lang.Runnable
    public final void run() {
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 1:
                AdbConnectionKeeper f5Var = (AdbConnectionKeeper) obj;
                AtomicBoolean atomicBoolean = f5Var.i;
                try {
                    f5Var.a();
                    return;
                } finally {
                    atomicBoolean.set(false);
                }
            case 2:
                ((ZayonAdbConnectionManager) obj).disconnectIfStale();
                return;
            case 20:
                ((DnsFailureCallback) obj).a();
                return;
        }
    }
}
