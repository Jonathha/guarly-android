package com.example.cloud.ui;

import com.example.cloud.features.RealCloudDeviceMetricsPolicy;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CloudDeviceMetricsPolicyTest {
    private final CloudDeviceMetricsPolicy real = new RealCloudDeviceMetricsPolicy();

    @Test public void actualPolicyMatchesInstalledArithmetic() {
        for (long total = 1; total <= 100; total++) {
            for (long value = 0; value <= total; value++) {
                assertEquals(DeviceMetricMath.cpuBusyFraction(value, total, null),
                        DeviceMetricMath.cpuBusyFraction(value, total, real), 0f);
                assertEquals(DeviceMetricMath.percent(value, total, null),
                        DeviceMetricMath.percent(value, total, real), 0f);
            }
        }
        for (int temperature = -200; temperature <= 1000; temperature++) {
            assertEquals(DeviceMetricMath.temperatureCelsius(temperature, null),
                    DeviceMetricMath.temperatureCelsius(temperature, real), 0f);
        }
    }

    @Test public void onlyValidMeasurementsReachPolicy() {
        CloudDeviceMetricsPolicy mustNotRun = new CloudDeviceMetricsPolicy() {
            public float cpuBusyFraction(long a, long b) {throw new AssertionError();}
            public float percent(long a, long b) {throw new AssertionError();}
            public float temperatureCelsius(int t) {throw new AssertionError();}
        };
        assertTrue(Float.isNaN(DeviceMetricMath.cpuBusyFraction(-1, 10, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.cpuBusyFraction(20, 10, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.cpuBusyFraction(0, 0, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.percent(-1, 10, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.percent(11, 10, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.percent(1, 0, mustNotRun)));
        assertTrue(Float.isNaN(DeviceMetricMath.temperatureCelsius(Integer.MIN_VALUE, mustNotRun)));
    }

    @Test public void compatiblePolicyCanAdjustRoundingWithoutChangingSample() {
        CloudDeviceMetricsPolicy alternate = new CloudDeviceMetricsPolicy() {
            public float cpuBusyFraction(long a,long b) {return Math.round(real.cpuBusyFraction(a,b)*10f)/10f;}
            public float percent(long a,long b) {return Math.round(real.percent(a,b));}
            public float temperatureCelsius(int t) {return Math.round(real.temperatureCelsius(t));}
        };
        assertEquals(0.7f,DeviceMetricMath.cpuBusyFraction(1,3,alternate),0f);
        assertEquals(33f,DeviceMetricMath.percent(1,3,alternate),0f);
        assertEquals(20f,DeviceMetricMath.temperatureCelsius(204,alternate),0f);
        assertEquals(33.333332f,DeviceMetricMath.percent(1,3,real),0.001f);
    }

    @Test public void policyFailureDoesNotInventOrDropValidFallbackSample() {
        CloudDeviceMetricsPolicy broken = new CloudDeviceMetricsPolicy() {
            public float cpuBusyFraction(long a,long b) {return 99f;}
            public float percent(long a,long b) {throw new IllegalStateException("fixture");}
            public float temperatureCelsius(int t) {return Float.POSITIVE_INFINITY;}
        };
        assertEquals(0.5f,DeviceMetricMath.cpuBusyFraction(5,10,broken),0f);
        assertEquals(50f,DeviceMetricMath.percent(5,10,broken),0f);
        assertEquals(20.4f,DeviceMetricMath.temperatureCelsius(204,broken),0.0001f);
    }
}
