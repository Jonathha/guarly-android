package com.example.ui.zayon;

import com.example.R;

import android.content.BroadcastReceiver;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.zayon.optimize.overlay.ResolutionManager$RevertReceiver;
import java.util.regex.Matcher;

public final /* synthetic */ class i1 implements FloatTweenCallback, AdbConnectCallback, ShellLineCallback, dt0 {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ i1(int i, Object obj) {
        this.h = i;
        this.i = obj;
    }

    @Override // defpackage.ShellLineCallback
    public void b(String str) {
        String str2;
        String strTrim;
        int iIndexOf;
        int i;
        int i2 = this.h;
        boolean z = false;
        int i3 = 1;
        Object obj = this.i;
        switch (i2) {
            default:
                int[] iArr = (int[]) obj;
                try {
                    i = Integer.parseInt(str.trim());
                } catch (NumberFormatException unused2) {
                    i = -1;
                }
                iArr[0] = i;
                break;
        }
    }

    @Override // defpackage.dt0
    public void e(boolean z, boolean z2) {
        BroadcastReceiver.PendingResult pendingResult = (BroadcastReceiver.PendingResult) this.i;
        int i = ResolutionManager$RevertReceiver.a;
        pendingResult.finish();
    }

    @Override // defpackage.FloatTweenCallback
    public void h(float f) {
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 18:
                ((FrameLayout) obj).setAlpha(f);
                break;
            default:
                break;
        }
    }

    @Override // defpackage.AdbConnectCallback
    public void j(String str, boolean z) {
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 1:
                ((PrivilegeManager) obj).h();
                break;
        }
    }
}
