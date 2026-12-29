package com.example.ui.zayon;

import android.content.Context;
import com.example.cloud.ui.DeviceMetricMath;
import com.zayon.optimize.core.ZyCore;

/*
 * Reconstructed from:
 *   CODIGO_DESCOMPILADO/java/defpackage/ik.java (JADX)
 *   ORIGINAIS/Zayon_v1.0.6(14)_src/smali/ik.smali
 *
 * PARTIAL, on purpose. R8-merged CPU sampler (ik(Context) + c()) with unrelated
 * xs1 APK-signature reader and fx4/sw4 ExoPlayer error tracker whose classes are absent.
 */
public final class ik {
    public long h;
    public long i;
    public Object j;

    public ik(Context context) {
        this.h = -1L;
        this.j = PrivilegeManager.e(context);
    }

    public float c() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? reset() : effects.sampleCpu(this);
    }

    // Values are cumulative Linux counters; a partial, negative or overflowing
    // sample must not create a plausible-looking CPU percentage.
    static long[] counters(String line) {
        if (line == null) return null;
        String[] parts = null;
        for (String row : line.split("\\r?\\n")) {
            String[] tokens = row.trim().split("\\s+");
            if (tokens.length == 0 || !"cpu".equals(tokens[0])) continue;
            if (parts != null) return null; // ambiguous aggregate sample
            parts = tokens;
        }
        if (parts == null || parts.length < 5) return null;
        try {
            long total = 0, idle = 0;
            for (int index = 1; index < parts.length; index++) {
                long value = Long.parseLong(parts[index]);
                if (value < 0) return null;
                total = Math.addExact(total, value);
                if (index == 4 || index == 5) idle = Math.addExact(idle, value);
            }
            return new long[]{idle, total};
        } catch (NumberFormatException | ArithmeticException malformed) {
            return null;
        }
    }

    public float measuredCpu(String line) {
        long[] sample = counters(line);
        if (sample == null) return reset();
        long previousIdle = this.h, previousTotal = this.i;
        this.h = sample[0];
        this.i = sample[1];
        if (previousIdle < 0 || this.h < previousIdle || this.i <= previousTotal) {
            return Float.NaN;
        }
        return DeviceMetricMath.cpuBusyFraction(this.h - previousIdle, this.i - previousTotal);
    }

    public float reset() {
        this.h = -1L;
        this.i = 0L;
        return Float.NaN;
    }
}
