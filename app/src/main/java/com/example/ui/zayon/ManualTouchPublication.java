package com.example.ui.zayon;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/** Serializes the final local publication with UI generation changes.
 * The caller performs blocking backend work before entering this lock. */
final class ManualTouchPublication {
    private ManualTouchPublication() {}

    static boolean ifCurrent(AtomicLong generation, long expected,
                             BooleanSupplier allowed, Runnable publish) {
        synchronized (generation) {
            if (generation.get() != expected || !allowed.getAsBoolean()) return false;
            publish.run();
            return true;
        }
    }
}
