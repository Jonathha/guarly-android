package com.example.ui.zayon;

import com.example.cloud.features.RealCloudFrameRatePolicy;
import com.example.cloud.ui.CloudFrameRatePolicy;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CloudFrameRatePolicyTest {
    private static final long NOW = 10_010_000_000L;
    private static final long[] FRAMES = {9_000_000_000L,9_300_000_000L,9_600_000_000L,9_800_000_000L,10_000_000_000L};

    @Test public void realCloudPolicyMatchesExistingMeasurement() {
        Random random = new Random(1739);
        CloudFrameRatePolicy policy = new RealCloudFrameRatePolicy();
        for (int i=0; i<1000; i++) {
            long[] frames = new long[2 + random.nextInt(126)];
            frames[0] = 1_000_000_000L;
            for (int j=1; j<frames.length; j++) frames[j] = frames[j-1] + 1 + random.nextInt(60_000_000);
            long now = frames[frames.length-1] + random.nextInt(2_000_000_000);
            assertEquals(mx.measure(frames,now), mx.measureWithPolicy(frames,now,policy,() -> fail("Valid policy fell back")));
        }
    }

    @Test public void validDifferentSuffixIsActuallyUsed() {
        assertEquals(4,mx.measure(FRAMES,NOW));
        assertEquals(5,mx.measureWithPolicy(FRAMES,NOW,(f,n)->new CloudFrameRatePolicy.Result(2,5),()->fail("Unexpected fallback")));
        assertEquals(-1,mx.measureWithPolicy(FRAMES,NOW,(f,n)->CloudFrameRatePolicy.Result.unavailable(),()->fail("Unexpected fallback")));
    }

    @Test public void invalidResultOrDelegateFailureUsesOnlyMeasuredBaseline() {
        CloudFrameRatePolicy[] invalid = {
            (f,n)->null,
            (f,n)->new CloudFrameRatePolicy.Result(-1,5),
            (f,n)->new CloudFrameRatePolicy.Result(5,5),
            (f,n)->new CloudFrameRatePolicy.Result(4,5),
            (f,n)->new CloudFrameRatePolicy.Result(2,99),
            (f,n)->{throw new IllegalStateException();},
            (f,n)->{throw new UnsatisfiedLinkError();}
        };
        for (CloudFrameRatePolicy policy : invalid) {
            int[] fallback = {0};
            assertEquals(4,mx.measureWithPolicy(FRAMES,NOW,policy,()->fallback[0]++));
            assertEquals(1,fallback[0]);
        }
    }

    @Test public void delegateCannotMutateRealSample() {
        long[] sample = FRAMES.clone();
        assertEquals(5,mx.measureWithPolicy(sample,NOW,(f,n)->{
            f[2] = Long.MAX_VALUE;
            return new CloudFrameRatePolicy.Result(2,5);
        },()->fail("Unexpected fallback")));
        assertArrayEquals(FRAMES,sample);
    }

    @Test public void absentPolicyOrInvalidInputNeverInvokesFallbackOrPolicy() {
        CloudFrameRatePolicy unexpected = (f,n)->{throw new AssertionError("Policy invoked");};
        Runnable fallback = ()->fail("Fallback invoked");
        assertEquals(-1,mx.measureWithPolicy(FRAMES,NOW,null,fallback));
        for (long[] invalid : new long[][]{null,{}, {1}, {0,2}, {2,1}, {1,1}, {1,Long.MAX_VALUE}, {1,11_000_000_000L}, {1,2}}) {
            assertEquals(-1,mx.measureWithPolicy(invalid,NOW,unexpected,fallback));
        }
    }
}
