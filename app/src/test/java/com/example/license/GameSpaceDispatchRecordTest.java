package com.example.license;

import android.content.SharedPreferences;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

/** Tests the real durable marker against an in-memory SharedPreferences contract.
 * Failed commits deliberately update memory, as Android SharedPreferences can. */
public class GameSpaceDispatchRecordTest {
    private static final String SLOT = "test-game";
    private static final String ID = "permit-id";

    private static final class Store {
        final Map<String,Object> values = new HashMap<>();
        boolean commitOk = true;
        int commits;
        final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(), new Class<?>[]{ SharedPreferences.class },
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getString":
                        case "getInt":
                        case "getLong":
                        case "getBoolean":
                            return values.getOrDefault((String) args[0], args[1]);
                        case "edit": return editor();
                        default: throw new AssertionError("Unexpected SharedPreferences call " + method.getName());
                    }
                });

        private SharedPreferences.Editor editor() {
            Map<String,Object> updated = new HashMap<>(values);
            return (SharedPreferences.Editor) Proxy.newProxyInstance(
                    SharedPreferences.Editor.class.getClassLoader(), new Class<?>[]{ SharedPreferences.Editor.class },
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "putString":
                            case "putLong":
                            case "putInt":
                                updated.put((String) args[0], args[1]); return proxy;
                            case "remove":
                                updated.remove((String) args[0]); return proxy;
                            case "commit":
                                commits++;
                                values.clear();
                                values.putAll(updated);
                                return commitOk;
                            default: throw new AssertionError("Unexpected editor call " + method.getName());
                        }
                    });
        }

        Store() { values.put(SLOT, ID); }
    }

    @Test public void receiptIsCommittedBeforeDispatchAndUnsentRollbackKeepsRequest() {
        Store store = new Store();
        GameSpaceDispatchRecord record = new GameSpaceDispatchRecord(store.prefs, SLOT, ID);
        assertTrue(record.record("receipt", 20, 123));
        assertEquals(1, store.commits);
        assertEquals("receipt", store.values.get(SLOT + ":receipt"));
        assertEquals(20, store.values.get(SLOT + ":cost"));
        assertEquals(123L, store.values.get(SLOT + ":dispatch"));
        assertTrue(record.clearUnsent());
        assertEquals(2, store.commits);
        assertEquals(ID, store.values.get(SLOT));
        assertEquals("receipt", store.values.get(SLOT + ":receipt"));
        assertFalse(store.values.containsKey(SLOT + ":dispatch"));
    }

    @Test public void failedCommitCannotAuthorizeLaunchAndMemoryMarkerCanBeUndone() {
        Store store = new Store();
        GameSpaceDispatchRecord record = new GameSpaceDispatchRecord(store.prefs, SLOT, ID);
        store.commitOk = false;
        assertFalse(record.record("receipt", 0, 123));
        assertEquals(123L, store.values.get(SLOT + ":dispatch")); // simulated memory-only update
        store.commitOk = true;
        assertTrue(record.clearUnsent());
        assertFalse(store.values.containsKey(SLOT + ":dispatch"));
    }

    @Test public void staleOrAlreadyDispatchedRequestCannotBeRecorded() {
        Store store = new Store();
        GameSpaceDispatchRecord record = new GameSpaceDispatchRecord(store.prefs, SLOT, "another-id");
        assertFalse(record.record("receipt", 0, 123));
        assertEquals(0, store.commits);
        GameSpaceDispatchRecord current = new GameSpaceDispatchRecord(store.prefs, SLOT, ID);
        store.values.put(SLOT + ":dispatch", 111L);
        assertFalse(current.record("receipt", 20, 123));
        assertEquals(0, store.commits);
    }

    @Test public void rollbackNeverErasesReplacementOrActualSentMarker() {
        Store store = new Store();
        GameSpaceDispatchRecord record = new GameSpaceDispatchRecord(store.prefs, SLOT, ID);
        assertTrue(record.record("receipt", 0, 123));
        store.values.put(SLOT + ":dispatch", 456L);
        assertTrue(record.clearUnsent());
        assertEquals(456L, store.values.get(SLOT + ":dispatch"));
        store.values.put(SLOT + ":dispatch", 123L);
        store.values.put(SLOT + ":sent", true);
        assertTrue(record.clearUnsent());
        assertEquals(123L, store.values.get(SLOT + ":dispatch"));
        assertEquals(1, store.commits);
        store.values.remove(SLOT + ":sent");
        store.values.put(SLOT, "replacement");
        assertTrue(record.clearUnsent());
        assertEquals(123L, store.values.get(SLOT + ":dispatch"));
        assertEquals(1, store.commits);
    }
}
