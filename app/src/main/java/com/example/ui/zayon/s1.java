package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.telephony.CellSignalStrength;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import com.example.R;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/s1.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/s1.smali
 *
 * PARTIAL, on purpose. R8-merged Runnable dispatcher. Rebuilt cases needed by
 * existing app classes and the floating panel (OverlayPanelView):
 *   case 0  -> PrivilegeManager periodic ADB heal runnable
 *   case 2  -> Game Space battery page, once per second while visible
 *   case 10 -> FragmentManager layout refresh runnable
 *   case 14 -> NetworkPingMonitor 2s network telemetry & ping sampler (b())
 *   case 15 -> OverlayPanelView smooth expand/collapse animation loop (OverlayPanelView.R)
 * Unrelated cases remain omitted. Name preserved.
 */
public final /* synthetic */ class s1 implements Runnable {
    public final /* synthetic */ int h;
    public final Object i;

    public /* synthetic */ s1(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }



    @Override // java.lang.Runnable
    public final void run() {
        float f;
        switch (this.h) {
            case 0:
                if (((PrivilegeManager) this.i).g()) {
                    ((PrivilegeManager) this.i).k = SystemClock.elapsedRealtime();
                    AdbConnectionKeeper f5Var = ((PrivilegeManager) this.i).g;
                    f5Var.getClass();
                    new Thread(new r1(f5Var, false, 1), "zayon-adb-heal").start();
                    return;
                }
                return;
        }
    }
}
