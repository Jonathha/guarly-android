package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.hardware.usb.UsbDevice;
import android.media.MediaPlayer;
import android.os.HandlerThread;
import android.util.ArrayMap;
import android.view.Surface;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.GameEntry;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import io.github.muntashirakon.adb.AdbStream;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/* Overlay-only callback cases extracted from the existing u6 dispatcher. */
public final /* synthetic */ class OverlayPairTask implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;

    public /* synthetic */ OverlayPairTask(Object obj, int i, Object obj2) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 7:
                ForegroundAppWatcher jxVar = (ForegroundAppWatcher) this.i;
                ShellProcessHandle cc1Var = (ShellProcessHandle) this.j;
                if (jxVar.h) {
                    if (cc1Var != null) {
                        new Thread(new ShellProcessCloseRunnable(cc1Var, 0), "zayon-fg-close").start();
                        return;
                    }
                    return;
                } else if (cc1Var == null) {
                    jxVar.a();
                    return;
                } else {
                    jxVar.e = cc1Var;
                    jxVar.d.postDelayed(jxVar.k, 5000L);
                    return;
                }
            case 27:
                NetworkPingMonitor pingMonitor2 = (NetworkPingMonitor) this.i;
                NetworkPingSnapshot bi0Var = (NetworkPingSnapshot) this.j;
                if (pingMonitor2.running) {
                    ai0 ai0Var = pingMonitor2.dnsFailureCallback.h.N0;
                    if (ai0Var != null) {
                        ai0Var.v0 = bi0Var;
                        ai0Var.invalidate();
                    }
                }
                return;
            case 29:
                ((OverlayPanelController) this.i).M((RamCleanEffectView) this.j);
                return;
        }
    }
}
