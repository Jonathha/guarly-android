package com.example.license;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * An opaque, process-only witness for a KEY that was successfully decrypted by
 * LicenseStorage. This is not licensing authority and is never persisted.
 * Its fast check cannot wait on the vault monitor or AndroidKeyStore.
 */
public final class DispatchKeyIdentity {
    public static final class Proof {
        private final byte[] digest;
        private Proof(byte[] digest) { this.digest = digest; }
    }

    private final AtomicReference<Proof> current = new AtomicReference<>();

    /** LicenseStorage calls this with its monitor held, after successful decryption. */
    Proof confirmVerifiedKey(String verifiedKey) {
        byte[] digest = digest(verifiedKey);
        while (true) {
            Proof existing = current.get();
            if (existing != null && MessageDigest.isEqual(existing.digest, digest)) return existing;
            Proof next = new Proof(digest);
            if (current.compareAndSet(existing, next)) return next;
        }
    }

    /** Before replacing the saved KEY, invalidate the old proof, not same-KEY renewals. */
    void invalidateUnlessSame(String key) {
        Proof existing = current.get();
        if (existing == null) return;
        byte[] expected = digest(key);
        while (existing != null && !MessageDigest.isEqual(existing.digest, expected)) {
            if (current.compareAndSet(existing, null)) return;
            existing = current.get();
        }
    }

    void invalidate() { current.set(null); }

    boolean holds(Proof proof) { return proof != null && current.get() == proof; }

    private static byte[] digest(String key) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(("GUARLY-DISPATCH-KEY-V1\n" + key).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
