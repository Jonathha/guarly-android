package com.example.ui.zayon;

import android.content.SharedPreferences;
import android.media.AudioManager;

final class OverlayPanelContentPresentation {
    private OverlayPanelContentPresentation() {}

    static int[] slots(gp3 gp3Var) {
        int[] iArr = new int[12];
        for (int i = 0; i < 12; i++) {
            gp3Var.getClass();
            iArr[i] = i;
        }
        String string = ((SharedPreferences) gp3Var.i).getString("slots", null);
        if (string != null) {
            String[] strArrSplit = string.split(",");
            if (strArrSplit.length == 12) {
                for (int i2 = 0; i2 < 12; i2++) {
                    try {
                        int i3 = Integer.parseInt(strArrSplit[i2].trim());
                        iu iuVar = (i3 < 0 || i3 >= OverlayFeatureCatalog.c.length) ? null : OverlayFeatureCatalog.c[i3];
                        iArr[i2] = iuVar == null ? -1 : i3;
                    } catch (NumberFormatException unused) {
                        for (int i4 = 0; i4 < 12; i4++) {
                            iArr[i4] = i4;
                        }
                    }
                }
            }
        }
        return iArr;
    }

    static int volumePercent(AudioManager audioManager) {
        int streamMaxVolume;
        int iRound = 72;
        if (audioManager != null && (streamMaxVolume = audioManager.getStreamMaxVolume(3)) > 0) {
            iRound = Math.round((audioManager.getStreamVolume(3) * 100.0f) / streamMaxVolume);
        }
        return iRound;
    }
}
