package com.example.ui.zayon;

import java.util.UUID;

/** Main-thread ownership of one asynchronous display-resolution operation. */
final class ResolutionUiState {
    enum Phase { IDLE, APPLYING, PREVIEW, KEEPING, REVERTING, RESETTING }

    private static final long PREVIEW_MS = 8000L;
    private Phase phase = Phase.IDLE;
    private long generation;
    private Object owner;
    private String previewOwner;
    private long deadline;

    long beginPreview(Object view) {
        long token = begin(view, Phase.APPLYING);
        if (token != 0L) previewOwner = UUID.randomUUID().toString();
        return token;
    }
    String previewOwner(long token) {
        return token != 0L && generation == token && phase != Phase.IDLE ? previewOwner : null;
    }
    long beginReset(Object view) { return begin(view, Phase.RESETTING); }

    private long begin(Object view, Phase next) {
        if (phase != Phase.IDLE || view == null) return 0L;
        generation++;
        if (generation == 0L) generation++;
        owner = view;
        phase = next;
        deadline = 0L;
        return generation;
    }

    boolean activatePreview(long token, long now) {
        if (!isCurrent(token, Phase.APPLYING)) return false;
        phase = Phase.PREVIEW;
        deadline = now + PREVIEW_MS;
        return true;
    }

    boolean isApplying(Object view) { return owner == view && phase == Phase.APPLYING; }
    boolean isActive() { return phase == Phase.PREVIEW; }
    boolean isBusy() { return phase != Phase.IDLE; }
    Object owner() { return owner; }

    boolean canKeep(Object view, long now) {
        return owner == view && phase == Phase.PREVIEW && now < deadline;
    }

    long beginKeep(Object view, long now) {
        if (!canKeep(view, now)) return 0L;
        phase = Phase.KEEPING;
        return generation;
    }

    long beginRevert(Object view) {
        if (owner != view || (phase != Phase.APPLYING && phase != Phase.PREVIEW)) return 0L;
        phase = Phase.REVERTING;
        return generation;
    }

    boolean revertAfterKeepFailure(long token) {
        if (!isCurrent(token, Phase.KEEPING)) return false;
        phase = Phase.REVERTING;
        return true;
    }

    boolean isCurrent(long token, Phase expected) {
        return token != 0L && generation == token && phase == expected;
    }

    boolean finish(long token, Phase expected) {
        if (!isCurrent(token, expected)) return false;
        phase = Phase.IDLE;
        owner = null;
        previewOwner = null;
        deadline = 0L;
        return true;
    }

    int secondsLeft(long now) {
        if (!isActive()) return 0;
        long remaining = deadline - now;
        return remaining <= 0L ? 0 : (int) Math.min(8L, (remaining + 999L) / 1000L);
    }

    long nextTickDelay(long now) {
        if (!isActive()) return 0L;
        long remaining = deadline - now;
        return remaining <= 0L ? 0L : (remaining - 1L) % 1000L + 1L;
    }

    static boolean matchesNaturalMetrics(int width, int height, int dpi,
                                         int realWidth, int realHeight, int realDpi, int rotation) {
        if (width <= 0 || height <= 0 || dpi <= 0 || realWidth <= 0 || realHeight <= 0 || realDpi <= 0
                || rotation < 0 || rotation > 3) return false;
        boolean swapped = rotation == 1 || rotation == 3;
        return width == (swapped ? realHeight : realWidth)
                && height == (swapped ? realWidth : realHeight) && dpi == realDpi;
    }

    static float ratio(int width, int height) {
        return (float) Math.max(width, height) / Math.max(1, Math.min(width, height));
    }

    static int previewDimension(int dimension, int other) {
        return Math.max(10, Math.round((float) dimension / Math.max(Math.max(dimension, other), 1) * 36.0f));
    }
}
