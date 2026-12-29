package com.example.ui.zayon;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import com.example.R;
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

/*
 * Reconstructed from APP-Guarly defpackage/a5.java with active repo-publico cases:
 *   case 0  -> AdbConnectionKeeper wireless ADB pairing (vl0)
 *   case 4  -> GameCatalogCache background Callable -> Consumer dispatch (u6, c10)
 *   case 6  -> GameSpaceActivity carousel load backed by GameLibrary + GameCatalogCache
 *   case 8  -> q20 async app icon load
 *   case 9  -> q20 capability post fallback
 *   case 16 -> qm0 killed app stat update (d5)
 *   default -> ShellLineCallback stream reader (ws2, AdbShellBackend, ShizukuShellBackend)
 */
public final /* synthetic */ class a5 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;
    public final /* synthetic */ Object k;

    public /* synthetic */ a5(int i, Object obj, Object obj2, Object obj3) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
        this.k = obj3;
    }

    public /* synthetic */ a5(int i, Object obj, Object obj2, String str) {
        this.h = i;
        this.i = obj;
        this.k = obj2;
        this.j = str;
    }

    @Override // java.lang.Runnable
    public final void run() {
        Object objCall;
        Drawable applicationIcon;
        boolean zConnectTls = false;
        switch (this.h) {
            case 0: {
                AdbConnectionKeeper f5Var = (AdbConnectionKeeper) this.i;
                String str = (String) this.j;
                AdbConnectCallback e5Var = (AdbConnectCallback) this.k;
                String resultMsg;
                AdbMdns adbMdns = null;
                try {
                    ZayonAdbConnectionManager z4VarG = ZayonAdbConnectionManager.getInstance(f5Var.a);
                    f5Var.h(z4VarG, 3);
                    int[] iArr = {-1};
                    InetAddress[] addrRef = {null};
                    Object obj = new Object();
                    adbMdns = new AdbMdns(f5Var.a, AdbMdns.SERVICE_TYPE_TLS_PAIRING, new d0(obj, addrRef, iArr, 3));
                    adbMdns.start();
                    synchronized (obj) {
                        if (iArr[0] < 0) {
                            obj.wait(20000L);
                        }
                    }
                    if (iArr[0] < 0) {
                        zConnectTls = false;
                        resultMsg = ee2.n(f5Var.a).getString(com.example.R.string.pr_adb_pair_port_none);
                    } else {
                        InetAddress discovered = addrRef[0];
                        boolean zPair = z4VarG.pair(discovered != null ? discovered.getHostAddress() : "127.0.0.1", iArr[0], str);
                        Context context = f5Var.a;
                        if (zPair) {
                            zConnectTls = z4VarG.connectTls(context, 30000L);
                            if (zConnectTls) {
                                f5Var.e = 3;
                                f5Var.g(z4VarG);
                            }
                            resultMsg = zConnectTls
                                    ? ee2.n(context).getString(com.example.R.string.pr_adb_wireless_ok)
                                    : ee2.n(context).getString(com.example.R.string.pr_adb_pair_conn_fail);
                        } else {
                            zConnectTls = false;
                            resultMsg = ee2.n(context).getString(com.example.R.string.pr_adb_pair_fail);
                        }
                    }
                } catch (Throwable th) {
                    zConnectTls = false;
                    resultMsg = f5Var.k(th);
                } finally {
                    if (adbMdns != null) {
                        try {
                            adbMdns.stop();
                        } catch (Throwable unused) {
                        }
                    }
                }
                f5Var.e(zConnectTls, resultMsg, e5Var);
                return;
            }
            default: {
                InputStream inputStream = (InputStream) this.i;
                ShellLineCallback bc1Var = (ShellLineCallback) this.j;
                Runnable runnable2 = (Runnable) this.k;
                try {
                    try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                        while (true) {
                            String line = bufferedReader.readLine();
                            if (line == null) {
                                break;
                            }
                            bc1Var.b(line);
                        }
                    }
                    if (runnable2 != null) {
                        runnable2.run();
                    }
                } catch (Exception unused) {
                    if (runnable2 != null) {
                        runnable2.run();
                    }
                } catch (Throwable th) {
                    if (runnable2 != null) {
                        runnable2.run();
                    }
                    throw th;
                }
                return;
            }
        }
    }
}
