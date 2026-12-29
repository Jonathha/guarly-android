package com.example.ui.zayon;

import android.content.Context;
import android.os.SystemClock;
import com.example.data.logs.AppLogStore;
import com.example.cloud.ui.CloudFrameRatePolicy;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.license.GameSpaceSession;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Game FPS measured from actual presentation timestamps of the selected Android
 * surface. The display's refresh period and global compositor counters are not
 * samples of the game's frame rate.
 *
 * SurfaceFlinger --latency reports display period followed by rows
 * (desiredPresentTime, actualPresentTime, frameReadyTime), in monotonic ns.
 * Both existing consumers invoke e() from their dedicated worker.
 */
public final class mx {
    public static final long DISCOVERY_INTERVAL_MS = 10_000L;
    private static final long FRAME_WINDOW_NS = 1_000_000_000L;
    private static final long MAX_FRAME_AGE_NS = 1_500_000_000L;
    private static final long MIN_SAMPLE_SPAN_NS = 200_000_000L;
    private static final int MAX_CANDIDATES = 4;
    private static final String REQUESTED_LAYER = "RequestedLayerState{";
    private static final String[] METADATA = {
            " parentId=", " relativeParentId=", " mirrorId=", " !handle",
            " z=", " layerStack=", " parent="
    };

    public final PrivilegeManager privilege;
    public volatile String requestedTarget;
    public String target;
    public final ArrayDeque<String> candidates = new ArrayDeque<>();
    public String layer;
    public long nextDiscoveryAt;
    public int missingLayerDiscoveries;
    public long lastPresented;
    public int missedSamples;
    private String lastStatus;
    private boolean policyFallbackReported;

    public mx(Context context, String target) {
        this.privilege = PrivilegeManager.e(context);
        this.target = target;
        this.requestedTarget = target;
    }

    /** Update the selected game without blocking the UI on an in-flight shell query. */
    public boolean setTarget(String target) {
        if (Objects.equals(requestedTarget, target)) return false;
        requestedTarget = target;
        return true;
    }

