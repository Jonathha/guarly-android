package com.example.ui.zayon.touch;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Strict parser for the live window-manager dump; no replayed launch events. */
public final class ForegroundTouchProof {
    private static final Pattern DISPLAY = Pattern.compile("^Display:\\s*mDisplayId=(\\d+)(?:\\s|$).*");
    private static final Pattern FOCUS = Pattern.compile("^mCurrentFocus=Window\\{[^}]*\\s(u\\d+)\\s([A-Za-z0-9_.]+)/(?:[^}]+)\\}$");

    private ForegroundTouchProof() {}

    public static boolean isFocused(String dump, String packageName, int displayId) {
        if (dump == null || packageName == null || displayId != 0) return false;
        int display = -1;
        int targetDisplays = 0;
        int focusCount = 0;
        boolean match = false;
        for (String raw : dump.split("\\r?\\n")) {
            String line = raw.trim();
            Matcher header = DISPLAY.matcher(line);
            if (header.matches()) {
                try { display = Integer.parseInt(header.group(1)); }
                catch (NumberFormatException invalid) { return false; }
                if (display == displayId) targetDisplays++;
                continue;
            }
            if (line.startsWith("mCurrentFocus=")) {
                // A second focused display is ambiguous for this physical touchscreen.
                if (display != displayId) {
                    if (!line.equals("mCurrentFocus=null")) return false;
                    continue;
                }
                focusCount++;
                Matcher focus = FOCUS.matcher(line);
                match = focus.matches() && packageName.equals(focus.group(2));
            }
        }
        return targetDisplays == 1 && focusCount == 1 && match;
    }
}
