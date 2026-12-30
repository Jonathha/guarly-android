package com.example.license;

/** Presentation-only eligibility. Not consulted by any protected operation. */
final class LocalEntryPolicy {
    private LocalEntryPolicy() {}
    static boolean matches(String markerApk, String apk, String markerKey, String key) {
        return apk != null && !apk.isEmpty() && apk.equals(markerApk)
            && key != null && !key.isEmpty() && key.equals(markerKey);
    }
    static boolean allow(long remainingMs, boolean finalMarker, boolean snapshotCurrent) {
        return remainingMs > 0 && finalMarker && snapshotCurrent;
    }
}
