package com.example.cloud.features;

import com.example.cloud.ui.CloudDeviceMetricsPolicy;

/** The measured device values, not a substitute for missing sensor data. */
public final class RealCloudDeviceMetricsPolicy implements CloudDeviceMetricsPolicy {
    @Override public float cpuBusyFraction(long idleDelta, long totalDelta) {
        return Math.max(0.0f, Math.min(1.0f, 1.0f - idleDelta / (float) totalDelta));
    }
    @Override public float percent(long value, long total) {
        return value * 100.0f / total;
    }
    @Override public float temperatureCelsius(int tenths) {
        return tenths / 10.0f;
    }
}
