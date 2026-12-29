package com.example.ui.zayon;

import android.content.Context;
import android.os.Handler;
import com.example.R;
import java.io.Serializable;
import java.util.Locale;

public final /* synthetic */ class c5 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ int i;
    public final /* synthetic */ Object j;
    public final /* synthetic */ Object k;

    public /* synthetic */ c5(Object obj, int i, Object obj2, int i2) {
        this.h = i2;
        this.j = obj;
        this.i = i;
        this.k = obj2;
    }

    public /* synthetic */ c5(Object obj, Serializable serializable, int i, int i2) {
        this.h = i2;
        this.j = obj;
        this.k = serializable;
        this.i = i;
    }

    @Override // java.lang.Runnable
    public final void run() {
        String strK;
        boolean zConnect = false;
        switch (this.h) {
            case 0:
                AdbConnectionKeeper f5Var = (AdbConnectionKeeper) this.j;
                int i = this.i;
                AdbConnectCallback e5Var = (AdbConnectCallback) this.k;
                try {
                    ZayonAdbConnectionManager adbManager = ZayonAdbConnectionManager.getInstance(f5Var.a);
                    f5Var.h(adbManager, 2);
                    adbManager.setHostAddress("127.0.0.1");
                    zConnect = adbManager.connect(i);
                    if (zConnect) {
                        f5Var.e = 2;
                    }
                    Context context = f5Var.a;
                    strK = zConnect ? ee2.n(context).getString(com.example.R.string.pr_adb_tcp_ok) : ee2.n(context).getString(com.example.R.string.pr_adb_tcp_fail, Integer.valueOf(i));
                } catch (Throwable th) {
                    strK = f5Var.k(th);
                }
                f5Var.e(zConnect, strK, e5Var);
                return;
            case 8:
                fg0 fg0Var = (fg0) this.j;
                int i8 = this.i;
                ShellProcessHandle cc1Var = (ShellProcessHandle) this.k;
                if (i8 != fg0Var.s) {
                    Handler handler = fg0Var.n;
                    if (handler == null) {
                        new Thread(new ShellProcessCloseRunnable(cc1Var, 1), "zayon-monitor-close").start();
                    } else {
                        handler.post(new ShellProcessCloseRunnable(cc1Var, 1));
                    }
                } else {
                    fg0Var.q = cc1Var;
                }
                return;
            default:
                r41 r41Var = (r41) this.j;
                int i12 = this.i;
                int i13 = ((int[]) this.k)[0];
                if (i12 == r41Var.h) {
                    r41Var.g = null;
                    r41Var.F = null;
                    if (i13 == 1 || i13 == 3) {
                        r41Var.k = true;
                    } else {
                        r41Var.l.post(new p00(r41Var, i12, 10));
                    }
                }
                return;
        }
    }
}
