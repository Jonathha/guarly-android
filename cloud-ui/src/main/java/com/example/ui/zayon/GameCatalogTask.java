package com.example.ui.zayon;

import com.example.ui.zayon.gamespace.GameEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class GameCatalogTask implements Runnable {
    public final int h;
    public final GameCatalogCache i;

    public GameCatalogTask(GameCatalogCache cache, int mode) {
        this.h = mode;
        this.i = cache;
    }

    @Override public void run() {
        final boolean refresh = h == 0;
        load(i::loadCatalog,
                values -> i.c.post(() -> i.catalogLoaded(refresh, values)),
                failure -> i.c.post(() -> i.catalogFailed(refresh, failure)));
    }

    /** Deliver exactly one outcome. An exception is not an observed empty catalog. */
    static <T> void load(Supplier<T> read, Consumer<T> success, Consumer<Throwable> failure) {
        final T values;
        try {
            values = java.util.Objects.requireNonNull(read.get(), "Catalog unavailable");
        } catch (RuntimeException | LinkageError error) {
            failure.accept(error);
            return;
        }
        success.accept(values);
    }

    /** Main-thread initial-load waiters, released before invoking callbacks. */
    static final class LoadCycle {
        private boolean inFlight;
        private final ArrayList<Runnable> success = new ArrayList<>();
        private final ArrayList<Runnable> failure = new ArrayList<>();

        boolean join(Runnable onSuccess, Runnable onFailure) {
            success.add(onSuccess);
            failure.add(onFailure);
            if (inFlight) return false;
            inFlight = true;
            return true;
        }

        void finish(boolean loaded, Consumer<Throwable> callbackFailure) {
            List<Runnable> callbacks = new ArrayList<>(loaded ? success : failure);
            success.clear();
            failure.clear();
            inFlight = false;
            notifyCallbacks(callbacks, callbackFailure);
        }
    }

    static void notifyCallbacks(List<Runnable> callbacks, Consumer<Throwable> callbackFailure) {
        for (Runnable callback : callbacks) {
            try { callback.run(); }
            catch (RuntimeException | LinkageError error) { callbackFailure.accept(error); }
        }
    }
}
