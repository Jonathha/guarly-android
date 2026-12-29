package com.example.ui.zayon;

import android.content.Intent;
import android.net.Uri;
import android.view.View;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/d1.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/d1.smali
 *
 * PARTIAL, on purpose. R8-merged 9-case View.OnClickListener. Rebuilt cases so far:
 *   case 0 (:pswitch_7) -> m1 backdrop scrim click dismisses dialog
 *   case 6 (:pswitch_1) -> a5.run()
 *   case 7 (:pswitch_0) -> OverlayPanelController screenshot URI preview launch
 * Remaining GameSpace cases (case 1 rc, case 4 a91, default qm0) are deferred to
 * Units 4-5; Group C dialog cases (ef, w20, uc0) remain omitted. Name preserved.
 */
public final /* synthetic */ class d1 implements View.OnClickListener {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ d1(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        switch (this.h) {
            case 6:
                ((a5) this.i).run();
                break;
        }
    }
}
