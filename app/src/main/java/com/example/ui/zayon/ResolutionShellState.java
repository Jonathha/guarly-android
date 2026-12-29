package com.example.ui.zayon;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Observable default-display size and density as reported by Android's window manager. */
public final class ResolutionShellState {
    static final String QUERY = "wm size && wm density";
    private static final Pattern SIZE = Pattern.compile("^(Physical|Override) size:\\s*(\\d+)x(\\d+)$");
    private static final Pattern DENSITY = Pattern.compile("^(Physical|Override) density:\\s*(\\d+)$");

    final int physicalWidth, physicalHeight, physicalDensity;
    final int width, height, density;
    final boolean sizeOverride, densityOverride;

    private ResolutionShellState(int pw, int ph, int pd, int w, int h, int d) {
        if (pw <= 0 || ph <= 0 || pd <= 0 || w <= 0 || h <= 0 || d <= 0)
            throw new IllegalArgumentException("Invalid display metrics");
        physicalWidth = pw; physicalHeight = ph; physicalDensity = pd;
        width = w; height = h; density = d;
        // Android only reports an override when it differs from the physical value.
        sizeOverride = w != pw || h != ph;
        densityOverride = d != pd;
    }

    static ResolutionShellState parse(String output) {
        if (output == null) return null;
        int[] physical = null, override = null;
        Integer physicalDpi = null, overrideDpi = null;
        try {
            for (String raw : output.split("\\r?\\n")) {
                String line = raw.trim();
                if (line.isEmpty()) continue;
                Matcher size = SIZE.matcher(line);
                Matcher dpi = DENSITY.matcher(line);
                if (size.matches()) {
                    int[] value = {Integer.parseInt(size.group(2)), Integer.parseInt(size.group(3))};
                    if (value[0] <= 0 || value[1] <= 0) return null;
                    if ("Physical".equals(size.group(1))) {
                        if (physical != null) return null;
                        physical = value;
                    } else {
                        if (override != null) return null;
                        override = value;
                    }
                } else if (dpi.matches()) {
                    int value = Integer.parseInt(dpi.group(2));
                    if (value <= 0) return null;
                    if ("Physical".equals(dpi.group(1))) {
                        if (physicalDpi != null) return null;
                        physicalDpi = value;
                    } else {
                        if (overrideDpi != null) return null;
                        overrideDpi = value;
                    }
                } else {
                    // Unknown/partial output (including shell errors) cannot prove display state.
                    return null;
                }
            }
            if (physical == null || physicalDpi == null) return null;
            if (override == null) override = physical;
            return new ResolutionShellState(physical[0], physical[1], physicalDpi,
                    override[0], override[1], overrideDpi == null ? physicalDpi : overrideDpi);
        } catch (IllegalArgumentException failure) {
            return null;
        }
    }

    public ResolutionShellState target(int w, int h, int d) {
        return new ResolutionShellState(physicalWidth, physicalHeight, physicalDensity, w, h, d);
    }

    // Reset an unforced field rather than inventing a persistent override.
    String command() {
        return "wm size " + (sizeOverride ? width + "x" + height : "reset")
                + " && wm density " + (densityOverride ? Integer.toString(density) : "reset");
    }

    /** Recover both independently even if restoring the first field fails. */
    String restoreCommand() {
        return "wm size " + (sizeOverride ? width + "x" + height : "reset")
                + "; rs=$?; wm density " + (densityOverride ? Integer.toString(density) : "reset")
                + "; rd=$?; [ \"$rs\" -eq 0 ] && [ \"$rd\" -eq 0 ]";
    }

    public boolean matches(ResolutionShellState expected) {
        return samePhysical(expected) && width == expected.width && height == expected.height && density == expected.density;
    }

    public boolean samePhysical(ResolutionShellState expected) {
        return expected != null && physicalWidth == expected.physicalWidth
                && physicalHeight == expected.physicalHeight && physicalDensity == expected.physicalDensity;
    }

    boolean matchesMetrics(int w, int h, int d) {
        return width == w && height == h && density == d;
    }

    int[] metrics() { return new int[]{width, height, density}; }

    String encode() {
        return physicalWidth + "," + physicalHeight + "," + physicalDensity + "," + width + "," + height + "," + density;
    }

    static ResolutionShellState decode(String value) {
        if (value == null) return null;
        try {
            String[] parts = value.split(",", -1);
            if (parts.length != 6) return null;
            int[] data = new int[6];
            for (int i = 0; i < data.length; i++) data[i] = Integer.parseInt(parts[i]);
            return new ResolutionShellState(data[0], data[1], data[2], data[3], data[4], data[5]);
        } catch (IllegalArgumentException failure) {
            return null;
        }
    }

    /** Shell-side comparison used only by the uninstallation fallback. A mismatch means no write. */
    String guardMatch() {
        String expectedSize = "Physical size: " + physicalWidth + "x" + physicalHeight;
        if (sizeOverride) expectedSize += "\\nOverride size: " + width + "x" + height;
        String expectedDensity = "Physical density: " + physicalDensity;
        if (densityOverride) expectedDensity += "\\nOverride density: " + density;
        String normalize = "tr -d '\\r' | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' "
                + "-e 's/:[[:space:]]*/: /' -e '/^$/d' | sort";
        String sizeCheck = "[ \"$NS\" = \"$(printf '%b' '" + expectedSize + "' | sort)\" ]";
        if (!sizeOverride) sizeCheck = "{ " + sizeCheck + " || [ \"$NS\" = \"$(printf '%b' '"
                + expectedSize + "\\nOverride size: " + physicalWidth + "x" + physicalHeight + "' | sort)\" ]; }";
        String dpiCheck = "[ \"$ND\" = \"$(printf '%b' '" + expectedDensity + "' | sort)\" ]";
        if (!densityOverride) dpiCheck = "{ " + dpiCheck + " || [ \"$ND\" = \"$(printf '%b' '"
                + expectedDensity + "\\nOverride density: " + physicalDensity + "' | sort)\" ]; }";
        return "S=$(wm size) && D=$(wm density) && "
                + "NS=$(printf '%s' \"$S\" | " + normalize + ") && ND=$(printf '%s' \"$D\" | " + normalize + ") && "
                + sizeCheck + " && " + dpiCheck;
    }
}
