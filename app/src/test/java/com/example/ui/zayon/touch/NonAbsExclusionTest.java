package com.example.ui.zayon.touch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class NonAbsExclusionTest {
    @Test public void noProofNoExclusion(){
        assertNull(NonAbsExclusion.of("/dev/input/event3",null));
        assertNull(NonAbsExclusion.of("/dev/input/event3",new long[2]));
        assertNull(NonAbsExclusion.of("/dev/input/event3",new long[4]));
        assertNull(NonAbsExclusion.of("/dev/null",new long[3]));
        assertNull(NonAbsExclusion.of("/dev/input/event3/other",new long[3]));
    }
    @Test public void mustKeepExactFreshNodeIdentity(){
        long[] original={10,20,30};
        NonAbsExclusion proof=NonAbsExclusion.of("/dev/input/event3",original);
        assertNotNull(proof);
        original[1]=99;
        assertTrue(proof.unchanged(new long[]{10,20,30}));
        assertFalse(proof.unchanged(new long[]{11,20,30}));
        assertFalse(proof.unchanged(new long[]{10,21,30}));
        assertFalse(proof.unchanged(new long[]{10,20,31}));
        assertFalse(proof.unchanged(null));
    }

    @Test public void exclusionMustNameExactSnapshotEventAndStat(){
        TouchTopologyFingerprint stamp=new TouchTopologyFingerprint();
        stamp.event("event3",10,20,30,0,2000,1004,1);
        stamp.event("event4",11,21,31,0,2000,1004,1);
        NonAbsExclusion proof=NonAbsExclusion.of("/dev/input/event3",new long[]{10,20,30});
        assertTrue(proof.boundTo(stamp));
        assertFalse(proof.boundTo(null));
        assertFalse(stamp.eventMatches("/dev/input/event3",11,20,30));
        assertFalse(stamp.eventMatches("/dev/input/event3",10,99,30));
        assertFalse(stamp.eventMatches("/dev/input/event3",10,20,99));
        assertFalse(stamp.eventMatches("/dev/input/event4",10,20,30));
        assertFalse(stamp.eventMatches("/dev/input/event33",10,20,30));
        assertFalse(stamp.eventMatches("event3",10,20,30));
        stamp.event("event3",10,20,30,0,2000,1004,1);
        assertFalse(proof.boundTo(stamp)); // duplicate path cannot establish identity
    }
    @Test public void abaStatCannotAuthorizeAnUnrelatedTopologySnapshot(){
        TouchTopologyFingerprint first=new TouchTopologyFingerprint(),last=new TouchTopologyFingerprint();
        first.event("event3",10,20,30,0,2000,1004,1);
        last.event("event3",10,20,30,0,2000,1004,1);
        assertTrue(first.same(last));
        NonAbsExclusion proof=NonAbsExclusion.of("/dev/input/event3",new long[]{10,99,30});
        assertTrue(proof.unchanged(new long[]{10,99,30})); // A-B-A could pass repeat alone
        assertFalse(proof.boundTo(first));
        assertFalse(proof.boundTo(last));
    }
}
