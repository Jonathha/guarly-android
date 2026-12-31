package com.zayon.optimize.overlay;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.BooleanSupplier;

/** Main-thread ownership of a terminal witness already proved by the watcher.
 * Persistence precedes diagnostic/cleanup; the same owner may retract it if
 * the existing observation is invalidated. No process query or launch. */
final class TerminalExitHandoff {
    private Object pendingOwner;

    // Only an opaque fingerprint is persisted. Recovery must still validate
    // the corresponding signed grant with the existing license flow.
    static String fingerprint(String signedGrant) {
        if (signedGrant == null || signedGrant.trim().isEmpty()) return null;
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(signedGrant.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                int unsigned = value & 0xff;
                result.append(Character.forDigit(unsigned >>> 4, 16));
                result.append(Character.forDigit(unsigned & 0x0f, 16));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException unavailable) {
            return null;
        }
    }

    static boolean sameGrant(String savedFingerprint, String signedGrant) {
        return savedFingerprint != null && savedFingerprint.equals(fingerprint(signedGrant));
    }

    // Visibility events may invalidate our witness, never create one. A
    // resume of the same target after the recorded terminal decision means
    // the previous exit no longer authorizes a post-game handoff.
    static boolean resumedAfter(String target, String eventPackage, boolean activityResumed,
                                long witnessedAt, long eventAt) {
        return activityResumed && target != null && target.equals(eventPackage) &&
                witnessedAt > 0L && eventAt >= witnessedAt;
    }

    boolean note(Object owner, BooleanSupplier persist) {
        if (owner == null) return false;
        if (pendingOwner != null) return pendingOwner == owner;
        if (!persist.getAsBoolean()) return false;
        pendingOwner = owner;
        return true;
    }

    boolean heldFor(Object owner) {
        return owner != null && pendingOwner == owner;
    }

    boolean retract(Object owner) {
        if (!heldFor(owner)) return false;
        clear();
        return true;
    }

    void clear() {
        pendingOwner = null;
    }
}
