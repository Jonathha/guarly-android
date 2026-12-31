package com.zayon.optimize.overlay;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class TerminalExitHandoffTest {
    @Test public void terminalWitnessIsPersistedAtProofAndNotDuplicatedAtCleanup() {
        TerminalExitHandoff handoff = new TerminalExitHandoff();
        Object owner = new Object();
        AtomicInteger writes = new AtomicInteger();
        assertTrue(handoff.note(owner, () -> writes.incrementAndGet() == 1));
        assertTrue(handoff.heldFor(owner));
        assertTrue(handoff.note(owner, () -> { throw new AssertionError("duplicate write"); }));
        assertFalse(handoff.note(new Object(), () -> { throw new AssertionError("foreign owner"); }));
        assertEquals(1, writes.get());
    }

    @Test public void invalidationOrVoluntaryCloseRetractsOnlyTheOwningWitness() {
        TerminalExitHandoff handoff = new TerminalExitHandoff();
        Object owner = new Object();
        assertFalse(handoff.note(owner, () -> false));
        assertFalse(handoff.heldFor(owner));
        assertTrue(handoff.note(owner, () -> true));
        assertFalse(handoff.retract(new Object()));
        assertTrue(handoff.retract(owner));
        assertFalse(handoff.heldFor(owner));
        assertFalse(handoff.retract(owner));
        assertTrue(handoff.note(owner, () -> true));
        handoff.clear();
        assertFalse(handoff.heldFor(owner));
    }

    @Test public void onlyPositiveNewResumeCanSupersedeAnExistingTerminalWitness() {
        assertTrue(TerminalExitHandoff.resumedAfter("game", "game", true, 100L, 101L));
        assertFalse(TerminalExitHandoff.resumedAfter("game", "game", true, 100L, 99L));
        assertFalse(TerminalExitHandoff.resumedAfter("game", "other-app", true, 100L, 101L));
        assertFalse(TerminalExitHandoff.resumedAfter("game", "game", false, 100L, 101L));
    }

    @Test public void witnessCannotBeTransferredToAnotherGrantOrRecoveredWithoutEvidence() {
        String witness = TerminalExitHandoff.fingerprint("test-signed-grant");
        assertNotNull(witness);
        assertEquals(64, witness.length());
        assertTrue(TerminalExitHandoff.sameGrant(witness, "test-signed-grant"));
        assertFalse(TerminalExitHandoff.sameGrant(witness, "another-test-grant"));
        assertFalse(TerminalExitHandoff.sameGrant(witness, null));
        assertFalse(TerminalExitHandoff.sameGrant(null, "test-signed-grant"));
        assertFalse(TerminalExitHandoff.sameGrant("", ""));
    }
}
