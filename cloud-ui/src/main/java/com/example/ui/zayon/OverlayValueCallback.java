package com.example.ui.zayon;

import com.example.guarly.cloud.resources.R;

import android.content.BroadcastReceiver;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import com.zayon.optimize.overlay.ResolutionManager$RevertReceiver;
import java.util.regex.Matcher;

public final /* synthetic */ class OverlayValueCallback implements FloatTweenCallback, ShellLineCallback {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;

    public /* synthetic */ OverlayValueCallback(int i, Object obj) {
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
            case 4:
                ForegroundAppWatcher jxVar = (ForegroundAppWatcher) obj;
                if (!jxVar.h) {
                    int iIndexOf2 = str.indexOf(91);
                    int iLastIndexOf = str.lastIndexOf(93);
                    if (iIndexOf2 >= 0 && iLastIndexOf > iIndexOf2) {
                        jxVar.g = true;
                        String[] strArrSplit = str.substring(iIndexOf2 + 1, iLastIndexOf).split(",");
                        if (str.contains("set_resumed_activity")) {
                            if (strArrSplit.length >= 2 && (iIndexOf = (strTrim = strArrSplit[1].trim()).indexOf(47)) > 0) {
                                String strSubstring = strTrim.substring(0, iIndexOf);
                                if (strSubstring.equals(jxVar.b)) {
                                    jxVar.i = true;
                                    jxVar.crashedPid = -1;
                                }
                                jxVar.d.post(new ForegroundAppUpdateRunnable(jxVar, strSubstring, i3));
                            }
                            break;
                        } else {
                            if (str.contains("am_crash")) {
                                if (Build.VERSION.SDK_INT >= 34 && "1".equals(strArrSplit[strArrSplit.length - 1].trim())) {
                                    z = true;
                                }
                                if (strArrSplit.length >= 3 && jxVar.i && (str2 = jxVar.b) != null && str2.equals(strArrSplit[2].trim()) && sameAndroidUser(strArrSplit[0]) && !z) {
                                    jxVar.crashedPid = positivePid(strArrSplit[1]);
                                    break;
                                }
                            } else if (str.contains("am_proc_died") && strArrSplit.length >= 3 && jxVar.b != null && jxVar.i && jxVar.b.equals(strArrSplit[2].trim()) && sameAndroidUser(strArrSplit[0])) {
                                int pid = positivePid(strArrSplit[1]);
                                if (pid <= 0) break;
                                boolean crashed = pid == jxVar.crashedPid;
                                if (crashed) jxVar.crashedPid = -1;
                                jxVar.d.post(() -> jxVar.processDied(crashed));
                                break;
                            }
                        }
                    }
                }
                break;
            case 10:
                NetworkPingMonitor pingMonitor = (NetworkPingMonitor) obj;
                Matcher matcher = NetworkPingMonitor.PING_TIME_PATTERN.matcher(str);
                if (matcher.find()) {
                    try {
                        pingMonitor.lastPingMs = Float.parseFloat(matcher.group(1));
                        pingMonitor.pingSampleReady = true;
                    } catch (NumberFormatException unused) {
                        return;
                    }
                }
                break;
        }
    }



    private static int positivePid(String raw) {
        try {
            int pid = Integer.parseInt(raw.trim());
            return pid > 0 ? pid : -1;
        } catch (NumberFormatException invalid) {
            return -1;
        }
    }

    private static boolean sameAndroidUser(String raw) {
        try {
            int user = Integer.parseInt(raw.trim());
            // Android stores the user in the UID's per-user range (same
            // identity binding used by GameSpaceRestartStop).
            return user >= 0 && user == android.os.Process.myUid() / 100000;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    @Override // defpackage.FloatTweenCallback
    public void h(float f) {
        int i = this.h;
        Object obj = this.i;
        switch (i) {
            case 6:
                ((wf0) obj).setAlpha(f);
                break;
            case 13:
                OverlayControlsView yl0Var = (OverlayControlsView) obj;
                yl0Var.o = f;
                yl0Var.invalidate();
                break;
            case 14:
                ((TouchSensitivityPanelView) obj).invalidate();
                break;
        }
    }


}