    // Exact package token, never a substring of another package.
    static boolean belongsToGame(String layer, String target) {
        if (target == null || !target.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")) return false;
        Pattern token = Pattern.compile("(?<![A-Za-z0-9_.])" + Pattern.quote(target)
                + "(?![A-Za-z0-9_.])");
        return token.matcher(layer).find();
    }

    static String layerName(String line) {
        String name = line.trim();
        if (name.startsWith(REQUESTED_LAYER)) {
            if (!name.endsWith("}") || name.contains(" !handle")) return null;
            name = name.substring(REQUESTED_LAYER.length(), name.length() - 1);
            int end = name.length();
            for (String field : METADATA) {
                int at = name.indexOf(field);
                if (at >= 0) end = Math.min(end, at);
            }
            name = name.substring(0, end).trim();
        }
        if (name.isEmpty() || name.length() > 512) return null;
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) return null;
        }
        return name;
    }

    // A native game usually renders into a SurfaceView/BLAST buffer. Only
    // fall back to its actual activity surface (e.g. a TextureView game), not
    // background, task snapshots, wallpaper, or compositor-wide layers.
    static int layerPriority(String name, String target) {
        if (!belongsToGame(name, target)) return -1;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("surfaceview")) {
            return lower.contains("(blast)") || lower.contains(" blast") ? 0 : 1;
        }
        if (name.startsWith(target + "/")) return 2;
        return -1;
    }

    public static ArrayList<String> candidateLayers(String output, String target) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        if (output != null) {
            for (String line : output.split("\\r?\\n")) {
                String name = layerName(line);
                if (name != null && layerPriority(name, target) >= 0) unique.add(name);
            }
        }
        ArrayList<String> result = new ArrayList<>(unique);
        result.sort(Comparator.comparingInt(name -> layerPriority(name, target)));
        if (result.size() > MAX_CANDIDATES) {
            return new ArrayList<>(result.subList(0, MAX_CANDIDATES));
        }
        return result;
    }

    public static String quoteLayer(String value) {
        // POSIX shell literal, including quotes in a layer name.
        return "'" + value.replace("'", "'\\''") + "'";
    }

    public static long[] actualPresentTimes(String output) {
        if (output == null) return new long[0];
        String[] lines = output.trim().split("\\r?\\n");
        if (lines.length < 2 || !lines[0].trim().matches("[0-9]+")) return new long[0];
        TreeSet<Long> unique = new TreeSet<>();
        for (int i = 1; i < lines.length; i++) {
            String[] row = lines[i].trim().split("\\s+");
            if (row.length != 3) continue;
            try {
                long desired = Long.parseLong(row[0]);
                long present = Long.parseLong(row[1]);
                long ready = Long.parseLong(row[2]);
                if (desired > 0 && present > 0 && present != Long.MAX_VALUE && ready >= 0) {
                    unique.add(present);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        long[] result = new long[unique.size()];
        int i = 0;
        for (long present : unique) result[i++] = present;
        return result;
    }

    static int measure(long[] frames, long nowNs) {
        if (frames == null || frames.length < 2) return -1;
        long newest = frames[frames.length - 1];
        if (newest <= 0 || newest > nowNs || nowNs - newest > MAX_FRAME_AGE_NS) return -1;
        long cutoff = newest - FRAME_WINDOW_NS;
        int first = 0;
        while (first < frames.length && frames[first] < cutoff) first++;
        int count = frames.length - first;
        if (count < 2) return -1;
        long span = newest - frames[first];
        if (span < MIN_SAMPLE_SPAN_NS) return -1;
        int fps = (int) Math.round((count - 1) * 1_000_000_000.0 / span);
        return fps > 0 ? fps : -1;
    }

    /**
     * Only a real, ordered and fresh series is eligible for interpretation.
     * The cloud policy may choose a valid suffix; the installed collector
     * checks the estimate against that same suffix rather than recomputing
     * the baseline one-second choice on every normal sample.
     */
    public static int measureWithPolicy(long[] frames, long nowNs, CloudFrameRatePolicy policy,
                                 Runnable onFallback) {
        if (policy == null || frames == null || frames.length < 2) return -1;
        long newest = frames[frames.length - 1];
        if (newest <= 0 || newest == Long.MAX_VALUE || newest > nowNs
                || nowNs - newest > MAX_FRAME_AGE_NS) return -1;
        long previous = 0;
        for (long present : frames) {
            if (present <= previous) return -1;
            previous = present;
        }
        // Keep the collector's original series private even if the module
        // accidentally modifies its copy of the array.
        try {
            CloudFrameRatePolicy.Result estimate = policy.measure(frames.clone(), nowNs);
            if (estimate != null) {
                if (estimate.firstIndex == -1 && estimate.fps == -1) return -1;
                int first = estimate.firstIndex;
                if (first >= 0 && first < frames.length - 1 && estimate.fps > 0) {
                    long span = newest - frames[first];
                    if (span >= MIN_SAMPLE_SPAN_NS) {
                        long measured = Math.round((frames.length - first - 1) * 1_000_000_000.0 / span);
                        if (measured == estimate.fps) return estimate.fps;
                    }
                }
            }
        } catch (RuntimeException | LinkageError invalidPolicy) {
            // A failed optional calculation must not turn valid samples into
            // invented FPS or interrupt the rest of the telemetry.
        }
        if (onFallback != null) onFallback.run();
        return measure(frames, nowNs);
    }

    public void reportPolicyFallback() {
        if (!policyFallbackReported) {
            policyFallbackReported = true;
            AppLogStore.warn("fps", "Interpretação Nuvem indisponível; usando medição local dos quadros confirmados");
        }
    }

    public void report(String status) {
        if (!status.equals(lastStatus)) {
            lastStatus = status;
            if ("quadros apresentados do jogo confirmados".equals(status)) {
                AppLogStore.milestone("fps", "Quadros apresentados do jogo confirmados");
            } else if ("sem quadros novos suficientes para medir".equals(status) ||
                    "indisponível sem jogo selecionado".equals(status)) {
                // No new frames is ordinary on a paused game. Do not fill logs.
                AppLogStore.info("fps", status);
            } else {
                AppLogStore.warn("fps", status);
            }
        }
    }

    /** A successfully listed but not yet present game layer is common during loading.
     * Bound retries while letting a newly created layer appear before the ordinary 10s cooldown. */
    public static long missingLayerRetryMs(int consecutive) {
        if (consecutive <= 1) return 1200L;
        if (consecutive == 2) return 2400L;
        if (consecutive == 3) return 4800L;
        return DISCOVERY_INTERVAL_MS;
    }

    public void clearLayer() {
        layer = null;
        lastPresented = 0;
        missedSamples = 0;
    }

    public void miss(String status) {
        report(status);
        if (++missedSamples >= 2) clearLayer();
    }

    /**
     * Use the already granted ShellBackend via PrivilegeManager. No shell
     * access is requested here; the operation is read-only and dumpsys has
     * a 2-second service timeout. Discovery is limited and cached.
     */
    public boolean frameAccess(long revision, String selected) {
        return GameSpaceSession.activityAccess(revision) ||
                GameSpaceSession.continuationAccessForGame(revision, selected);
    }

    public CloudFrameRatePolicy currentPolicy() { return CloudUiRuntime.frameRatePolicyOrNull(); }

    public synchronized int e() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? -1 : effects.sampleFps(this);
    }
}
