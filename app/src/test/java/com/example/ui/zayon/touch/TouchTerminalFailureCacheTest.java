package com.example.ui.zayon.touch;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchTerminalFailureCacheTest {
    private static final String EXACT = "evdev-metadata-unavailable:proc-input-denied;event0;native=open:errno=13;sysfs=name:open:errno=13;uinput=dev=open-ok:errno=0:version=5;input-dev=not-attempted:errno=0";
    @Test public void exactDenialIsCachedButNoOtherFailureIsDeclaredUnsupported() {
        assertTrue(TouchTerminalFailureCache.isPermissionDenied(EXACT));
        assertTrue(TouchTerminalFailureCache.isPermissionDenied(EXACT.replace("errno=13","errno=1")));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied("input-topology-changed"));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied("source-grab-denied"));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied("source-not-neutral"));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied("discovery-unavailable"));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied("evdev-metadata-unavailable:proc-input-denied"));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied(EXACT.replace("native=open:errno=13","native=open:errno=2")));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied(EXACT.replace("sysfs=name:open:errno=13","sysfs=complete")));
        assertFalse(TouchTerminalFailureCache.isPermissionDenied(null));
    }
    @Test public void confirmedIncompatibilityAndPermissionDeniedAreDifferentFromUnknown() {
        assertEquals(TouchTerminalFailureCache.Verdict.ACCESS_DENIED,TouchTerminalFailureCache.classify(EXACT));
        assertEquals(TouchTerminalFailureCache.Verdict.INCOMPATIBLE,
                TouchTerminalFailureCache.classify("evdev-direct-type-b-incompatible"));
        assertNull(TouchTerminalFailureCache.classify("evdev-capability-unavailable"));
        assertNull(TouchTerminalFailureCache.classify("native-unavailable"));
        assertNull(TouchTerminalFailureCache.classify("evdev-direct-type-b-incompatible:unknown"));
        TouchTerminalFailureCache cache=new TouchTerminalFailureCache();
        Object binder=new Object(),replacement=new Object();
        long epoch=cache.epoch();
        assertTrue(cache.remember(epoch,binder,binder,"evdev-direct-type-b-incompatible"));
        assertTrue(cache.blockedAt(epoch,binder));
        assertFalse(cache.blockedAt(epoch,replacement));
        cache.invalidate();
        assertFalse(cache.blockedAt(epoch,binder));
        assertFalse(cache.remember(epoch,binder,binder,"evdev-direct-type-b-incompatible"));
    }
    @Test public void repeatedRequestsNeverRetryUnderSameAuthority() {
        TouchTerminalFailureCache cache = new TouchTerminalFailureCache();
        Object shizuku = new Object();
        assertFalse(cache.blocked(shizuku));
        assertTrue(cache.remember(cache.epoch(),shizuku,shizuku,EXACT));
        for (int i=0;i<1000;i++) assertTrue(cache.blocked(shizuku));
        assertFalse(cache.blocked(null));
        assertFalse(cache.blocked(new Object()));
    }
    @Test public void staleAttemptCannotReinstateInvalidatedAuthorityOrTopology() {
        TouchTerminalFailureCache cache = new TouchTerminalFailureCache();
        Object old=new Object(), replacement=new Object();
        long before = cache.epoch();
        assertTrue(cache.remember(before,old,old,EXACT));
        cache.invalidate();
        assertFalse(cache.blocked(old));
        assertFalse(cache.remember(before,old,old,EXACT));
        assertFalse(cache.remember(cache.epoch(),old,replacement,EXACT));
        assertFalse(cache.remember(cache.epoch(),old,null,EXACT));
        assertTrue(cache.remember(cache.epoch(),replacement,replacement,EXACT));
        assertTrue(cache.blocked(replacement));
        cache.invalidateIfCurrent(before,replacement);
        cache.invalidateIfCurrent(cache.epoch(),old);
        assertTrue(cache.blocked(replacement));
        cache.invalidateIfCurrent(cache.epoch(),replacement);
        assertFalse(cache.blocked(replacement));
    }
}
