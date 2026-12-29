package com.example.ui.zayon;

/** Pure rules for existing sensitivity editor interactions, not motor capability. */
final class SensitivityUiState {
    private SensitivityUiState() {}

    static boolean allowed(boolean shell, int action) {
        return shell || action == 1 || action == 14 || action == 15;
    }

    // Ordinary and temporary permission results keep their existing freshness
    // window. A confirmed terminal denial does not need another tap query.
    static boolean requestAccessSnapshot(boolean terminal, boolean force, boolean changedSignal) {
        return !terminal || force || changedSignal;
    }

    static boolean warningOpensActivation(boolean terminal) {
        return !terminal;
    }

    static float slider(float position, float width, float previous) {
        if (!Float.isFinite(position) || !Float.isFinite(width) || width <= 0f) return previous;
        return clamp(1f + Math.max(0f, Math.min(1f, position / width)) * 4f, previous);
    }

    static float clamp(float value, float previous) {
        if (!Float.isFinite(value)) return previous;
        return Math.max(1f, Math.min(5f, Math.round(value * 100f) / 100f));
    }

    static int zoneAt(float offset, int count) {
        if (!Float.isFinite(offset) || count <= 0) return -1;
        float width = (256f - (count - 1) * 6f) / count;
        for (int index = 0; index < count; index++) {
            float left = (width + 6f) * index;
            if (offset >= left && offset <= left + width) return index;
        }
        return -1;
    }

    static boolean ownsSaveClose(Object currentPanel, Object expectedPanel,
                                 Object currentEditor, Object expectedEditor,
                                 int mode, boolean pending, boolean destroyed) {
        return pending && !destroyed && mode == 2 && currentPanel == expectedPanel
                && currentEditor == expectedEditor;
    }

    static boolean persist(Runnable persist, java.util.function.Consumer<Throwable> failure) {
        try {
            persist.run();
            return true;
        } catch (RuntimeException | LinkageError error) {
            failure.accept(error);
            return false;
        }
    }
    enum Access { UNKNOWN, AVAILABLE, DENIED, QUERY_FAILED }

    /** Main-thread state of at most one background access query per editor. */
    static final class AccessRefresh {
        private static final long FRESH_MS = 500L;
        private long generation;
        private long lastCompleted = -1L;
        private boolean pending;
        private boolean dirty;
        private Access access = Access.UNKNOWN;
        private int retries;

        Access access() { return access; }
        boolean controlsAvailable(boolean terminal) { return access == Access.AVAILABLE && !terminal; }
        boolean terminalNotice(boolean terminal) { return access == Access.AVAILABLE && terminal; }
        boolean warningActionAvailable(boolean terminal) { return access == Access.DENIED || terminalNotice(terminal); }

        void invalidateAccess() {
            access = Access.UNKNOWN;
            lastCompleted = -1L;
            retries = 0;
            if (pending) dirty = true;
        }

        void publish(Boolean available) {
            access = available == null ? Access.QUERY_FAILED : available ? Access.AVAILABLE : Access.DENIED;
            if (available != null) retries = 0;
        }

        long retryDelay() {
            return retries < 3 ? 200L << retries++ : -1L;
        }

        long begin(long now, boolean force, boolean changedSignal) {
            if (pending) {
                if (changedSignal) dirty = true;
                return 0L;
            }
            if (!force && lastCompleted >= 0L && now - lastCompleted < FRESH_MS) return 0L;
            pending = true;
            return ++generation;
        }

        boolean finish(long token, long now) {
            if (!pending || token != generation) return false;
            pending = false;
            lastCompleted = now;
            return true;
        }

        boolean consumeDirty() {
            boolean result = dirty;
            dirty = false;
            return result;
        }

        void rejected(long token) {
            if (pending && token == generation) {
                pending = false;
                lastCompleted = -1L;
                dirty = false;
            }
        }

        void detach() {
            generation++;
            pending = false;
            dirty = false;
            lastCompleted = -1L;
            access = Access.UNKNOWN;
            retries = 0;
        }
    }
}
