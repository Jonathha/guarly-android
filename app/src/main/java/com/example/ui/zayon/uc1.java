package com.example.ui.zayon;

import android.content.Context;
import android.app.ActivityManager;
import com.example.data.logs.AppLogStore;
import android.os.SystemClock;
import com.zayon.optimize.core.ZyCore;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/* JADX INFO: loaded from: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/uc1.smali */
public abstract class uc1 {
    public static RamCleanResult c(Context context) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? new RamCleanResult(0,0,0L,false) : effects.clearRam(context);
    }

    public static long[] measureFramework(Context context) {
        try {
            ActivityManager manager = context.getSystemService(ActivityManager.class);
            if (manager != null) {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                manager.getMemoryInfo(info);
                long[] value = new long[]{info.totalMem / 1024L, info.availMem / 1024L};
                if (validSample(value)) return value;
            }
        } catch (RuntimeException unavailable) { /* no measurement from this source */ }
        return null;
    }

    public static boolean validSample(long[] sample) {
        return sample != null && sample.length == 2 && sample[0] > 0
                && sample[1] >= 0 && sample[1] <= sample[0];
    }

    // The positive delta is an observation, not a causal claim that a particular
    // command reclaimed those bytes. Don't celebrate an invalid/no-gain sample.
    public static RamCleanResult result(long[] before, long[] after, boolean dispatched) {
        if (!validSample(before)) return new RamCleanResult(0, 0, 0L, false);
        if (!dispatched || !validSample(after) || before[0] != after[0] || after[1] <= before[1])
            return new RamCleanResult(h(before), h(before), 0L, false);
        long delta = after[1] - before[1];
        if (delta > Long.MAX_VALUE / 1024L) return new RamCleanResult(h(before), h(before), 0L, false);
        return new RamCleanResult(h(before), h(after), delta * 1024L, true);
    }

    public static long[] f() {
        long j2 = -1;
        long j3 = -1;
        try (BufferedReader bufferedReader = new BufferedReader(new FileReader("/proc/meminfo"))) {
            String line;
            while ((line = bufferedReader.readLine()) != null && (j3 < 0 || j2 < 0)) {
                if (line.startsWith("MemTotal:")) {
                    String[] strArrSplit = line.trim().split("\\s+");
                    j3 = strArrSplit.length >= 2 ? Long.parseLong(strArrSplit[1]) : -1L;
                } else if (line.startsWith("MemAvailable:")) {
                    String[] strArrSplit2 = line.trim().split("\\s+");
                    j2 = strArrSplit2.length >= 2 ? Long.parseLong(strArrSplit2[1]) : -1L;
                }
            }
        } catch (IOException | RuntimeException unused) {
        }
        return new long[]{j3, j2};
    }

    public static int h(long[] jArr) {
        if (!validSample(jArr)) return 0;
        long j2 = jArr[0];
        if (j2 <= 0) {
            return 0;
        }
        return Math.round(((j2 - jArr[1]) * 100.0f) / j2);
    }
}
