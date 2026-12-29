package com.example.ui.zayon;

import android.content.Intent;
import android.net.Uri;
import android.view.View;

/* Overlay-only callback cases extracted from the existing d1 dispatcher. */
public final /* synthetic */ class OverlayClickAction implements View.OnClickListener {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ OverlayClickAction(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }

    @Override // android.view.View.OnClickListener
    public final void onClick(View view) {
        switch (this.h) {
            case 7: {
                OverlayPanelController dl0Var = (OverlayPanelController) this.i;
                Uri uri = dl0Var.b0;
                if (uri != null) {
                    Intent intent = new Intent("android.intent.action.VIEW");
                    intent.setDataAndType(uri, "image/jpeg");
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        dl0Var.a.startActivity(intent);
                        break;
                    } catch (RuntimeException unused) {
                        return;
                    }
                }
                break;
            }
        }
    }
}
