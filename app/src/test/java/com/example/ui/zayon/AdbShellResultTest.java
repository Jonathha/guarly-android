package com.example.ui.zayon;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdbShellResultTest {
    private static final String MARKER = "__GUARLY_EXIT_fixture__";

    @Test public void exactExitCodeAndOutputArePreserved() {
        iu result = AdbShellBackend.parseCommandResult("123\n456\n\n" + MARKER + "0\n", MARKER);
        assertEquals(0,result.b);
        assertEquals("123\n456",result.a);
        assertEquals(1,AdbShellBackend.parseCommandResult("\n"+MARKER+"1\n",MARKER).b);
        assertEquals(255,AdbShellBackend.parseCommandResult("\r\n"+MARKER+"255\r\n",MARKER).b);
    }

    @Test public void lostOrMalformedExitNeverReportsSuccess() {
        String[] invalid = {"", "text without status", "\n"+MARKER,
            "\n"+MARKER+"0", "\n"+MARKER+"abc\n", "\n"+MARKER+"256\n",
            "\n"+MARKER+"0\ntrailing output", "\n__OTHER__0\n"};
        for (String raw:invalid) {
            iu result=AdbShellBackend.parseCommandResult(raw,MARKER);
            assertEquals(raw,iu.UNKNOWN,result.b);
            assertFalse(result.a());
        }
    }

    @Test public void actualDispatchAdapterDistinguishesPreAndPostDispatchFailures() {
        java.util.concurrent.atomic.AtomicInteger opens = new java.util.concurrent.atomic.AtomicInteger();
        iu unavailable = AdbShellBackend.executeCommand(false,"true",cmd->{opens.incrementAndGet();throw new java.io.IOException();});
        assertEquals(iu.UNAVAILABLE,unavailable.b);
        assertEquals(0,opens.get());
        iu unknown = AdbShellBackend.executeCommand(true,"true",cmd->{opens.incrementAndGet();throw new java.io.IOException();});
        assertEquals(iu.UNKNOWN,unknown.b);
        assertEquals(1,opens.get());
        iu known = AdbShellBackend.executeCommand(true,"true",cmd->{
            String marker = java.util.regex.Pattern.compile("__GUARLY_EXIT_[a-f0-9]+__").matcher(cmd)
                .results().findFirst().orElseThrow(AssertionError::new).group();
            return new AdbShellBackend.CommandStream() {
                public java.io.InputStream input() {
                    byte[] bytes=("line\n\n"+marker+"0\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    // Split the marker over multiple transport reads.
                    return new java.io.ByteArrayInputStream(bytes) {
                        @Override public synchronized int read(byte[] b,int off,int len) {
                            return super.read(b,off,Math.min(3,len));
                        }
                    };
                }
                public void close() throws java.io.IOException { throw new java.io.IOException("close"); }
            };
        });
        assertEquals(0,known.b);
        assertEquals("line",known.a);
        iu truncated = AdbShellBackend.executeCommand(true,"true",cmd->new AdbShellBackend.CommandStream(){
            public java.io.InputStream input(){return new java.io.ByteArrayInputStream("lost".getBytes());}
            public void close(){}
        });
        assertEquals(iu.UNKNOWN,truncated.b);
    }

    private ShellBackend fakeBackend(int result, java.util.concurrent.atomic.AtomicInteger calls) {
        return new ShellBackend() {
            public int a(){return 2;}
            public iu b(String command){calls.incrementAndGet();return new iu(result,"");}
            public byte[] c(String command){throw new AssertionError();}
            public ShellProcessHandle d(String command,ShellLineCallback lines,Runnable end){throw new AssertionError();}
        };
    }

    @Test public void chooserNeverRedispatchesAnUnknownCommand() {
        java.util.concurrent.atomic.AtomicInteger first=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger second=new java.util.concurrent.atomic.AtomicInteger();
        assertEquals(iu.UNKNOWN,PrivilegeManager.firstAvailable(java.util.Arrays.asList(
            fakeBackend(iu.UNKNOWN,first),fakeBackend(0,second)),"command").b);
        assertEquals(1,first.get());
        assertEquals(0,second.get());
        assertEquals(0,PrivilegeManager.firstAvailable(java.util.Arrays.asList(
            fakeBackend(iu.UNAVAILABLE,first),fakeBackend(0,second)),"command").b);
        assertEquals(1,second.get());
    }

    @Test public void unknownIsDistinctFromBackendUnavailable() {
        assertNotEquals(iu.UNAVAILABLE,iu.UNKNOWN);
        assertTrue(iu.UNKNOWN < 0);
    }
}
