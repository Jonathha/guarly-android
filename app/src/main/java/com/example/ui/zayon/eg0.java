package com.example.ui.zayon;

import android.content.BroadcastReceiver;
import com.example.cloud.ui.DeviceMetricMath;
import android.content.Context;
import android.content.Intent;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/eg0.smali */
public final class eg0 extends BroadcastReceiver {
    public final /* synthetic */ int a;
    public final /* synthetic */ fg0 b;

    public /* synthetic */ eg0(fg0 fg0Var, int i) {
        this.a = i;
        this.b = fg0Var;
    }

    @Override // android.content.BroadcastReceiver
    public final void onReceive(Context context, Intent intent) {
        int i = this.a;
        fg0 fg0Var = this.b;
        switch (i) {
            case 0:
                boolean[] zArr = fg0Var.g;
                if (fg0Var.j) {
                    int intExtra = intent.getIntExtra("level", -1);
                    int intExtra2 = intent.getIntExtra("scale", -1);
                    int intExtra3 = intent.getIntExtra("temperature", Integer.MIN_VALUE);
                    if (zArr[3]) {
                        float measured = DeviceMetricMath.percent(intExtra, intExtra2);
                        fg0Var.g(3, Float.isNaN(measured) ? -1 : Math.round(measured));
                    }
                    if (zArr[4]) {
                        float measured = DeviceMetricMath.temperatureCelsius(intExtra3);
                        fg0Var.g(4, Float.isNaN(measured) ? -1 : Math.round(measured));
                    }
                    break;
                }
                break;
            default:
                boolean zEquals = "android.intent.action.SCREEN_OFF".equals(intent.getAction());
                if (zEquals != fg0Var.k) {
                    fg0Var.k = zEquals;
                    if (!zEquals) {
                        fg0Var.a();
                    } else {
                        fg0Var.j();
                    }
                    break;
                }
                break;
        }
    }
}
