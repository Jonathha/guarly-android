package com.example.ui.zayon.touch;

import android.content.Context;
import com.example.ui.zayon.PrivilegeManager;

/**
 * Compatibility contract for the retired external input mechanism.
 * It never observes, opens, intercepts or generates input.
 */
public final class ManualTouchGate implements AutoCloseable {
    public interface StateListener { void changed(String state); }

    public ManualTouchGate(Context context, PrivilegeManager ignored, String packageName,
                           StateListener listener) {}

    public void update(boolean enabled, float x, float y, int rotation, int zone,
                       float focusX, float focusY, float radiusX, float radiusY, boolean acceleration) {}
    public boolean unsupportedDevice() { return true; }
    public void refreshTerminalAuthorization() {}
    public boolean isQuiescent() { return true; }
    public boolean isActive() { return false; }
    public String state() { return "UNAVAILABLE"; }
    @Override public void close() {}
}
