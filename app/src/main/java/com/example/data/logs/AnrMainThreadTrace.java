package com.example.data.logs;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads only a bounded, symbolic summary of the historical app's main thread. */
final class AnrMainThreadTrace {
    static final int MAX_BYTES = 512 * 1024;
    private static final int MAX_LINE_BYTES = 2048;
    private static final int MAX_FRAMES = 10;
    private static final long READ_BUDGET_NANOS = TimeUnit.SECONDS.toNanos(2);
    private static final Pattern PID = Pattern.compile("^----- pid ([0-9]{1,10}) at .+ -----$");
    private static final Pattern MAIN = Pattern.compile("^\"main\"\\s+.*?\\btid=1\\s+(Runnable|Blocked|Native|Waiting|TimedWaiting|Sleeping|Suspended|Unknown)(?:\\s.*)?$");
    private static final String SYMBOL = "[A-Za-z_$][A-Za-z0-9_$]*";
    private static final Pattern FRAME = Pattern.compile("^at (" + SYMBOL + "(?:\\." + SYMBOL +
            ")*\\.(?:" + SYMBOL + "|<init>|<clinit>))\\((?:[A-Za-z0-9_.$-]{1,128}:(\\d{1,7})|Native method|Unknown Source|[A-Za-z0-9_.$-]{1,128})\\)$");

    private AnrMainThreadTrace() {}

    /** Null means exact process/main thread not available. Never returns raw trace lines. */
    static String summarize(InputStream input, int expectedPid, String expectedProcess) throws IOException {
        if (input == null || expectedPid <= 0 || expectedProcess == null || expectedProcess.isEmpty()) return null;
        final long started = System.nanoTime();
        Parser parser = new Parser(expectedPid, expectedProcess);
        final byte[] chunk = new byte[4096];
        final ByteArrayOutputStream line = new ByteArrayOutputStream(MAX_LINE_BYTES);
        boolean oversized = false;
        int remaining = MAX_BYTES;
        while (remaining > 0 && System.nanoTime() - started < READ_BUDGET_NANOS) {
            final int length = input.read(chunk, 0, Math.min(chunk.length, remaining));
            if (length < 0) {
                if (!oversized && line.size() > 0) parser.accept(line.toString(StandardCharsets.UTF_8.name()).trim());
                return parser.summary();
            }
            if (length == 0) break;
            remaining -= length;
            for (int offset = 0; offset < length; offset++) {
                if (chunk[offset] == '\n') {
                    if (oversized ? parser.discardSection() : parser.accept(line.toString(StandardCharsets.UTF_8.name()).trim())) return parser.summary();
                    line.reset();
                    oversized = false;
                } else if (!oversized) {
                    if (line.size() == MAX_LINE_BYTES) {
                        line.reset();
                        oversized = true;
                    } else line.write(chunk[offset]);
                }
            }
        }
        // No partial line may be considered a frame. A valid prefix is still useful.
        return parser.summary();
    }

    private static final class Parser {
        final String expectedPid;
        final String expectedProcess;
        boolean inPid, inProcess, inMain;
        String state;
        final List<String> frames = new ArrayList<>(MAX_FRAMES);

        Parser(int pid, String process) {
            expectedPid = Integer.toString(pid);
            expectedProcess = process;
        }

        /** True when enough main-thread information was captured or its section ended. */
        boolean accept(String line) {
            Matcher pid = PID.matcher(line);
            if (pid.matches()) {
                if (inMain) return true;
                inPid = expectedPid.equals(pid.group(1));
                inProcess = false;
                return false;
            }
            if (line.startsWith("----- pid ") || line.startsWith("----- end ")) {
                if (inMain) return true;
                inPid = false;
                inProcess = false;
                return false;
            }
            if (!inPid) return false;
            if (line.startsWith("Cmd line: ")) {
                if (inMain) return true;
                inProcess = expectedProcess.equals(line.substring("Cmd line: ".length()));
                return false;
            }
            if (!inProcess) return false;
            if (line.startsWith("\"")) {
                if (inMain) return true;
                Matcher main = MAIN.matcher(line);
                if (main.matches()) {
                    inMain = true;
                    state = main.group(1);
                }
                return false;
            }
            if (!inMain) return false;
            Matcher frame = FRAME.matcher(line);
            if (!frame.matches()) return false;
            String symbol = frame.group(1);
            if (symbol.length() > 160) return false;
            String suffix = frame.group(2);
            frames.add(symbol + (suffix == null ? (line.endsWith("(Native method)") ? ":nativo" : "") : ":" + suffix));
            return frames.size() == MAX_FRAMES;
        }

        boolean discardSection() {
            // An oversized line might hide a process or thread boundary.
            if (inMain) return true;
            inPid = false;
            inProcess = false;
            return false;
        }

        String summary() {
            if (state == null) return null;
            StringBuilder out = new StringBuilder("estado=").append(state);
            if (frames.isEmpty()) return out.append("; sem quadros Java identificados").toString();
            out.append("; ");
            for (int i = 0; i < frames.size(); i++) {
                if (i > 0) out.append(" > ");
                out.append(frames.get(i));
            }
            return out.toString();
        }
    }
}
