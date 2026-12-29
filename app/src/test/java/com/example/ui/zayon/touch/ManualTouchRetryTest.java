package com.example.ui.zayon.touch;
import org.junit.Test;
import static org.junit.Assert.*;
public class ManualTouchRetryTest {
    @Test public void ownArmFailureDisconnectCanArriveBeforeWorkerCompletion(){
        assertTrue(ManualTouchController.deferDisconnectForFailure("STARTING","source-not-neutral"));
        assertFalse(ManualTouchController.deferDisconnectForFailure("STARTING","source-grab-denied"));
        assertFalse(ManualTouchController.deferDisconnectForFailure("STARTING",null));
        assertFalse(ManualTouchController.deferDisconnectForFailure("ACTIVE","source-not-neutral"));
    }
    @Test public void badgeRequiresCurrentAcknowledgedAttempt(){
        assertTrue(ManualTouchController.presentationOwnership(false,false,true,false,"ACTIVE"));
        assertFalse(ManualTouchController.presentationOwnership(true,false,true,false,"ACTIVE"));
        assertFalse(ManualTouchController.presentationOwnership(false,true,true,false,"ACTIVE"));
        assertFalse(ManualTouchController.presentationOwnership(false,false,false,false,"ACTIVE"));
        assertFalse(ManualTouchController.presentationOwnership(false,false,true,true,"ACTIVE"));
        for(String phase:new String[]{"DISCOVERING","BINDING","STARTING","STOPPING","IDLE",null})
            assertFalse(ManualTouchController.presentationOwnership(false,false,true,false,phase));
    }
    @Test public void retryCountIsBounded(){
        for(int i=0;i<3;i++)assertTrue(ManualTouchController.canRetryTransient(true,i));
        assertFalse(ManualTouchController.canRetryTransient(true,3));
        assertFalse(ManualTouchController.canRetryTransient(false,0));
    }
    @Test public void retryOnlyObservedTransientFailure(){
        assertTrue(ManualTouchController.transientFailure("native-session-pending"));
        assertFalse(ManualTouchController.transientFailure("native-unavailable"));
        assertFalse(ManualTouchController.transientFailure("native-load-failed"));
        assertFalse(ManualTouchController.transientFailure("evdev-direct-type-b-incompatible"));
        assertTrue(ManualTouchController.transientFailure("input-topology-changed"));
        assertTrue(ManualTouchController.transientFailure("source-not-neutral"));
        assertTrue(ManualTouchController.transientFailure("source-changed-during-arm"));
        assertFalse(ManualTouchController.transientFailure("source-grab-denied"));
        assertFalse(ManualTouchController.transientFailure("virtual-device"));
        assertFalse(ManualTouchController.transientFailure("lease-timeout"));
        assertFalse(ManualTouchController.transientFailure("source-identity-changed"));
        assertFalse(ManualTouchController.transientFailure(null));
    }
}
