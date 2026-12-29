package com.example.cloud.features;

import com.example.cloud.ui.CloudFrameRatePolicy;

/** The existing FPS interpretation, now belonging to the protected revision.
 * Source selection, permissions, sample provenance and arithmetic validation
 * remain installed in the collector. */
public final class RealCloudFrameRatePolicy implements CloudFrameRatePolicy {
    private static final long FRAME_WINDOW_NS = 1_000_000_000L;
    private static final long MAX_FRAME_AGE_NS = 1_500_000_000L;
    private static final long MIN_SAMPLE_SPAN_NS = 200_000_000L;

    @Override public Result measure(long[] frames, long nowNs) {
        if (frames == null || frames.length < 2) return Result.unavailable();
        long newest = frames[frames.length - 1];
        if (newest <= 0 || newest > nowNs || nowNs - newest > MAX_FRAME_AGE_NS) return Result.unavailable();
        long cutoff = newest - FRAME_WINDOW_NS;
        int first = 0;
        while (first < frames.length && frames[first] < cutoff) first++;
        int count = frames.length - first;
        if (count < 2) return Result.unavailable();
        long span = newest - frames[first];
        if (span < MIN_SAMPLE_SPAN_NS) return Result.unavailable();
        int fps = (int) Math.round((count - 1) * 1_000_000_000.0 / span);
        return fps > 0 ? new Result(first, fps) : Result.unavailable();
    }
}
