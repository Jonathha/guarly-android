package com.example.license;

import org.junit.Test;
import static org.junit.Assert.*;

public class LocalEntryPolicyTest {
    @Test public void finalMarkerMustMatchExactInstallationAndKey() {
        assertTrue(LocalEntryPolicy.matches("apk-a", "apk-a", "key-a", "key-a"));
        assertFalse(LocalEntryPolicy.matches("apk-a", "apk-b", "key-a", "key-a"));
        assertFalse(LocalEntryPolicy.matches("apk-a", "apk-a", "key-a", "key-b"));
        assertFalse(LocalEntryPolicy.matches(null, "apk-a", null, "key-a"));
    }

    @Test public void expiryFirstValidationAndReplacementAlwaysBlockLocalPreview() {
        assertTrue(LocalEntryPolicy.allow(1, true, true));
        assertFalse(LocalEntryPolicy.allow(0, true, true));
        assertFalse(LocalEntryPolicy.allow(-1, true, true));
        assertFalse(LocalEntryPolicy.allow(5000, false, true));
        assertFalse(LocalEntryPolicy.allow(5000, true, false));
    }
}
