package com.example.ui.zayon;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import com.zayon.optimize.overlay.OverlayService;

public final class g7 extends BroadcastReceiver {
    public final /* synthetic */ int a;
    public final Object b;

    public /* synthetic */ g7(int i, Object obj) {
        this.a = i;
        this.b = obj;
    }

    @Override // android.content.BroadcastReceiver
    public final void onReceive(Context context, Intent intent) {
        switch (this.a) {
            case 6:
                OverlayService overlayService = (OverlayService) this.b;
                boolean z = OverlayService.p;
                overlayService.a();
                return;
            default:
                return;
        }
    }
}
