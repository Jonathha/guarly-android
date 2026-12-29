package com.zayon.optimize.overlay;

import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import com.example.data.logs.AppLogStore;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

/** Host-owned window registry. A failed or retired cloud session cannot leave touch windows behind. */
final class OverlayWindowTracker implements WindowManager {
    private final WindowManager delegate;
    private final Map<View, Boolean> windows = new IdentityHashMap<>();
    private boolean closed;

    OverlayWindowTracker(WindowManager delegate) {
        this.delegate = java.util.Objects.requireNonNull(delegate);
    }

    @Override public Display getDefaultDisplay() { return delegate.getDefaultDisplay(); }

    @Override public synchronized void addView(View view, ViewGroup.LayoutParams params) {
        if (closed) throw new IllegalStateException("Overlay session closed");
        // Track the attempt before the framework call. If addView fails after
        // installing a window, closeAll can still remove that partial window.
        windows.putIfAbsent(view, false);
        delegate.addView(view, params);
        windows.put(view, true);
    }

    @Override public synchronized void updateViewLayout(View view, ViewGroup.LayoutParams params) {
        if (closed) throw new IllegalStateException("Overlay session closed");
        delegate.updateViewLayout(view, params);
    }

    @Override public synchronized void removeView(View view) {
        delegate.removeView(view);
        windows.remove(view);
    }

    @Override public synchronized void removeViewImmediate(View view) {
        delegate.removeViewImmediate(view);
        windows.remove(view);
    }

    synchronized boolean closeAll() {
        closed = true;
        for (View view : new ArrayList<>(windows.keySet())) {
            try {
                delegate.removeViewImmediate(view);
                windows.remove(view);
                continue;
            } catch (RuntimeException | LinkageError error) {
                // Do not keep touch focus if immediate removal is unavailable.
                try {
                    if (view.getLayoutParams() instanceof WindowManager.LayoutParams) {
                        WindowManager.LayoutParams params = (WindowManager.LayoutParams) view.getLayoutParams();
                        params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                        delegate.updateViewLayout(view, params);
                    }
                } catch (RuntimeException | LinkageError ignored) {}
                try { view.setVisibility(View.GONE); }
                catch (RuntimeException | LinkageError ignored) {}
                try {
                    delegate.removeView(view);
                    windows.remove(view);
                } catch (RuntimeException | LinkageError second) {
                    if (Boolean.FALSE.equals(windows.get(view)) &&
                            !view.isAttachedToWindow() && view.getParent() == null) {
                        windows.remove(view); // addView failed and no attachment is known
                    } else {
                        AppLogStore.error("overlay", "OverlayService: restauração de janela pendente", second);
                    }
                }
            }
        }
        return windows.isEmpty();
    }
}
