package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;

public final /* synthetic */ class OverlayIndexedTask implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ int i;
    public final /* synthetic */ Object j;

    public /* synthetic */ OverlayIndexedTask(Object obj, int i, int i2) {
        this.h = i2;
        this.j = obj;
        this.i = i;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            case 2:
                final HeatMonitor d40Var = (HeatMonitor) this.j;
                final int i5 = this.i;
                final boolean z2 = uc1.c(d40Var.a).a;
                d40Var.c.post(new Runnable() { // from class: c40
                    @Override // java.lang.Runnable
                    public final void run() {
                        HeatMonitor d40Var2 = d40Var;
                        if (d40Var2.i) {
                            return;
                        }
                        d40Var2.d.c(i5, d40Var2.j, z2);
                    }
                });
                return;
            case 6:
                final pk0 pk0Var = (pk0) this.j;
                final int i8 = this.i;
                OverlayPanelController dl0Var = pk0Var.a;
                Context context = dl0Var.a;
                String str = dl0Var.b;
                boolean zC = dl0Var.shouldRunForegroundEffects(true) && GfxProfileApplier.updateRefreshRate(context, str, i8);
                final boolean zApplied = zC;
                final boolean zC2 = BatterySaver.isBatterySaverOn(pk0Var.a.a);
                pk0Var.a.l.post(new Runnable() { // from class: bl0
                    @Override // java.lang.Runnable
                    public final void run() {
                        pk0 pk0Var2 = pk0Var;
                        boolean z4 = zApplied;
                        int i10 = i8;
                        boolean FloatTweenCallback = zC2;
                        if (pk0Var2.a.M) {
                            return;
                        }
                        hs0 modal = pk0Var2.a.t0;
                        if (modal != null && modal.h == pk0Var2) {
                            modal.selectionPending = false;
                            int accepted = GfxProfileApplier.confirmedRefreshRate(pk0Var2.a.a, pk0Var2.a.b);
                            modal.r = z4 ? i10 : (accepted > 0 ? accepted : -1);
                            modal.invalidate();
                        }
                        if (!z4) {
                            OverlayPanelController dl0Var2 = pk0Var2.a;
                            dl0Var2.X(2, dl0Var2.a.getString(com.example.guarly.cloud.resources.R.string.hd_refresh_fail));
                            return;
                        }
                        if (i10 > 0 && FloatTweenCallback) {
                            OverlayPanelController dl0Var3 = pk0Var2.a;
                            dl0Var3.X(0, dl0Var3.a.getString(com.example.guarly.cloud.resources.R.string.hd_refresh_limited));
                        } else {
                            OverlayPanelController dl0Var4 = pk0Var2.a;
                            dl0Var4.X(i10 > 0 ? 1 : 0, i10 > 0 ? dl0Var4.a.getString(com.example.guarly.cloud.resources.R.string.hd_refresh_hz, Integer.valueOf(i10)) : dl0Var4.a.getString(com.example.guarly.cloud.resources.R.string.hd_refresh_default));
                        }
                    }
                });
                return;
        }
    }
}
