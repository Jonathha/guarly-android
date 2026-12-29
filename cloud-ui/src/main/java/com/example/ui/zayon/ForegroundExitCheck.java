package com.example.ui.zayon;

/** Small, main-thread decision guard for the existing process-death watcher. */
final class ForegroundExitCheck {
    enum Proof { RUNNING, STOPPED, UNKNOWN }
    enum Decision { IGNORE, KEEP, STOP, RETRY, KEEP_UNKNOWN }

    private long sequence;
    private volatile long pending;

    long begin() {
        if (pending != 0L) return 0L;
        pending = ++sequence;
        return pending;
    }

    void invalidate() {
        pending = 0L;
    }

    boolean current(long token) {
        return token != 0L && pending == token;
    }

    Decision decide(long token, Proof proof, boolean retried) {
        if (!current(token)) return Decision.IGNORE;
        if (proof == Proof.STOPPED) return Decision.STOP;
        if (proof == Proof.UNKNOWN && !retried) return Decision.RETRY;
        invalidate();
        return proof == Proof.RUNNING ? Decision.KEEP : Decision.KEEP_UNKNOWN;
    }
}
