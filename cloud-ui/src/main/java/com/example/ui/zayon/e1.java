package com.example.ui.zayon;

import android.os.Handler;
import android.view.View;
import android.view.animation.PathInterpolator;
import com.example.ui.zayon.gamespace.GameEntry;
import java.util.ArrayList;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/e1.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/e1.smali
 */
public final /* synthetic */ class e1 implements View.OnClickListener {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;

    public /* synthetic */ e1(Object obj, int i, Object obj2) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        switch (this.h) {
            case 0:
                ((m1) this.i).b((Runnable) this.j);
                break;
            case 1:
                ((m1) this.i).b((Runnable) this.j);
                break;

        }
    }
}
