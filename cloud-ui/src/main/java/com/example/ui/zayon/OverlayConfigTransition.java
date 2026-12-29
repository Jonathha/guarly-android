package com.example.ui.zayon;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Keep the old window until the replacement has actually been attached. */
final class OverlayConfigTransition {
    private OverlayConfigTransition() {}

    static <T> boolean open(Supplier<T> create, Consumer<T> attach,
                            Consumer<T> commit, Consumer<Throwable> failed) {
        final T replacement;
        try {
            replacement = create.get();
            attach.accept(replacement);
        } catch (RuntimeException | LinkageError error) {
            failed.accept(error);
            return false;
        }
        commit.accept(replacement);
        return true;
    }

    static boolean owns(Object current, Object finishing, boolean destroyed) {
        return !destroyed && current != null && current == finishing;
    }

    static boolean hiddenTooLong(boolean visible, long now, long hiddenAt) {
        return !visible && hiddenAt > 0 && now - hiddenAt > 480000L;
    }
}
