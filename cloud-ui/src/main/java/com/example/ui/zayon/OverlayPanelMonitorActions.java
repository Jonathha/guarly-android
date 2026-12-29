package com.example.ui.zayon;

import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

final class OverlayPanelMonitorActions {
    static void heatConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var7 = panel.t;
        if (dl0Var7.x0 == null && !dl0Var7.M && dl0Var7.f) {
            HeatMonitorConfig gl0VarR = dl0Var7.k.r();
            gl0VarR.c = !gl0VarR.c;
            dl0Var7.k.Y(gl0VarR);
            HeatMonitor d40Var = dl0Var7.w0;
            boolean z3 = d40Var.e.c;
            HeatMonitorConfig gl0VarA = gl0VarR.a();
            d40Var.e = gl0VarA;
            if (!z3 && gl0VarA.c) {
                d40Var.k = 0;
            }
            d40Var.c();
            if (gl0VarR.c) {
                if (dl0Var7.openConfig(panel, () -> {
                    Intent intentRegisterReceiver = dl0Var7.a.getApplicationContext().registerReceiver(null, new IntentFilter("android.intent.action.BATTERY_CHANGED"));
                    int intExtra = intentRegisterReceiver == null ? Integer.MIN_VALUE : intentRegisterReceiver.getIntExtra("temperature", Integer.MIN_VALUE);
                    float f2 = intExtra == Integer.MIN_VALUE ? Float.NaN : intExtra / 10.0f;
                    return new e40(dl0Var7.j, gl0VarR, Float.isNaN(f2) ? 0.0f : f2, PrivilegeManager.e(dl0Var7.a).n() != null, new nk0(dl0Var7));
                }, view -> dl0Var7.H(dl0Var7.j.f, dl0Var7.j.g, true),
                        view -> dl0Var7.x0 = view)) {
                    HeatMonitor d40Var2 = dl0Var7.w0;
                    d40Var2.g = true;
                    d40Var2.c();
                } else if (dl0Var7.z != null) {
                    dl0Var7.z.o = gl0VarR.c;
                    dl0Var7.z.G.invalidate();
                }
            } else {
                dl0Var7.N();
                OverlayPanelView dm0Var4 = dl0Var7.z;
                if (dm0Var4 != null) {
                    dm0Var4.o = false;
                    dm0Var4.G.invalidate();
                    dl0Var7.z.n(2, dl0Var7.a.getString(com.example.guarly.cloud.resources.R.string.hd_heat_alert_off));
                }
            }
        }
    }

    static void timerConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var14 = panel.t;
        if (dl0Var14.i0 != null && !dl0Var14.M) {
            v10 v10Var = dl0Var14.i0;
            boolean z4 = v10Var.h;
            boolean FloatTweenCallback = !z4;
            v10Var.h = FloatTweenCallback;
            v10Var.d.edit().putBoolean("on", FloatTweenCallback).apply();
            if (!z4) {
                v10Var.m = true;
                v10Var.n = 0L;
                v10Var.o = SystemClock.elapsedRealtime();
            }
            v10Var.d();
            OverlayPanelView dm0Var7 = dl0Var14.z;
            if (dm0Var7 != null) {
                dm0Var7.j = FloatTweenCallback;
                dm0Var7.G.invalidate();
                dl0Var14.z.n(z4 ? 4 : 1, dl0Var14.a.getString(!z4 ? com.example.guarly.cloud.resources.R.string.hd_timer_on : com.example.guarly.cloud.resources.R.string.hd_timer_off));
            }
        }
    }

    static void networkConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var15 = panel.t;
        if (dl0Var15.N0 == null && !dl0Var15.M) {
            if (dl0Var15.openConfig(panel,
                    () -> new ai0(dl0Var15.j, dl0Var15.network.prefs.getBoolean("scan", false), dl0Var15.network.prefs.getInt("dns", 0), new qk0(dl0Var15)),
                    view -> dl0Var15.H(dl0Var15.j.f, dl0Var15.j.g, true),
                    view -> dl0Var15.N0 = view)) {
                try {
                    NetworkPingMonitor pingMonitor = new NetworkPingMonitor(dl0Var15.a, dl0Var15.b, new OverlayDnsFailureCallback(dl0Var15));
                    dl0Var15.O0 = pingMonitor;
                    if (!pingMonitor.running) {
                        pingMonitor.running = true;
                        HandlerThread handlerThread = new HandlerThread("zayon-net");
                        pingMonitor.workerThread = handlerThread;
                        handlerThread.start();
                        Handler handler = new Handler(pingMonitor.workerThread.getLooper());
                        pingMonitor.workerHandler = handler;
                        handler.post(pingMonitor.sampleRunnable);
                    }
                } catch (RuntimeException | LinkageError failure) {
                    com.example.data.logs.AppLogStore.error("overlay", "Falha ao iniciar monitor de rede", failure);
                    NetworkPingMonitor failed = dl0Var15.O0;
                    dl0Var15.O0 = null;
                    if (failed != null) {
                        failed.running = false;
                        if (failed.workerHandler != null) failed.workerHandler.removeCallbacksAndMessages(null);
                        if (failed.workerThread != null) failed.workerThread.quitSafely();
                    }
                }
            }
        }
    }

    static void restConfig(OverlayPanelView panel) {
        OverlayPanelController dl0Var19 = panel.t;
        if (dl0Var19.A0 == null && !dl0Var19.M && dl0Var19.f) {
            dl0Var19.openConfig(panel, () -> {
                gp3 gp3Var2 = dl0Var19.k;
                gp3Var2.getClass();
                il0 il0Var = new il0();
                il0Var.i = 90;
                il0Var.h = true;
                SharedPreferences sharedPreferences = (SharedPreferences) gp3Var2.i;
                il0Var.i = Math.max(5, Math.min(720, sharedPreferences.getInt("rest_min", 90)));
                il0Var.h = sharedPreferences.getBoolean("rest_repeat", true);
                return new qt0(dl0Var19.j, il0Var, dl0Var19.D0, new hu3(dl0Var19, il0Var, false));
            }, view -> dl0Var19.H(dl0Var19.j.f, dl0Var19.j.g, true),
                    view -> dl0Var19.A0 = view);
        }
    }
}
