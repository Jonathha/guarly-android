package com.example.ui.zayon;

import java.util.function.BooleanSupplier;

/** Prevent delayed disposal callbacks from closing a newer window. */
final class OverlayCloseAction {
    private OverlayCloseAction() {}

    static Runnable forOwner(BooleanSupplier stillOwnsWindow, Runnable dispose) {
        return () -> {
            if (stillOwnsWindow.getAsBoolean()) dispose.run();
        };
    }

    static void finishSave(boolean saved, boolean attached, BooleanSupplier scheduleClose,
                           Runnable close, Runnable unlock) {
        if (!saved) {
            unlock.run();
        } else if (!attached || !scheduleClose.getAsBoolean()) {
            close.run();
        }
    }
}
