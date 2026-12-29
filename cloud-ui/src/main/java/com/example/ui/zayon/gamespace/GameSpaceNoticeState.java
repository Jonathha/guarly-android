package com.example.ui.zayon.gamespace;

/** Main-thread owner of the single Game Space message slot. */
final class GameSpaceNoticeState {
    static final String PROGRESS_TEXT = "Confirmando...";
    enum Mode { HIDDEN, GENERAL, PROGRESS, ISSUE }

    private Mode mode = Mode.HIDDEN;
    private long generation;

    long progress() {
        if (mode == Mode.PROGRESS) return 0L;
        return show(Mode.PROGRESS);
    }

    long issue() { return show(Mode.ISSUE); }

    long general() {
        // Do not overwrite a launch in progress or its actionable terminal error.
        if (mode == Mode.PROGRESS || mode == Mode.ISSUE) return 0L;
        return show(Mode.GENERAL);
    }

    long clearProgress() { return mode == Mode.PROGRESS ? show(Mode.HIDDEN) : 0L; }

    long expire(long token) {
        if (!current(token) || mode == Mode.PROGRESS || mode == Mode.HIDDEN) return 0L;
        return show(Mode.HIDDEN);
    }

    long clearAll() { return show(Mode.HIDDEN); }
    boolean isProgress() { return mode == Mode.PROGRESS; }
    boolean current(long token) { return token != 0L && generation == token; }
    long token() { return generation; }

    private long show(Mode next) {
        mode = next;
        generation++;
        if (generation == 0L) generation++;
        return generation;
    }
}
