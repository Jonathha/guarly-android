package com.example.ui.zayon.touch;

import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;

import com.example.license.GameSpaceSession;
import com.example.ui.zayon.PrivilegeManager;
import com.example.ui.zayon.iu;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Takes live foreground evidence independently of the app's replayable event watcher.
 * All shell work is off the UI thread. The controller's heartbeat only reads this
 * short-lived proof and the live license/display/lock state; shell delays cannot hold a lease open.
 */
public final class ManualTouchGate implements AutoCloseable {
    private static final long PROOF_MAX_MS = 750;
    private static final long POLL_INTERVAL_MS = 300;
    private final Context context;
    private final PrivilegeManager shell;
    private final String packageName;
    private final DisplayManager displays;
    private final KeyguardManager keyguard;
    private final PowerManager power;
    private final ManualTouchController controller;
    private final ScheduledExecutorService poller;
    private final StateListener listener;
    private static final class Request {
        final int rotation, zone;
        final float x, y, focusX, focusY, radiusX, radiusY;
        final boolean acceleration;
        Request(float x, float y, int rotation, int zone, float focusX, float focusY,
                float radiusX, float radiusY, boolean acceleration) {
            this.x = x; this.y = y; this.rotation = rotation; this.zone = zone;
            this.focusX = focusX; this.focusY = focusY; this.radiusX = radiusX;
            this.radiusY = radiusY; this.acceleration = acceleration;
        }
        boolean same(Request other) {
            return other != null && rotation == other.rotation && zone == other.zone
                && x == other.x && y == other.y && focusX == other.focusX
                && focusY == other.focusY && radiusX == other.radiusX && radiusY == other.radiusY
                && acceleration == other.acceleration;
        }
    }
    public interface StateListener { void changed(String state); }
    private volatile Request request;
    private volatile boolean closed;
    // Elapsed realtime at START of the successful observation, not its delivery.
    private volatile long provedAt = -1;
    private volatile Request proofRequest;
    private String lastReported = "IDLE";

