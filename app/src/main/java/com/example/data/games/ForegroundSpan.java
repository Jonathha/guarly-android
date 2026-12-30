package com.example.data.games;

import java.util.HashSet;
import java.util.Set;

/** Tracks only the chosen application's resumed activities, not other app identities. */
final class ForegroundSpan {
    private final Set<String> activities = new HashSet<>();
    private boolean seen;
    private boolean left;

    boolean seen() { return seen; }
    boolean active() { return !left && !activities.isEmpty(); }
    boolean left() { return left; }

    void targetResumed(String activity) {
        if (!left) {
            seen = true;
            activities.add(activity != null ? activity : "");
        }
    }

    void targetPaused(String activity) {
        if (activity == null) activities.clear();
        else if (!activities.remove(activity) && activities.contains("")) activities.clear();
    }

    void otherResumed() {
        if (seen) {
            activities.clear();
            left = true;
        }
    }
}
