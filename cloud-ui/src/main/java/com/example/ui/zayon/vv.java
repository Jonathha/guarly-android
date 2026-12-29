package com.example.ui.zayon;

public final /* synthetic */ class vv implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ long i;
    public final /* synthetic */ Object j;
    public final /* synthetic */ Object k;

    public /* synthetic */ vv(Object obj, Object obj2, long j, int i) {
        this.h = i;
        this.j = obj;
        this.k = obj2;
        this.i = j;
    }

    @Override // java.lang.Runnable
    public final void run() {
        switch (this.h) {
            default:
                al0 al0Var = (al0) this.j;
                String str2 = (String) this.k;
                long j2 = this.i;
                if (!((OverlayPanelController) al0Var.j).M) {
                    OverlayPanelController panel = (OverlayPanelController) al0Var.j;
                    boolean foreground = panel.b.equals(str2);
                    if (foreground) {
                        panel.i1 = true;
                        panel.Q(true);
                    }
                    if (!foreground && System.currentTimeMillis() < j2) {
                        panel.l.postDelayed(al0Var, 150L);
                    } else {
                        panel.l.post(new OverlayTask(22, al0Var));
                    }
                }
                break;
        }
    }
}
