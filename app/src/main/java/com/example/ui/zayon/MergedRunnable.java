package com.example.ui.zayon;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;
import com.example.R;
import com.example.data.logs.AppLogStore;
import com.zayon.optimize.core.ZyCore;
import java.util.ArrayList;
import com.example.ui.zayon.gamespace.GameEntry;

public final /* synthetic */ class MergedRunnable implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ boolean j;
    public final /* synthetic */ Object k;

    public /* synthetic */ MergedRunnable(int i, Object obj, Object obj2, boolean z) {
        this.h = i;
        this.i = obj;
        this.j = z;
        this.k = obj2;
    }

    /* JADX WARN: Code duplicated, block: B:110:0x023a  */
    @Override // java.lang.Runnable
    public final void run() {
        Activity activity;
        PackageManager packageManager;
        Intent launchIntentForPackage;
        int i;
        ActivityInfo activityInfo;
        int i2 = 11;
        int i3 = 5;
        s20 s20Var = null;
        boolean z = false;
        z = false;
        boolean z2 = false;
        z = false;
        final int i4 = 1;
        switch (this.h) {
            case 4:
                UsbOtgManager ak0Var = (UsbOtgManager) this.i;
                boolean z9 = this.j;
                String str4 = (String) this.k;
                ak0Var.getClass();
                ak0Var.b(z9 ? 5 : 3, str4, !z9);
                return;
            default:
                new g10(this.h, this.i, this.k, this.j).run();
                return;
        }
    }
}
