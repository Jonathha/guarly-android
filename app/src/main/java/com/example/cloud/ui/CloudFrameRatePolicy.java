package com.example.cloud.ui;

/**
 * Interpretation of actual presentation timestamps, never a display refresh
 * rate or shell request. The installed sampler verifies the returned suffix
 * and measurement against its own immutable input before exposing FPS.
 */
public interface CloudFrameRatePolicy {
    Result measure(long[] presentationTimesNs, long nowNs);

    final class Result {
        public final int firstIndex;
        public final int fps;

        public Result(int firstIndex, int fps) {
            this.firstIndex = firstIndex;
            this.fps = fps;
        }

        public static Result unavailable() { return new Result(-1, -1); }
    }
}
