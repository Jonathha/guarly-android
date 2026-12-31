package com.zayon.optimize.overlay;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.zayon.optimize.overlay.VisualRecoveryPolicy.Decision.*;
public class VisualRecoveryPolicyTest {
 @Test public void lowMemoryOwnProcessAndVisibleGameRecoveryStillWorks() {
   assertTrue(VisualRecoveryPolicy.matches(true,100,100,10,20,30,1000));
   assertFalse(VisualRecoveryPolicy.matches(false,100,100,10,20,30,1000));
   assertFalse(VisualRecoveryPolicy.matches(true,100,101,10,20,30,1000));
   assertFalse(VisualRecoveryPolicy.matches(true,100,100,10,20,30,0));
   VisualRecoveryPolicy prior=new VisualRecoveryPolicy();
   assertEquals(WAIT,prior.next(true,true,true,true,true,10,20));
   assertEquals(WAIT,prior.next(true,true,true,true,false,25,20));
   assertEquals(ATTACH,prior.next(true,true,true,true,false,25,20));
   assertEquals(KEEP,prior.next(true,true,true,true,false,25,20));
 }
 @Test public void noGameVisibilityWithoutTerminalEvidenceFailsClosed() {
   VisualRecoveryPolicy prior=new VisualRecoveryPolicy();
   assertEquals(STOP,prior.next(true,false,true,true,false,25,20));
   assertEquals(STOP,prior.next(true,true,true,true,false,25,20));
   assertFalse(PostGameVisualRecoveryPolicy.eligible("hidden_8m",true,false,false));
 }
}
