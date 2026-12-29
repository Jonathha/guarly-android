package com.example.ui.zayon;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/zf0.smali */
public final /* synthetic */ class zf0 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ fg0 i;

    public /* synthetic */ zf0(fg0 fg0Var, int i) {
        this.h = i;
        this.i = fg0Var;
    }

    @Override // java.lang.Runnable
    public final void run() {
        int i = this.h;
        fg0 fg0Var = this.i;
        switch (i) {
            case 0:
                if (fg0Var.j && !fg0Var.k) {
                    fg0Var.K = 0;
                    ShellProcessHandle cc1Var = fg0Var.q;
                    if (cc1Var == null || !cc1Var.alive()) {
                        fg0Var.L.run();
                    }
                    break;
                }
                break;
            case 1:
                fg0Var.r = -1;
                fg0Var.b();
                break;
            default:
                fg0Var.l = false;
                if (fg0Var.j) {
                    fg0Var.c.accept(fg0Var.h.clone(), fg0Var.i);
                }
                break;
        }
    }
}
