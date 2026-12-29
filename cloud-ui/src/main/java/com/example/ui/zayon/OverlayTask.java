package com.example.ui.zayon;

import android.animation.ValueAnimator;
import android.view.View;
import android.view.animation.LinearInterpolator;
import com.example.guarly.cloud.resources.R;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/* Overlay-only callback cases extracted from the existing y4 dispatcher. */
public final /* synthetic */ class OverlayTask implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ OverlayTask(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }







    @Override // java.lang.Runnable
    public final void run() {
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 8:
                ((hu3) obj).u();
                return;
            case 17:
                ((OverlayPanelController) ((vx2) obj).j).l();
                return;
            case 22:
                al0 al0Var = (al0) obj;
                OverlayPanelController dl0Var2 = (OverlayPanelController) al0Var.j;
                if (dl0Var2.M) {
                    return;
                }
                // A loading or failed launch is not foreground evidence. The watcher
                // continues to observe; only Q(true) can start the introduction.
                dl0Var2.h1 = true;
                PrivilegeManager.e(dl0Var2.a).b(dl0Var2.k1);
                if (dl0Var2.e0()) {
                    return;
                }
                dl0Var2.l.postDelayed(dl0Var2.p1, 2000L);
                return;
            case 23:
                OverlayPanelTicker rk0Var = (OverlayPanelTicker) obj;
                OverlayPanelController dl0Var = rk0Var.i;
                dl0Var.l.post(new OverlayDispatch(rk0Var, 7, dl0Var.K()));
                return;
            case 28:
                ((OverlayResolutionBridge) obj).a.n();
                return;
        }
    }
}
