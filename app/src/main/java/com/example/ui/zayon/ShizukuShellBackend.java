package com.example.ui.zayon;

import java.io.IOException;
import java.lang.reflect.Method;
import rikka.shizuku.Shizuku;

public final class ShizukuShellBackend implements ShellBackend {
    public static Process e(String str) throws Exception {
        Method declaredMethod = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
        declaredMethod.setAccessible(true);
        return (Process) declaredMethod.invoke(null, new String[]{"sh", "-c", str}, null, null);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException sneakyThrow(Throwable t) throws T {
        throw (T) t;
    }

    @Override // defpackage.ShellBackend
    public final int a() {
        return 3;
    }

    @Override // defpackage.ShellBackend
    public final iu b(String str) {
        try {
            Process processE = e(str);
            if (processE == null) {
                com.example.data.logs.AppLogStore.warn("shell", "Processo remoto Shizuku indisponível");
                return new iu(-1, "");
            }
            return ws2.g(processE);
        } catch (Exception e) {
            com.example.data.logs.AppLogStore.warn("shell", "Falha no transporte Shizuku: " + e.getClass().getSimpleName());
            return new iu(-1, "");
        }
    }

    @Override // defpackage.ShellBackend
    public final byte[] c(String str) {
        try {
            Process processE = e(str);
            if (processE != null) {
                try {
                    processE.getOutputStream().close();
                } catch (IOException unused) {
                }
                return ws2.h(processE);
            }
            b.m("newProcess null");
            return null;
        } catch (Throwable th) {
            throw sneakyThrow(th);
        }
    }

    /** Read-only process evidence has no input. Each remote stream getter
     * is a separate Binder operation. Merge diagnostics into the evidence
     * stream so unexpected errors fail parsing instead of being discarded. */
    ShellProcessHandle openProcessProbe(String command, ShellLineCallback lines, Runnable end) throws Exception {
        Process probe = e("exec </dev/null 2>&1; " + command);
        if (probe == null) return null;
        try {
            return ws2.streamOutput(probe, lines, end);
        } catch (RuntimeException | LinkageError failure) {
            try { probe.destroy(); } catch (RuntimeException ignored) {}
            throw failure;
        }
    }

    @Override // defpackage.ShellBackend
    public final ShellProcessHandle d(String str, ShellLineCallback bc1Var, Runnable runnable) {
        try {
            Process processE = e(str);
            if (processE != null) {
                try {
                    processE.getOutputStream().close();
                } catch (IOException unused) {
                }
                return ws2.i(processE, bc1Var, runnable);
            }
            b.m("newProcess null");
            return null;
        } catch (Throwable th) {
            throw sneakyThrow(th);
        }
    }
}
