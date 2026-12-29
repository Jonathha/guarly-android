package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.SystemClock;

public final /* synthetic */ class p00 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ int i;
    public final /* synthetic */ Object j;

    public /* synthetic */ p00(Object obj, int i, int i2) {
        this.h = i2;
        this.j = obj;
        this.i = i;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 5:
                dg0 dg0Var = (dg0) this.j;
                int i7 = this.i;
                fg0 fg0Var = dg0Var.i;
                if (fg0Var.j) {
                    fg0Var.g(2, i7);
                    return;
                }
                return;
            default:
                r41 r41Var = (r41) this.j;
                int i14 = this.i;
                if (r41Var.p || i14 != r41Var.h) {
                    return;
                }
                if (SystemClock.uptimeMillis() - r41Var.j > 30000) {
                    r41Var.i = 0;
                }
                int i15 = r41Var.i;
                long[] jArr = r41.I;
                if (i15 >= jArr.length) {
                    return;
                }
                Handler handler = r41Var.l;
                q41 q41Var = new q41(r41Var, 2);
                r41Var.i = i15 + 1;
                handler.postDelayed(q41Var, jArr[i15]);
                return;
        }
    }
}
