package com.example.ui.zayon.touch;

import android.os.IBinder;
import java.lang.reflect.Proxy;
import org.junit.Test;
import static org.junit.Assert.*;

public class ManualTouchLifecycleTest {
    private static IBinder binder() {
        return (IBinder)Proxy.newProxyInstance(IBinder.class.getClassLoader(),new Class<?>[]{IBinder.class},
                (instance,method,args)->{throw new AssertionError("Identity check must not call Binder");});
    }

    @Test public void replacedServerAndNewAuthorizationCannotRelatchOldFailure() {
        IBinder old=binder(),current=binder();
        assertTrue(ManualTouchController.canRecordFailure(1,1,old,old));
        assertTrue(ManualTouchController.canRecordFailure(1,1,old,null));
        assertFalse(ManualTouchController.canRecordFailure(1,1,old,current));
        assertFalse(ManualTouchController.canRecordFailure(1,2,old,old));
        assertFalse(ManualTouchController.canRecordFailure(1,2,old,null));
        assertFalse(ManualTouchController.canRecordFailure(1,1,null,current));
    }

    @Test public void threeShortArmKeepFlapsExhaustBudgetButStableActivityResetsIt() {
        int retries=0;
        for(int i=0;i<3;i++) {
            // ARM followed by an early KEEP failure is not stable activity.
            long start=1000L+i*1000L;
            if(ManualTouchController.stableActive(start,start+250L))retries=0;
            assertTrue(ManualTouchController.canRetryTransient(true,retries));
            retries++;
        }
        assertFalse(ManualTouchController.canRetryTransient(true,retries));
        assertFalse(ManualTouchController.stableActive(1000,12999));
        assertTrue(ManualTouchController.stableActive(1000,13000));
        assertFalse(ManualTouchController.stableActive(1000,999));
    }

    @Test public void activeDisconnectOnlyDefersExplicitVerificationRace() {
        String topology=ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED;
        String missing=ManualTouchUserService.VERIFY_SYNTHETIC_MISSING;
        assertTrue(ManualTouchController.deferDisconnectForFailure("ACTIVE",topology));
        assertTrue(ManualTouchController.deferDisconnectForFailure("ACTIVE",missing));
        assertTrue(ManualTouchController.transientFailure(missing));
        for(String denied:new String[]{null,"source-grab-denied","source-not-neutral","lease-timeout",
                "display-verification-unavailable","source-identity-changed","display-association-unavailable"})
            assertFalse(ManualTouchController.deferDisconnectForFailure("ACTIVE",denied));
    }

    @Test public void verificationReasonAcceptsOnlyTheTwoProvedRecoverableCodes() {
        String topology=ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED;
        String missing=ManualTouchUserService.VERIFY_SYNTHETIC_MISSING;
        assertEquals(topology,ManualTouchSession.verificationReason(topology));
        assertEquals(missing,ManualTouchSession.verificationReason(missing));
        for(String denied:new String[]{null,"", "unknown","source-not-neutral","source-grab-denied",
                "input-topology-changed-unknown","display-association-unavailable"}) {
            assertEquals(ManualTouchUserService.VERIFY_UNAVAILABLE,ManualTouchSession.verificationReason(denied));
            assertFalse(ManualTouchSession.transientVerificationFailure(denied));
        }
    }

    private static TouchSourceSelection.Selection selection(int generation) {
        TouchSourceSelection.Kernel kernel=new TouchSourceSelection.Kernel("/dev/input/event1","touch",
                1,2,true,3,4,5);
        TouchSourceSelection.Framework framework=new TouchSourceSelection.Framework(10,"touch",1,2,
                true,true,false,0,"physical",generation);
        return new TouchSourceSelection.Selection(kernel,framework,"ok");
    }

    @Test public void topologyFailureRequiresProvedChangeNotUnknownOrAmbiguity() {
        TouchSourceSelection.Selection pinned=selection(1);
        assertNull(ManualTouchUserService.selectionFailure(pinned,selection(1)));
        assertEquals(ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED,
                ManualTouchUserService.selectionFailure(pinned,selection(2)));
        for(String changed:new String[]{"input-topology-changed","android-device-changed"}) {
            assertEquals(ManualTouchUserService.VERIFY_TOPOLOGY_CHANGED,
                    ManualTouchUserService.selectionFailure(pinned,TouchSourceSelection.fail(changed)));
        }
        for(String denied:new String[]{"evdev-list-unavailable","display-association-unavailable",
                "display-touchscreen-ambiguous","evdev-identity-unmatched","display-touchscreen-unavailable",
                "evdev-metadata-unavailable"}) {
            assertEquals(ManualTouchUserService.VERIFY_UNAVAILABLE,
                    ManualTouchUserService.selectionFailure(pinned,TouchSourceSelection.fail(denied)));
        }
        assertEquals(ManualTouchUserService.VERIFY_UNAVAILABLE,
                ManualTouchUserService.selectionFailure(null,selection(2)));
        assertEquals(ManualTouchUserService.VERIFY_UNAVAILABLE,
                ManualTouchUserService.selectionFailure(pinned,null));
    }

    @Test public void absentSyntheticAndIncompleteOrAmbiguousEnumerationAreDistinct() {
        assertTrue(ManualTouchUserService.syntheticMissing(true,false,0));
        assertFalse(ManualTouchUserService.syntheticMissing(false,false,0));
        assertFalse(ManualTouchUserService.syntheticMissing(true,true,0));
        assertFalse(ManualTouchUserService.syntheticMissing(true,false,1));
        assertFalse(ManualTouchUserService.syntheticMissing(true,false,2));
        assertTrue(ManualTouchUserService.uniqueSynthetic(true,1));
        assertFalse(ManualTouchUserService.uniqueSynthetic(false,1));
        assertFalse(ManualTouchUserService.uniqueSynthetic(true,0));
        assertFalse(ManualTouchUserService.uniqueSynthetic(true,2));
        assertTrue(ManualTouchUserService.uniqueSyntheticId(true,1,10,10));
        assertFalse(ManualTouchUserService.uniqueSyntheticId(true,1,11,10));
        assertFalse(ManualTouchUserService.uniqueSyntheticId(false,1,10,10));
        assertFalse(ManualTouchUserService.uniqueSyntheticId(true,2,10,10));
    }
}
