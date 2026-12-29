package com.example.ui.zayon.touch;

import java.util.regex.Pattern;

/** Negative capability only. A cache hit must never grant input access.
 * A denial is definitive for the current shell authority/topology, not all
 * Android devices or even all future configurations of this phone. */
final class TouchTerminalFailureCache {
    private static final Pattern DENIED = Pattern.compile(
        "evdev-metadata-unavailable:proc-input-denied;event[0-9]{1,5};native=open:errno=(?:1|13);"
        + "sysfs=(?:name|id/vendor|id/product):(?:open|read):errno=(?:1|13);uinput=dev=[^;]+(?:;input-dev=[^;]+)?");
    private long epoch;
    private Object authority;

    static boolean isPermissionDenied(String reason) {
        return reason != null && DENIED.matcher(reason).matches();
    }

    enum Verdict { ACCESS_DENIED, INCOMPATIBLE }
    static Verdict classify(String reason) {
        if (isPermissionDenied(reason)) return Verdict.ACCESS_DENIED;
        if ("evdev-direct-type-b-incompatible".equals(reason)) return Verdict.INCOMPATIBLE;
        return null;
    }

    synchronized long epoch() { return epoch; }

    synchronized boolean remember(long observedEpoch, Object observedAuthority,
                                  Object currentAuthority, String reason) {
        if (observedEpoch != epoch || observedAuthority == null
                || observedAuthority != currentAuthority || classify(reason)==null) return false;
        authority = observedAuthority;
        return true;
    }

    synchronized boolean blocked(Object currentAuthority) {
        return currentAuthority != null && authority == currentAuthority;
    }

    synchronized boolean blockedAt(long checkedEpoch,Object currentAuthority) {
        return checkedEpoch==epoch && currentAuthority!=null && authority==currentAuthority;
    }

    synchronized void invalidateIfCurrent(long observedEpoch, Object observedAuthority) {
        if (observedEpoch == epoch && authority == observedAuthority) invalidate();
    }

    synchronized void invalidate() {
        authority = null;
        epoch++;
    }
}
