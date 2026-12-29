package com.example.ui.zayon;

import android.view.View;
import android.widget.ImageView;
import java.util.function.IntConsumer;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/y00.smali */
public final /* synthetic */ class y00 implements View.OnClickListener {
    public final /* synthetic */ int h;
    public final /* synthetic */ int i;
    public final /* synthetic */ Object j;

    public /* synthetic */ y00(Object obj, int i, int i2) {
        this.h = i2;
        this.j = obj;
        this.i = i;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        int i = this.h;
        int i2 = this.i;
        Object obj = this.j;
        switch (i) {
            case 3:
                ((IntConsumer) obj).accept(i2);
                break;
        }
    }
}
