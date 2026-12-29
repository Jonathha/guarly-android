package com.example.cloud;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Bounded-memory AEAD for signed post-KEY objects.
 * The R2 wire framing and the local cache framing intentionally use different
 * keys and nonce/AAD domains. This class never stores or logs a key. */
final class CloudCipher {
    private static final int CHUNK = 1048576;
    private static final int TAG = 16;
    private static final int NONCE = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static long chunks(long size) {
        if (size < 1 || size > 250_000_000L) throw new IllegalArgumentException("Invalid module length");
        return (size + CHUNK - 1) / CHUNK;
    }
    static long wireSize(long size) { return size + TAG * chunks(size); }
    static long cacheSize(long size) { return size + (TAG + NONCE) * chunks(size); }
    static long plainProgress(long size, long wireReceived) {
        long bounded = Math.max(0L, Math.min(wireSize(size), wireReceived));
        long full = bounded / (CHUNK + TAG);
        return Math.min(size, full * CHUNK + Math.min(CHUNK, bounded % (CHUNK + TAG)));
    }
    private static void validate(String hash, byte[] key, long size) {
        if (!hash.matches("[a-f0-9]{64}") || key.length != 32) throw new IllegalArgumentException("Invalid module identity");
        chunks(size);
    }
    private static byte[] aad(String domain, String hash, long size, long index) {
        return (domain + ":" + hash + ":" + size + ":" + index).getBytes(StandardCharsets.UTF_8);
    }
    private static byte[] wireNonce(long index) {
        return ByteBuffer.allocate(NONCE).putInt(1).putLong(index).array();
    }
    private static Cipher cipher(int mode, byte[] key, byte[] nonce, byte[] aad)
            throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        c.updateAAD(aad);
        return c;
    }
    private static byte[] readExact(InputStream in, int size) throws IOException {
        byte[] b = new byte[size];
        int at = 0;
        while (at < size) {
            int n = in.read(b, at, size - at);
            if (n < 0) throw new EOFException("Incomplete encrypted module");
            if (n == 0) throw new IOException("Invalid encrypted module stream");
            at += n;
        }
        return b;
    }
    private static void authorized(BooleanSupplier valid) throws InterruptedIOException {
        if (!valid.getAsBoolean()) throw new InterruptedIOException("Cloud authorization changed");
    }
    private static void finish(InputStream in, MessageDigest digest, String expectedHash,
                               BooleanSupplier valid) throws IOException, GeneralSecurityException {
        authorized(valid);
        if (in.read() != -1) throw new GeneralSecurityException("Unexpected encrypted trailing bytes");
        StringBuilder actual = new StringBuilder(64);
        for (byte b : digest.digest()) {
            actual.append(Character.forDigit((b >> 4) & 15, 16));
            actual.append(Character.forDigit(b & 15, 16));
        }
        if (!expectedHash.equals(actual.toString())) throw new GeneralSecurityException("Module digest mismatch");
    }

    /** Converts authenticated transport bytes to encrypted local bytes without
     * writing plaintext into persistent download storage. The output belongs
     * to an uncommitted temp file, never published before final digest validation. */
    static void transportToCache(InputStream input, OutputStream output, long size, String hash,
                                 byte[] moduleKey, byte[] cacheKey, BooleanSupplier valid)
            throws IOException, GeneralSecurityException {
        validate(hash, moduleKey, size); validate(hash, cacheKey, size);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long left = size;
        for (long index = 0; left > 0; index++) {
            authorized(valid);
            int count = (int)Math.min(CHUNK, left);
            byte[] sealed = readExact(input, count + TAG);
            byte[] plain = cipher(Cipher.DECRYPT_MODE, moduleKey, wireNonce(index),
                    aad("guarly-module-v1", hash, size, index)).doFinal(sealed);
            try {
                authorized(valid);
                digest.update(plain);
                byte[] nonce = new byte[NONCE]; RANDOM.nextBytes(nonce);
                byte[] cached = cipher(Cipher.ENCRYPT_MODE, cacheKey, nonce,
                        aad("guarly-cache-v1", hash, size, index)).doFinal(plain);
                authorized(valid);
                output.write(nonce); output.write(cached);
            } finally { Arrays.fill(plain, (byte)0); }
            left -= count;
        }
        finish(input, digest, hash, valid);
    }

    /** Materialize only after authorization. Chunk plaintext is discarded from
     * RAM immediately after writing; caller publishes only on complete success. */
    static void cacheToRuntime(InputStream input, OutputStream output, long size, String hash,
                               byte[] cacheKey, BooleanSupplier valid)
            throws IOException, GeneralSecurityException {
        validate(hash, cacheKey, size);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long left = size;
        for (long index = 0; left > 0; index++) {
            authorized(valid);
            int count = (int)Math.min(CHUNK, left);
            byte[] nonce = readExact(input, NONCE);
            byte[] sealed = readExact(input, count + TAG);
            byte[] plain = cipher(Cipher.DECRYPT_MODE, cacheKey, nonce,
                    aad("guarly-cache-v1", hash, size, index)).doFinal(sealed);
            try {
                authorized(valid);
                digest.update(plain);
                output.write(plain);
            } finally { Arrays.fill(plain, (byte)0); }
            left -= count;
        }
        finish(input, digest, hash, valid);
    }
    private CloudCipher() {}
}
