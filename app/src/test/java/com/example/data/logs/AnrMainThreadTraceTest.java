package com.example.data.logs;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

public class AnrMainThreadTraceTest {
    private static final String APP = "com.example";
    private static final int PID = 8814;

    private static String section(int pid, String process) {
        return "----- pid " + pid + " at 2026-12-26 01:42:43 -----\nCmd line: " + process + "\n";
    }

    private static String main(String state) {
        return "\"main\" prio=5 tid=1 " + state + "\n";
    }

    private static String parse(String input) throws IOException {
        return AnrMainThreadTrace.summarize(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), PID, APP);
    }

    @Test public void onlyOwnMainSymbolsAndLineNumbersAreKept() throws Exception {
        String trace = section(777, "private.other") + main("Native") +
                "  at other.Private.function(Private.java:42)\n" +
                "----- end 777 -----\n" + section(PID, APP) + main("Blocked") +
                "  | sysTid=8814 sCount=1\n" +
                "  at android.os.BinderProxy.transactNative(Native method)\n" +
                "  at g.b.run(GameSpaceBilling.kt:392)\n" +
                "  at com.example.Launch.<init>(Sources.java:12)\n" +
                "  - waiting to lock <0x0001> (a java.lang.Object) held by thread 3 token=hidden\n" +
                "  native: #00 pc 0x123 /data/user/0/private/secret.so (secret+1)\n" +
                "  at com.example.Suspicious.method(/data/user/0/private/name:12)\n" +
                "\"Worker-private\" prio=5 tid=2 Runnable\n" +
                "  at com.example.Private.secret(Unknown Source)\n" +
                "----- end 8814 -----\n";
        assertEquals("estado=Blocked; android.os.BinderProxy.transactNative:nativo > g.b.run:392 > com.example.Launch.<init>:12",
                parse(trace));
    }

    @Test public void pidReuseAndWrongNamedThreadCannotSupplyTrace() throws Exception {
        assertNull(parse(section(PID, "different.process") + main("Native") + "  at other.Secret.read(Unknown Source)\n"));
        assertNull(parse(section(777, APP) + main("Native") + "  at other.Secret.read(Unknown Source)\n"));
        assertNull(parse(section(PID, APP) + "\"main\" prio=5 tid=2 Native\n  at other.Secret.read(Unknown Source)\n"));
        assertNull(parse(main("Native") + "  at private.Fake.read(Unknown Source)\n"));
    }

    @Test public void malformedOrOversizedProcessBoundaryDoesNotBleed() throws Exception {
        assertNull(parse(section(PID, APP) + "----- pid malformed -----\n" +
                main("Native") + "  at private.Fake.read(Unknown Source)\n"));
        assertNull(parse(section(PID, APP) + "----- pid 555 at " + "a".repeat(5000) + " -----\n" +
                main("Native") + "  at private.Fake.read(Unknown Source)\n"));
    }

    @Test public void truncationDoesNotLeakPartialLineOrSecondThread() throws Exception {
        String prefix = section(PID, APP) + main("Waiting") +
                "  at android.os.MessageQueue.nativePollOnce(Native method)\n";
        assertEquals("estado=Waiting; android.os.MessageQueue.nativePollOnce:nativo",
                parse(prefix + "  at com.example.Password.invalid(" + "secret".repeat(1000)));
        assertEquals("estado=Waiting; android.os.MessageQueue.nativePollOnce:nativo",
                parse(prefix + "\"Other\" prio=5 tid=22\n  at hidden.X.y(Unknown Source)"));
    }

    @Test public void noJavaFramesKeepsOnlyKnownState() throws Exception {
        assertEquals("estado=Native; sem quadros Java identificados",
                parse(section(PID, APP) + main("Native") + "native arbitrary command=secret\n"));
    }

    @Test public void boundedReadAndFrameCount() throws Exception {
        StringBuilder trace = new StringBuilder(section(PID, APP)).append(main("Runnable"));
        for (int i = 1; i <= 15; i++) trace.append("  at com.example.Method.frame(Trace.java:").append(i).append(")\n");
        String result = parse(trace.toString());
        assertNotNull(result);
        assertTrue(result.contains("frame:10"));
        assertFalse(result.contains("frame:11"));
        final int[] read = {0};
        InputStream unbounded = new InputStream() {
            @Override public int read() { throw new AssertionError("Unexpected bytewise read"); }
            @Override public int read(byte[] bytes, int off, int len) {
                read[0] += len;
                java.util.Arrays.fill(bytes, off, off + len, (byte) 'x');
                return len;
            }
        };
        assertNull(AnrMainThreadTrace.summarize(unbounded, PID, APP));
        assertTrue(read[0] <= AnrMainThreadTrace.MAX_BYTES);
    }
}
