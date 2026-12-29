package com.example.ui.zayon;

import android.content.Context;
import io.github.muntashirakon.adb.AdbInputStream;
import io.github.muntashirakon.adb.AdbStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class AdbShellBackend implements ShellBackend {
    public final Context a;

    public AdbShellBackend(Context context) {
        this.a = context;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneakyThrow(Throwable t) throws T {
        throw (T) t;
    }

    public static int e(byte[] bArr, int i, int i2, byte[] bArr2) {
        outer:
        while (i2 <= i - bArr2.length) {
            for (int i3 = 0; i3 < bArr2.length; i3++) {
                if (bArr[i2 + i3] != bArr2[i3]) {
                    i2++;
                    continue outer;
                }
            }
            return i2;
        }
        return -1;
    }

    public static byte[] f(AdbInputStream adbInputStream) throws IOException {
        byte[] bArr = new byte[65536];
        int i = -1;
        int i2 = 0;
        while (i < 0) {
            if (i2 == 65536) {
                b.m("Ukuran keluaran tidak terbaca");
                return null;
            }
            int i3 = adbInputStream.read(bArr, i2, 65536 - i2);
            if (i3 <= 0) {
                b.m("Keluaran terputus");
                return null;
            }
            int i4 = i3 + i2;
            while (i2 < i4) {
                if (bArr[i2] == 10) {
                    i = i2;
                    break;
                }
                i2++;
            }
            i2 = i4;
        }
        int i5 = Integer.parseInt(new String(bArr, 0, i, StandardCharsets.US_ASCII).trim());
        byte[] bArr2 = new byte[i5];
        int iMin = Math.min(i5, (i2 - i) - 1);
        System.arraycopy(bArr, i + 1, bArr2, 0, iMin);
        while (iMin < i5) {
            int i6 = adbInputStream.read(bArr2, iMin, i5 - iMin);
            if (i6 <= 0) {
                b.m("Keluaran terputus");
                return null;
            }
            iMin += i6;
        }
        return bArr2;
    }

    static String readCommandOutput(java.io.InputStream adbInputStream, String marker) throws IOException {
        byte[] bytes = marker.getBytes(StandardCharsets.US_ASCII);
        byte[] bArrCopyOf = new byte[4096];
        int iE = -1;
        int i = 0;
        while (true) {
            if (i == bArrCopyOf.length) {
                bArrCopyOf = Arrays.copyOf(bArrCopyOf, i * 2);
            }
            int i2 = adbInputStream.read(bArrCopyOf, i, bArrCopyOf.length - i);
            if (i2 > 0) {
                int iMax = Math.max(0, (i - bytes.length) + 1);
                i += i2;
                if (iE < 0) {
                    iE = e(bArrCopyOf, i, iMax, bytes);
                }
                if (iE >= 0 && e(bArrCopyOf, i, bytes.length + iE, new byte[]{10}) >= 0) {
                    break;
                }
            } else {
                break;
            }
        }
        return new String(bArrCopyOf, 0, i, StandardCharsets.UTF_8);
    }

    @Override // defpackage.ShellBackend
    public final int a() {
        return 2;
    }

    static iu parseCommandResult(String output, String marker) {
        if (output == null) return new iu(iu.UNKNOWN, "");
        java.util.regex.Matcher parsed = java.util.regex.Pattern.compile(
                "(?s)^(.*)\\r?\\n" + java.util.regex.Pattern.quote(marker)
                        + "([0-9]{1,3})\\r?\\n$").matcher(output);
        if (!parsed.matches()) return new iu(iu.UNKNOWN, "");
        int status = Integer.parseInt(parsed.group(2));
        if (status > 255) return new iu(iu.UNKNOWN, "");
        String content = parsed.group(1);
        if (content.endsWith("\n")) content = content.substring(0, content.length() - 1);
        if (content.endsWith("\r")) content = content.substring(0, content.length() - 1);
        return new iu(status, content);
    }

    interface CommandStream extends AutoCloseable {
        java.io.InputStream input() throws Exception;
        @Override void close() throws Exception;
    }

    interface StreamOpener {
        CommandStream open(String command) throws Exception;
    }

    static iu executeCommand(boolean connected, String command, StreamOpener opener) {
        if (!connected) return new iu(iu.UNAVAILABLE, "");
        String marker = "__GUARLY_EXIT_" + java.util.UUID.randomUUID().toString().replace("-", "") + "__";
        CommandStream stream = null;
        try {
            // An attempted stream open may already have dispatched the shell
            // command. A missing result is unknown, not a safe retry.
            stream = opener.open("shell:(" + command + "); printf '\\n"
                    + marker + "%s\\n' \"$?\"");
            iu result = parseCommandResult(readCommandOutput(stream.input(), marker), marker);
            if (result.b == iu.UNKNOWN)
                com.example.data.logs.AppLogStore.warn("shell", "Resposta ADB sem confirmação de execução");
            return result;
        } catch (Exception | LinkageError failure) {
            com.example.data.logs.AppLogStore.warn("shell", "Transporte ADB interrompido: " + failure.getClass().getSimpleName());
            return new iu(iu.UNKNOWN, "");
        } finally {
            if (stream != null) {
                try { stream.close(); }
                catch (Exception | LinkageError ignored) {
                    // A complete exit marker remains authoritative even if
                    // closing the transport afterwards fails.
                }
            }
        }
    }

    @Override // defpackage.ShellBackend
    public final iu b(String str) {
        try {
            ZayonAdbConnectionManager manager = ZayonAdbConnectionManager.getInstance(this.a);
            return executeCommand(manager.isConnectionEstablished(), str, command -> {
                final AdbStream stream = manager.openStream(command);
                return new CommandStream() {
                    @Override public java.io.InputStream input() throws Exception { return stream.openInputStream(); }
                    @Override public void close() throws Exception { stream.close(); }
                };
            });
        } catch (Exception | LinkageError failure) {
            // No stream has been attempted outside executeCommand().
            return new iu(iu.UNAVAILABLE, "");
        }
    }

    @Override // defpackage.ShellBackend
    public final byte[] c(String str) {
        try {
            ZayonAdbConnectionManager adbManager = ZayonAdbConnectionManager.getInstance(this.a);
            if (!adbManager.isConnectionEstablished()) {
                b.m("ADB belum tersambung");
                return null;
            }
            AdbStream adbStreamOpenStream = adbManager.openStream("exec:".concat(d60.f("3c7e5027e64e0f75fe14d41ad35dd2ffba9c95d28ec5b0956092538e5ccc3226010377") + str + ") > $f 2>/dev/null; wc -c < $f; cat $f; rm -f $f"));
            try {
                byte[] bArrF = f(adbStreamOpenStream.openInputStream());
                adbStreamOpenStream.close();
                return bArrF;
            } catch (Throwable th) {
                if (adbStreamOpenStream != null) {
                    try {
                        adbStreamOpenStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                }
                throw th;
            }
        } catch (Throwable th3) {
            throw sneakyThrow(th3);
        }
    }

    @Override // defpackage.ShellBackend
    public final ShellProcessHandle d(String str, ShellLineCallback bc1Var, Runnable runnable) {
        try {
            ZayonAdbConnectionManager adbManager = ZayonAdbConnectionManager.getInstance(this.a);
            if (!adbManager.isConnectionEstablished()) {
                b.m("ADB belum tersambung");
                return null;
            }
            AdbStream adbStreamOpenStream = adbManager.openStream("shell:(" + str + "); echo __ZEC__$?");
            Thread thread = new Thread(new a5(20, adbStreamOpenStream.openInputStream(), new b4(bc1Var, 1, adbStreamOpenStream), runnable), "zayon-adb-stream");
            thread.setDaemon(true);
            thread.start();
            return new ku0(adbStreamOpenStream);
        } catch (Throwable th) {
            throw sneakyThrow(th);
        }
    }
}
