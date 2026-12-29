package com.example.license;

import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public class DispatchKeyIdentityTest {
    @Test public void sameKeyRenewalKeepsTheProofButDifferentKeyRevokesIt() {
        DispatchKeyIdentity guard = new DispatchKeyIdentity();
        DispatchKeyIdentity.Proof first = guard.confirmVerifiedKey("test-key-1");
        guard.invalidateUnlessSame("test-key-1");
        assertSame(first, guard.confirmVerifiedKey("test-key-1"));
        assertTrue(guard.holds(first));
        guard.invalidateUnlessSame("test-key-2");
        assertFalse(guard.holds(first));
        // An old proof never becomes valid again, even if the KEY changes back.
        DispatchKeyIdentity.Proof newProof = guard.confirmVerifiedKey("test-key-1");
        assertNotSame(first, newProof);
        assertFalse(guard.holds(first));
        assertTrue(guard.holds(newProof));
    }

    @Test public void clearOrReadFailureRequiresNewVaultRead() {
        DispatchKeyIdentity guard = new DispatchKeyIdentity();
        DispatchKeyIdentity.Proof first = guard.confirmVerifiedKey("test-key");
        guard.invalidate();  // called by clearGrant or failed decryption
        assertFalse(guard.holds(first));
        assertFalse(guard.holds(null));
        assertNotSame(first, guard.confirmVerifiedKey("test-key"));
    }

    @Test public void concurrentKeyChangeCannotBeIgnoredByASecondGuardCheck() throws Exception {
        DispatchKeyIdentity guard = new DispatchKeyIdentity();
        DispatchKeyIdentity.Proof first = guard.confirmVerifiedKey("old");
        CountDownLatch changed = new CountDownLatch(1);
        Thread writer = new Thread(() -> {
            guard.invalidateUnlessSame("new");
            changed.countDown();
        });
        assertTrue(guard.holds(first)); // first step before overlay attachment
        writer.start();
        assertTrue(changed.await(3, TimeUnit.SECONDS));
        assertFalse(guard.holds(first)); // final check before Android dispatch
        writer.join();
    }
}
