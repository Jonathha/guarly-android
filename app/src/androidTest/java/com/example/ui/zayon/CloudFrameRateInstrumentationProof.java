package com.example.ui.zayon;

import com.example.cloud.ui.CloudFrameRatePolicy;

/** Exercises the real installed calculation boundary on Android with known timestamps. */
public final class CloudFrameRateInstrumentationProof {
    private CloudFrameRateInstrumentationProof() {}
    public static int evaluate(CloudFrameRatePolicy policy) {
        return mx.measureWithPolicy(
                new long[]{9_000_000_000L, 9_300_000_000L, 9_600_000_000L, 9_800_000_000L, 10_000_000_000L},
                10_010_000_000L, policy,
                () -> { throw new AssertionError("Actual cloud policy unexpectedly fell back"); });
    }
}
