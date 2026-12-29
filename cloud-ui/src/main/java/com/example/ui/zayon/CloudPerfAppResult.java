package com.example.ui.zayon;
import android.view.View;
import com.example.guarly.cloud.resources.R;
import com.example.ui.zayon.gamespace.CloudGameSpaceScreen;

/** Recovered UI-only result branch; privileged game launch remains in host d5. */
final class CloudPerfAppResult implements Runnable {
    private final qm0 page;
    private final View view;
    private final pm0 item;
    private final boolean success;
    CloudPerfAppResult(qm0 page, View view, pm0 item, boolean success) {
        this.page=page;this.view=view;this.item=item;this.success=success;
    }
    @Override public void run(){
                qm0 qm0Var = this.page;
                View view = this.view;
                pm0 pm0Var = this.item;
                boolean z3 = this.success;
                if (qm0Var.f0) {
                    return;
                }
                if (z3) {
                    qm0Var.e(view, 2);
                    view.animate().alpha(0.35f).setDuration(300L).setInterpolator(AnimInterpolators.h).start();
                    view.animate().translationX(qm0Var.d * 16.0f).setDuration(350L).setInterpolator(AnimInterpolators.a).start();
                    qm0Var.e.postDelayed(new CloudPageRunnable(16, qm0Var, view, pm0Var), 700L);
                    return;
                }
                qm0Var.e(view, 0);
                view.findViewById(com.example.guarly.cloud.resources.R.id.pf_app_btn).setTag(null);
                qm0Var.h0--;
                jz1 jz1Var = qm0Var.c;
                String string = qm0Var.b.getString(com.example.guarly.cloud.resources.R.string.gs_stop_fail, pm0Var.b);
                int i2 = qm0Var.R;
                CloudGameSpaceScreen gameSpaceActivity2 = (CloudGameSpaceScreen) jz1Var.i;
                gameSpaceActivity2.I(com.example.guarly.cloud.resources.R.drawable.ic_block, i2, string);

    }
}
