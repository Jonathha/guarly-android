package com.zayon.optimize.overlay;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.zayon.optimize.overlay.PostGameVisualRecoveryPolicy.Decision.*;
public class PostGameVisualRecoveryPolicyTest {
 @Test public void onlyProvenTerminalExitAfterVisiblePanel() {
  assertTrue(PostGameVisualRecoveryPolicy.eligible("game_closed",true,false,false));
  assertTrue(PostGameVisualRecoveryPolicy.eligible("game_crashed",true,false,false));
  assertFalse(PostGameVisualRecoveryPolicy.eligible("hidden_8m",true,false,false));
  assertFalse(PostGameVisualRecoveryPolicy.eligible("user_off",true,false,false));
  assertFalse(PostGameVisualRecoveryPolicy.eligible("game_closed",true,true,false));
  assertFalse(PostGameVisualRecoveryPolicy.eligible("game_closed",true,false,true));
 }
 @Test public void memoryRecoveryOneAttachAndNoLoop() {
  PostGameVisualRecoveryPolicy p=new PostGameVisualRecoveryPolicy();
  assertEquals(WAIT,p.next(true,true,true,10,20));
  assertEquals(WAIT,p.next(true,true,false,21,20));
  assertEquals(ATTACH,p.next(true,true,false,22,20));
  assertEquals(KEEP,p.next(true,true,false,30,20));
  assertEquals(STOP,p.next(true,false,false,30,20));
  assertEquals(STOP,p.next(true,true,false,30,20));
 }
 @Test public void invalidAuthorizationAndUnrelatedSurface() {
  PostGameVisualRecoveryPolicy p=new PostGameVisualRecoveryPolicy();
  assertEquals(WAIT,p.next(true,false,false,30,20));
  assertEquals(STOP,p.next(false,true,false,30,20));
  assertEquals(STOP,p.next(true,true,false,30,20));
 }
}