    public ManualTouchGate(Context context, PrivilegeManager shell, String packageName,
                           StateListener listener) {
        this.context = context.getApplicationContext();
        this.shell = shell;
        this.packageName = packageName;
        this.displays = this.context.getSystemService(DisplayManager.class);
        this.keyguard = this.context.getSystemService(KeyguardManager.class);
        this.power = this.context.getSystemService(PowerManager.class);
        this.listener = listener;
        this.controller = new ManualTouchController(this.context, this::allowedNow);
        this.poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "guarly-touch-focus");
            t.setDaemon(true);
            return t;
        });
        this.poller.execute(this::pollAndReschedule);
    }

    public synchronized void update(boolean enabled, float x, float y, int rotation, int zone,
                                    float focusX, float focusY, float radiusX, float radiusY, boolean acceleration) {
        if (closed) return;
        Request next = enabled ? new Request(x, y, rotation, zone, focusX, focusY, radiusX, radiusY, acceleration) : null;
        if (next != null && next.same(request) || next == null && request == null) return;
        request = next;
        invalidateProof();
        controller.update(packageName, false, 1f, 1f, 0, 0, 1);
    }

    private void invalidateProof() {
        proofRequest = null;
        provedAt = -1;
    }

    private boolean liveDeviceState(int rotation) {
        try {
            if (!GameSpaceSession.confirmed() || power == null || !power.isInteractive()
                    || keyguard == null || keyguard.isKeyguardLocked() || displays == null) return false;
            Display display = displays.getDisplay(Display.DEFAULT_DISPLAY);
            return display != null && display.getState() == Display.STATE_ON && display.getRotation() == rotation;
        } catch (RuntimeException | LinkageError error) {
            return false;
        }
    }

    private boolean allowedNow(String pkg, int displayId, int rotation) {
        Request snapshot = request;
        return !closed && packageName != null && packageName.equals(pkg) && displayId == 0
                && snapshot != null && snapshot.rotation == rotation && freshProof(snapshot)
                && liveDeviceState(rotation)
                // System-service calls may block while the proof expires or the request changes.
                && freshProof(snapshot);
    }

    private boolean freshProof(Request snapshot) {
        long stamp = provedAt;
        return !closed && request == snapshot && proofRequest == snapshot
                && freshAge(stamp, SystemClock.elapsedRealtime());
    }

    static boolean freshAge(long stamp, long now) {
        long age = now - stamp;
        return stamp >= 0 && age >= 0 && age <= PROOF_MAX_MS;
    }

    static long nextPollDelay(long start, long end) {
        return Math.max(0, POLL_INTERVAL_MS - (end - start));
    }

    private void pollAndReschedule() {
        long started = SystemClock.elapsedRealtime();
        try {
            poll();
        } finally {
            // Measure the cadence from the actual start, without accumulating
            // catch-up tasks after slow shell calls. Proof expiry stays independent.
            long delay = nextPollDelay(started, SystemClock.elapsedRealtime());
            synchronized (this) {
                if (!closed) poller.schedule(this::pollAndReschedule, delay, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void poll() {
        Request snapshot = request;
        try {
            if (closed) return;
            String terminal = controller.terminalState();
            if (terminal != null) {
                // Keep the user informed even while the editor pauses the
                // engine. Do not ask the shell to prove foreground again.
                synchronized (this) {
                    if (closed || request != snapshot) return;
                    invalidateProof();
                    String current = controller.terminalState();
                    if (current == null) { controller.refresh(); return; }
                    if (!current.equals(lastReported)) controller.refresh();
                    reportState(current);
                }
                return;
            }
            if (snapshot == null) {
                synchronized (this) {
                    if (!closed && request == null) reportState("IDLE");
                }
                return;
            }
            // A paused cloud lease is not a device verdict. Check the in-memory
            // signed generation before spending a foreground query or binding.
            if (!liveDeviceState(snapshot.rotation) || !ManualTouchSession.moduleReady()) {
                publishProof(snapshot, false, -1);
                return;
            }
            long started = SystemClock.elapsedRealtime();
            iu result = shell.l("dumpsys -t 1 window displays");
            boolean match = result != null && result.a()
                && freshAge(started, SystemClock.elapsedRealtime())
                && ForegroundTouchProof.isFocused(result.a, packageName, 0)
                && liveDeviceState(snapshot.rotation)
                && freshAge(started, SystemClock.elapsedRealtime());
            publishProof(snapshot, match, started);
        } catch (RuntimeException | LinkageError error) {
            publishProof(snapshot, false, -1);
        }
    }

    private synchronized void publishProof(Request snapshot, boolean valid, long stamp) {
        if (closed || request != snapshot) return; // discarded on pause, profile or rotation change
        if (valid) {
            provedAt = stamp;
            proofRequest = snapshot;
            controller.update(packageName, true, snapshot.x, snapshot.y, 0, snapshot.rotation, snapshot.zone,
                snapshot.focusX, snapshot.focusY, snapshot.radiusX, snapshot.radiusY, snapshot.acceleration);
        } else {
            invalidateProof();
            controller.refresh();
        }
        String terminal = controller.terminalState();
        String state = terminal != null ? terminal
                : snapshot == null ? "IDLE" : valid ? controller.state() : "WAITING_FOR_GAME";
        reportState(state);
    }

    private void reportState(String state) {
        if (!state.equals(lastReported)) {
            lastReported = state;
            listener.changed(state);
        }
    }

    public boolean unsupportedDevice() { return !closed && controller.unsupportedDevice(); }
    public void refreshTerminalAuthorization() { if (!closed) controller.refreshTerminalAuthorization(); }

    public boolean isQuiescent() {
        return controller.isQuiescent();
    }

    /** The overlay badge is a presentation read, never a grant/guard.
     * A fresh worker observation (same request, at most 750ms old) and a
     * current native acknowledgement are both needed. No IPC per frame. */
    public boolean isActive() {
        Request snapshot = request;
        return snapshot != null && freshProof(snapshot)
                && controller.presentationActive() && freshProof(snapshot);
    }

    public String state() {
        Request snapshot = request;
        if (closed) return "CLOSED";
        String terminal = controller.terminalState();
        if (terminal != null) return terminal;
        if (snapshot == null) return "IDLE";
        if (!allowedNow(packageName, 0, snapshot.rotation)) return "WAITING_FOR_GAME";
        return controller.state();
    }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        request = null;
        invalidateProof();
        try { controller.close(); }
        finally { poller.shutdownNow(); }
    }
}
