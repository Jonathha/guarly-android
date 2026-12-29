package com.example.cloud.ui;

import com.example.data.logs.AppLogStore;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shared host boundary for actual sampled facts and the pinned protected policy. */
public final class DeviceMetricMath {
    private DeviceMetricMath() {}
    private static final AtomicBoolean reported = new AtomicBoolean();

    public static float cpuBusyFraction(long idleDelta, long totalDelta) {
        return cpuBusyFraction(idleDelta, totalDelta, CloudUiRuntime.deviceMetricsPolicyOrNull());
    }
    public static float percent(long value, long total) {
        return percent(value, total, CloudUiRuntime.deviceMetricsPolicyOrNull());
    }
    public static float temperatureCelsius(int tenths) {
        return temperatureCelsius(tenths, CloudUiRuntime.deviceMetricsPolicyOrNull());
    }

    static float cpuBusyFraction(long idleDelta, long totalDelta, CloudDeviceMetricsPolicy policy) {
        if (totalDelta <= 0 || idleDelta < 0 || idleDelta > totalDelta) return Float.NaN;
        float fallback = Math.max(0.0f, Math.min(1.0f, 1.0f - idleDelta / (float) totalDelta));
        if (policy != null) {
            try {
                float result = policy.cpuBusyFraction(idleDelta, totalDelta);
                if (Float.isFinite(result) && result >= 0 && result <= 1) return result;
            } catch (RuntimeException | LinkageError ignored) {}
            reportFallback();
        }
        return fallback;
    }

    static float percent(long value, long total, CloudDeviceMetricsPolicy policy) {
        if (total <= 0 || value < 0 || value > total) return Float.NaN;
        float fallback = value * 100.0f / total;
        if (policy != null) {
            try {
                float result = policy.percent(value, total);
                if (Float.isFinite(result) && result >= 0 && result <= 100) return result;
            } catch (RuntimeException | LinkageError ignored) {}
            reportFallback();
        }
        return fallback;
    }

    static float temperatureCelsius(int tenths, CloudDeviceMetricsPolicy policy) {
        if (tenths == Integer.MIN_VALUE) return Float.NaN;
        if (policy != null) {
            try {
                float result = policy.temperatureCelsius(tenths);
                if (Float.isFinite(result)) return result;
            } catch (RuntimeException | LinkageError ignored) {}
            reportFallback();
        }
        return tenths / 10.0f;
    }

    private static void reportFallback() {
        if (reported.compareAndSet(false, true)) {
            AppLogStore.warn("gamespace", "Interpretação Nuvem de métricas indisponível; usando a medição instalada");
        }
    }
}
