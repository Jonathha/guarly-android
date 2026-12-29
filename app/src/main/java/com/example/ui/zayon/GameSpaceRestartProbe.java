package com.example.ui.zayon;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import com.example.data.logs.AppLogStore;
import java.util.ArrayList;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Read-only, bounded process evidence for the existing graphical-restart choice. */
public final class GameSpaceRestartProbe {
    public enum Result { RUNNING, STOPPED, UNKNOWN, PENDING_RESTART }
    private static final String STATUS = "__GUARLY_RESTART_STATUS__:";
    private static final long TIMEOUT_MS = 8_000L;
    // One Binder open/close may remain blocked after its bounded callback.
    // A second read-only probe can still progress. The total workers and
    // pending requests remain bounded; cancellation removes queued work.
    private static final ThreadPoolExecutor WORKER = newWorker();
    static ThreadPoolExecutor newWorker() {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(1), task -> {
            Thread thread = new Thread(task, "guarly-restart-check");
            thread.setDaemon(true);
            return thread;
        });
        worker.allowCoreThreadTimeOut(true);
        return worker;
    }

    interface StreamOpener {
        ShellProcessHandle open(String command, ShellLineCallback lines, Runnable end) throws Exception;
    }
    private interface Probe {
        Result run(Consumer<Result> proof);
    }

    private GameSpaceRestartProbe() {}

    public static Request start(Context context, String pkg, Handler main, Consumer<Result> callback) {
        Context app = context.getApplicationContext();
        return start(main, WORKER, TIMEOUT_MS, proof -> queryAuthorized(app, pkg, TIMEOUT_MS, proof, true), callback);
    }

    /** Current package/process evidence for the overlay death observer. This
     * never recovers a restart journal, changes a setting or reconnects ADB. */
    public static Request confirmCurrentProcess(Context context, String pkg, Handler main, Consumer<Result> callback) {
        Context app = context.getApplicationContext();
        return start(main, WORKER, TIMEOUT_MS, proof -> queryAuthorized(app, pkg, TIMEOUT_MS, proof, false), callback);
    }

    static Request start(String pkg, int uid, Handler main, StreamOpener opener, Executor worker,
                         long timeoutMs, Consumer<Result> callback) {
        return start(main, worker, timeoutMs, proof -> query(pkg, uid, true, opener, timeoutMs, proof), callback);
    }

    private static Request start(Handler main, Executor worker, long timeoutMs, Probe operation,
                                 Consumer<Result> callback) {
        Request request = new Request(main, callback, worker);
        request.task = new FutureTask<>(() -> {
            Result result;
            try {
                // A complete process record is delivered BEFORE potentially blocking
                // transport cleanup. The watchdog must not turn valid proof into UNKNOWN.
                result = operation.run(proof -> main.post(() -> request.finish(proof, false)));
            } catch (Exception | LinkageError error) {
                // Shizuku's backend can rethrow a checked reflection/IO failure
                // without declaring it. FutureTask otherwise swallows it and
                // leaves only the full watchdog timeout.
                AppLogStore.warn("gamespace", "Consulta de processo interrompida", error);
                result = Result.UNKNOWN;
            }
            Result completed = result;
            main.post(() -> request.finish(completed, false));
            return null;
        });
        request.watchdog = () -> {
            AppLogStore.warn("gamespace", "Consulta de processo excedeu o tempo limite");
            request.finish(Result.UNKNOWN, true);
        };
        main.postDelayed(request.watchdog, timeoutMs);
        try {
            worker.execute(request.task);
        } catch (RejectedExecutionException error) {
            main.post(() -> request.finish(Result.UNKNOWN, true));
        }
        return request;
    }

    public static final class Request {
        private final Handler main;
        private final Consumer<Result> callback;
        private final Executor worker;
        private final AtomicBoolean done = new AtomicBoolean();
        private FutureTask<?> task;
        private Runnable watchdog;

        private Request(Handler main, Consumer<Result> callback, Executor worker) {
            this.main = main;
            this.callback = callback;
            this.worker = worker;
        }

        private void cancelTask() {
            task.cancel(true);
            if (worker instanceof ThreadPoolExecutor) ((ThreadPoolExecutor) worker).remove(task);
        }

        private void finish(Result result, boolean interruptWorker) {
            if (!done.compareAndSet(false, true)) return;
            main.removeCallbacks(watchdog);
            if (interruptWorker) cancelTask();
            callback.accept(result);
        }

        /** Dismiss this attempt silently when its Activity leaves the foreground. */
        public void cancel() {
            if (!done.compareAndSet(false, true)) return;
            main.removeCallbacks(watchdog);
            cancelTask();
        }
    }

    private static final class Identity {
        final int uid;
        final boolean unique;
        Identity(int uid, boolean unique) { this.uid = uid; this.unique = unique; }
    }

    private static Identity packageIdentity(Context context, String pkg) {
        if (!validPackage(pkg)) return null;
        try {
            // The selected package belongs to the caller's Android user/profile.
            // Shared/unknown UIDs require the independent AMS package association.
            PackageManager pm = context.getPackageManager();
            int uid = pm.getApplicationInfo(pkg, 0).uid;
            String[] packages = pm.getPackagesForUid(uid);
            return new Identity(uid, packages != null && packages.length == 1 && pkg.equals(packages[0]));
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            return null;
        }
    }

    static Result queryAuthorized(Context context, String pkg, long timeoutMs, Consumer<Result> proof,
                                  boolean recoverRestart) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        if (recoverRestart && GameSpaceRestartStop.pending(context, pkg) && !GameSpaceRestartStop.reconcile(context, pkg)) {
            AppLogStore.warn("gamespace", "Reinício anterior ainda não confirmado; nova abertura aguardando recuperação");
            return Result.PENDING_RESTART;
        }
        Identity identity = packageIdentity(context, pkg);
        if (identity == null || identity.uid < 0) {
            AppLogStore.warn("gamespace", "UID do jogo não identificado; estado do processo não confirmado");
            return Result.UNKNOWN;
        }
        PrivilegeManager privileges = PrivilegeManager.e(context);
        // ADB validation can wait behind a connection attempt. Do not put
        // that wait in front of an already authorized root/Shizuku stream.
        ArrayList<ShellBackend> backends = privileges.directBackends();
        AtomicBoolean anyOpened = new AtomicBoolean(false);
        boolean triedAdb = false;
        for (int i = 0; i <= backends.size(); i++) {
            if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadline) return Result.UNKNOWN;
            ShellBackend backend;
            if (i < backends.size()) {
                backend = backends.get(i);
            } else {
                if (!privileges.g.d()) break;
                triedAdb = true;
                backend = privileges.f;
            }
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0 || Thread.currentThread().isInterrupted()) return Result.UNKNOWN;
            // Another already-connected backend may independently provide read-only proof.
            boolean hasFallback = i + 1 < backends.size() || (i < backends.size() && privileges.g.h);
            long budget = hasFallback ? Math.min(remaining, 5000L) : remaining;
            Result result = query(pkg, identity.uid, identity.unique, (command, lines, end) -> {
                if (recoverRestart) AppLogStore.milestone("gamespace", "Abrindo consulta de processo via "
                        + (backend == privileges.e ? "Shizuku" : backend == privileges.d ? "Root" : "ADB"));
                ShellProcessHandle handle = backend == privileges.e
                        ? privileges.e.openProcessProbe(command, lines, end)
                        : backend.d(command, lines, end);
                if (recoverRestart && handle != null) AppLogStore.milestone("gamespace", "Fluxo da consulta de processo aberto");
                if (handle != null) anyOpened.set(true);
                return handle;
            }, budget, proof);
            if (result != Result.UNKNOWN) return result;
        }
        if (recoverRestart && !Thread.currentThread().isInterrupted()) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining > 0 && backends.isEmpty() && !triedAdb) {
                return query(pkg, identity.uid, identity.unique, privileges::p, remaining, proof);
            }
            // Existing PrivilegeManager.p() also heals stale ADB after all stream
            // opens failed. Do not re-open a live stream merely for an unknown result.
            if (remaining > 0 && !anyOpened.get() && privileges.f()) {
                remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                if (remaining > 0) return query(pkg, identity.uid, identity.unique, privileges.f::d, remaining, proof);
            }
        }
        return Result.UNKNOWN;
    }

    /** Same bounded read-only proof for the existing post-choice graphics worker. */
    public static Result queryBlocking(Context context, String pkg, long timeoutMs) {
        if (timeoutMs <= 0) return Result.UNKNOWN;
        AtomicReference<Result> result = new AtomicReference<>();
        CountDownLatch completed = new CountDownLatch(1);
        Consumer<Result> publish = value -> {
            if (result.compareAndSet(null, value)) completed.countDown();
        };
        FutureTask<Void> task = new FutureTask<>(() -> {
            try {
                publish.accept(queryAuthorized(context.getApplicationContext(), pkg, timeoutMs, publish, true));
            } catch (Exception | LinkageError error) {
                publish.accept(Result.UNKNOWN);
            }
            return null;
        });
        try {
            WORKER.execute(task);
            if (completed.await(timeoutMs, TimeUnit.MILLISECONDS)) return result.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RejectedExecutionException ignored) {}
        task.cancel(true);
        WORKER.remove(task);
        return Result.UNKNOWN;
    }

    private static boolean validPackage(String pkg) {
        return pkg != null && pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    /**
     * Process table can establish RUNNING, not absence. When it has no matching
     * package+UID (e.g. OEM process visibility/short names), the ActivityManager
     * package-filtered all-known-processes dump provides an independent proof.
     * Only matching numeric UIDs and live positive PIDs count. No process list
     * content leaves the shell: the caller sees only matching PIDs and a status.
     */
    static String command(String pkg, int uid) { return command(pkg, uid, true); }

    static String command(String pkg, int uid, boolean unique) {
        if (!validPackage(pkg) || uid < 0) return null;
        String marker = "printf '\\n" + STATUS + "%s\\n' ";
        // Android process NAME/comm may truncate a long application name.
        // Request its argv[0] as well, in one ps. Older implementations that
        // reject ARGS keep the original NAME-only route.
        String targetNames = "'"+pkg+"'|'"+pkg+"':*";
        // Do not pass the entire ps table as one printf argument. It can
        // exceed Android's per-argument limit. Keep only exact PID matches
        // and require a successful ps exit, even after partial output.
        String filter = " | while read -r p u n arg0 rest; do "
                + "if [ \"$p\" = __ps_ok ]; then echo ok; continue; fi; "
                + "case \"$p\" in ''|*[!0-9]*|0) continue;; esac; "
                + "[ \"$u\" = '" + uid + "' ] || continue; "
                + "case \"$n\" in " + targetNames + ") printf '%s\\n' \"$p\"; continue;; esac; "
                + "case \"$arg0\" in " + targetNames + ") printf '%s\\n' \"$p\";; esac; done)";
        String processTable = "P=$( { ps -A -o PID=,UID=,NAME=,ARGS= 2>/dev/null && echo __ps_ok; }" + filter + "; "
                + "case \"$P\" in *ok) :;; *) P=$( { ps -A -o PID=,UID=,NAME= 2>/dev/null && echo __ps_ok; }" + filter + ";; esac; "
                + "case \"$P\" in *ok) P=${P%ok}; if [ -n \"$P\" ]; then printf '%s\\n' \"$P\"; " + marker + "'0:ps'; exit; fi;; esac; ";
        String association = unique ? "case \"$name\" in '" + pkg + "'|'" + pkg + "':*) printf '%s\\n' \"$p\";; *) alias=$p;; esac; " : "alias=$p; ";
        return (unique ? processTable : "") + "A=$(dumpsys -t 2 activity -p '" + pkg + "' processes 2>&1); rc=$?; "
                + "if [ \"$rc\" = 0 ] && printf '%s\\n' \"$A\" | grep -Fq 'ACTIVITY MANAGER RUNNING PROCESSES (dumpsys activity processes)' "
                + "&& ! printf '%s\\n' \"$A\" | grep -Eiq '^[[:space:]]*(\\*+.*DUMP TIMEOUT|DUMP TIMEOUT|Permission (Denial|denied)|Can.t find service|Error|Exception|Unknown option|Unknown command)'; then "
                + "P=$(printf '%s\\n' \"$A\" | while IFS= read -r line; do "
                + "case \"$line\" in *'All known processes:'*) echo section; continue;; "
                + "*'Process LRU list (sorted by oom_adj'*) [ -z \"$alias\" ] || echo ambiguous; alias=; echo complete; continue;; "
                + "*'Isolated process list (sorted by uid)'*) echo ambiguous; continue;; esac; "
                + "set -f; set -- $line; case \"$1\" in '*APP*'|'*PERS*') "
                + "[ -z \"$alias\" ] || echo ambiguous; alias=; "
                + "if [ \"$2\" != UID ]; then echo ambiguous; continue; fi; "
                + "case \"$3\" in ''|*[!0-9]*) echo ambiguous; continue;; esac; "
                + "case \"$4\" in ProcessRecord\\{*) :;; *) echo ambiguous; continue;; esac; "
                + "echo record; [ \"$3\" = '" + uid + "' ] || continue; "
                + "id=${5%%/*}; p=${id%%:*}; name=${id#*:}; "
                + "case \"$p\" in ''|*[!0-9]*|0) echo ambiguous; continue;; esac; "
                + association + ";; '*APP'*|'*PERS'*) echo ambiguous;; *) "
                + "if [ -n \"$alias\" ]; then case \"$line\" in *'packageList={'*) "
                + "packs=${line#*packageList=\\{}; packs=${packs%%\\}*}; "
                + "for pkgName in $(printf '%s' \"$packs\" | tr ',' ' '); do "
                + "if [ \"$pkgName\" = '" + pkg + "' ]; then printf '%s\\n' \"$alias\"; alias=; break; fi; done;; esac; fi;; esac; done); "
                + "N=$(printf '%s\\n' \"$P\" | grep -E '^[1-9][0-9]*$'); "
                + "if [ -n \"$N\" ]; then printf '%s\\n' \"$N\"; " + marker + "'0:activity'; exit; fi; "
                + "if ! printf '%s\\n' \"$P\" | grep -Fxq ambiguous; then "
                + "if printf '%s\\n' \"$P\" | grep -Fxq complete && "
                + "printf '%s\\n' \"$A\" | grep -Eq '^[[:space:]]*mForceBackgroundCheck=(true|false)[[:space:]]*$' && "
                + "{ ! printf '%s\\n' \"$P\" | grep -Fxq section || printf '%s\\n' \"$P\" | grep -Fxq record; }; then "
                + marker + "'1:activity'; exit; fi; "
                + "if [ \"$(printf '%s\\n' \"$A\" | sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' -e '/^$/d')\" = "
                + "\"$(printf '%s\\n' 'ACTIVITY MANAGER RUNNING PROCESSES (dumpsys activity processes)' '(nothing)')\" ]; then "
                + marker + "'1:activity'; exit; fi; fi; fi; "
                + marker + "'2:unverified'";
    }

    static Result query(String pkg, int uid, StreamOpener opener, long timeoutMs) {
        return query(pkg, uid, true, opener, timeoutMs, ignored -> {});
    }

    private static Result query(String pkg, int uid, boolean unique, StreamOpener opener, long timeoutMs, Consumer<Result> proof) {
        String command = command(pkg, uid, unique);
        if (command == null) return Result.UNKNOWN;
        Output output = new Output();
        CountDownLatch completed = new CountDownLatch(1);
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        ShellProcessHandle handle = null;
        try {
            handle = opener.open(command, line -> { if (output.line(line)) completed.countDown(); }, completed::countDown);
            long remaining = deadline - System.nanoTime();
            if (handle == null || remaining <= 0 || !completed.await(remaining, TimeUnit.NANOSECONDS)) {
                AppLogStore.warn("gamespace", "Consulta de processos sem resposta conclusiva");
                return Result.UNKNOWN;
            }
            Result result = output.result();
            if (result != Result.UNKNOWN) {
                AppLogStore.milestone("gamespace", "Estado do processo confirmado por " + output.source() + (result == Result.RUNNING ? ": em execução" : ": não iniciado"));
                proof.accept(result);
            } else {
                AppLogStore.warn("gamespace", "Consulta de processos sem evidência suficiente");
            }
            return result;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return Result.UNKNOWN;
        } catch (Exception | LinkageError error) {
            AppLogStore.warn("gamespace", "Não foi possível consultar se o jogo está aberto", error);
            return Result.UNKNOWN;
        } finally {
            // Never close a remote process on the UI thread; known proof was already
            // posted. An unresponsive transport cannot delay the foreground callback.
            if (handle != null) {
                try { handle.close(); }
                catch (Exception | LinkageError error) {
                    AppLogStore.warn("gamespace", "Falha ao encerrar consulta de reinício", error);
                }
            }
        }
    }

    static Result parseOutput(String text) {
        if (text == null) return Result.UNKNOWN;
        Output output = new Output();
        for (String line : text.split("\\r?\\n")) {
            if (output.line(line)) break;
        }
        return output.result();
    }

    private static final class Output {
        private boolean pid, malformed, statusSeen;
        private int code = -1;
        private String source = "";
        synchronized boolean line(String raw) {
            if (statusSeen) return false;
            String line = raw == null ? "" : raw.trim();
            if (line.startsWith(STATUS)) {
                statusSeen = true;
                String value = line.substring(STATUS.length());
                if ("0:ps".equals(value) || "0:activity".equals(value)) {
                    code = 0;
                    source = value.substring(2);
                } else if ("1:activity".equals(value)) {
                    code = 1;
                    source = "activity";
                }
                return true;
            }
            if (!line.isEmpty()) {
                for (String item : line.split("\\s+")) {
                    try {
                        if (!item.matches("[1-9][0-9]*") || Integer.parseInt(item) <= 0) malformed = true;
                        else pid = true;
                    } catch (NumberFormatException error) { malformed = true; }
                }
            }
            return false;
        }
        synchronized String source() { return source; }
        synchronized Result result() {
            if (!statusSeen || malformed) return Result.UNKNOWN;
            if (code == 0 && pid) return Result.RUNNING;
            if (code == 1 && !pid) return Result.STOPPED;
            return Result.UNKNOWN;
        }
    }
}
