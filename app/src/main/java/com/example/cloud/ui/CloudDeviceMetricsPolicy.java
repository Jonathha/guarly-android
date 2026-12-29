package com.example.cloud.ui;

/** Read-only telemetry arithmetic. The host owns sources, sampling, and permission checks. */
public interface CloudDeviceMetricsPolicy {
    float cpuBusyFraction(long idleDelta, long totalDelta);
    float percent(long value, long total);
    float temperatureCelsius(int tenths);
}
