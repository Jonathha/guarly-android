package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** One explicitly requested force-stop. A late, uncertain command cannot stop a newer launch. */
public final class GameSpaceRestartStop {
    private static final Object LOCK = new Object();
    private static String active;
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), task -> {
        Thread thread = new Thread(task, "guarly-explicit-restart");
        thread.setDaemon(true);
        return thread;
    });
    // Marker cleanup is best-effort after proven completion/cancellation and durable
    // journal clear, never on an uncertain operation and never delaying a launch.
    private static final ThreadPoolExecutor CLEANUP = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> {
        Thread thread = new Thread(task, "guarly-restart-cleanup");
        thread.setDaemon(true);
        return thread;
    });
    static { WORKER.allowCoreThreadTimeOut(true); }
    private GameSpaceRestartStop() {}

    private static void cleanup(Context context, String token) {
        try {
            CLEANUP.execute(() -> {
                try {
                    ShellBackend backend = PrivilegeManager.e(context).n();
                    String p = path(token);
                    if (backend != null) backend.b("rm -f " + p + ".allow " + p + ".executing "
                            + p + ".done " + p + ".done.tmp " + p + ".cancelled");
                } catch (RuntimeException | LinkageError ignored) {}
            });
        } catch (RejectedExecutionException ignored) {}
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences("guarly_pending_restart", 0);
    }

    private static boolean valid(String pkg) {
        return pkg != null && pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    public static boolean pending(Context context, String pkg) {
        return valid(pkg) && prefs(context).contains(pkg);
    }

    private static String path(String token) {
        if (token == null || !token.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Invalid restart token");
        return "/data/local/tmp/guarly-restart-" + token;
    }

    static String prepare(String token) {
        String p = path(token);
        return "B=$(settings get global boot_count 2>/dev/null); case \"$B\" in ''|*[!0-9]*) B=unknown;; esac; "
                + ": > " + p + ".allow && printf 'BOOT:%s\\n' \"$B\"";
    }

    // Cleanup of the old graphics guard belongs to the same atomically claimed operation.
    static String dispatch(String token, String pkg, int uid, String cleanup) {
        if (!valid(pkg) || uid < 0) throw new IllegalArgumentException("Invalid restart target");
        String p = path(token);
        return "if mv " + p + ".allow " + p + ".executing 2>/dev/null; then "
                + cleanup + "; am force-stop --user " + (uid / 100000) + " " + pkg + "; rc=$?; "
                + "printf '%s\\n' \"$rc\" > " + p + ".done.tmp && mv " + p + ".done.tmp " + p + ".done "
                + "&& printf '\\n__GUARLY_RESTART_DONE_" + token + "__:%s\\n' \"$rc\"; exit \"$rc\"; "
                + "else exit 125; fi";
    }

    static String reconcileCommand(String token, String boot) {
        String p = path(token);
        String reboot = boot.matches("[0-9]+")
                ? "B=$(settings get global boot_count 2>/dev/null); case \"$B\" in ''|*[!0-9]*) :;; *) "
                    + "if [ \"$B\" != '" + boot + "' ]; then echo REBOOT; exit; fi;; esac; "
                : "";
        return "if [ -f " + p + ".done ]; then printf 'DONE:%s\\n' \"$(cat " + p + ".done)\"; exit; fi; "
                + "if mv " + p + ".allow " + p + ".cancelled 2>/dev/null || [ -f " + p + ".cancelled ]; then echo CANCELLED; exit; fi; "
                + reboot + "echo WAIT";
    }

    private static boolean clear(Context context, String pkg, String record) {
        synchronized (LOCK) {
            SharedPreferences preferences = prefs(context);
            return record.equals(preferences.getString(pkg, null)) && preferences.edit().remove(pkg).commit();
        }
    }

    /** Called only on the bounded preflight worker. Positive marker evidence, never absence. */
    static boolean matchesToken(String record, String expectedToken) {
        if (expectedToken == null) return true;
        if (record == null) return false;
        String[] fields = record.split(":", -1);
        return fields.length >= 2 && expectedToken.equals(fields[1]);
    }

    static boolean reconcile(Context context, String pkg) {
        return reconcile(context, pkg, null);
    }

    private static boolean reconcile(Context context, String pkg, String expectedToken) {
        if (!valid(pkg)) return false;
        String record;
        synchronized (LOCK) {
            record = prefs(context).getString(pkg, null);
            if (record == null || !matchesToken(record, expectedToken)) return true;
            String[] fields = record.split(":", -1);
            if (fields.length < 2 || !fields[1].matches("[a-f0-9]{32}")) return false;
            if ("PREPARE".equals(fields[0])) {
                // Dispatch is forbidden until the durable phase changes. No live
                // preparation owner means no mutation could have been sent.
                if (fields[1].equals(active) || !clear(context, pkg, record)) return false;
                cleanup(context, fields[1]);
                return true;
            }
        }
        String[] fields = record.split(":", -1);
        if (fields.length != 3 || !"DISPATCH".equals(fields[0])
                || !fields[2].matches("[0-9]+|unknown")) return false;
        try {
            // This command only reads completion or atomically cancels an unclaimed
            // allow marker, so fallback to another accessible transport is harmless.
            iu result = PrivilegeManager.e(context).l(reconcileCommand(fields[1], fields[2]));
            if (result == null || !result.a() || result.a == null) return false;
            String evidence = result.a.trim();
            boolean done = evidence.matches("DONE:[0-9]{1,3}") && Integer.parseInt(evidence.substring(5)) <= 255;
            if ("CANCELLED".equals(evidence) || "REBOOT".equals(evidence) || done) {
                boolean cleared = clear(context, pkg, record);
                if (cleared) cleanup(context, fields[1]);
                return cleared || !pending(context, pkg);
            }
        } catch (RuntimeException | LinkageError ignored) {}
        return false;
    }

    public static iu stop(Context context, String pkg, String cleanup, BooleanSupplier authorized, long timeoutMs) {
        Context app = context.getApplicationContext();
        if (!valid(pkg) || !authorized.getAsBoolean()) return new iu(iu.UNAVAILABLE, "");
        String token = UUID.randomUUID().toString().replace("-", "");
        String prepared = "PREPARE:" + token;
        synchronized (LOCK) {
            if (active != null || pending(app, pkg)) return new iu(iu.UNKNOWN, "");
            if (!prefs(app).edit().putString(pkg, prepared).commit()) return new iu(iu.UNAVAILABLE, "");
            active = token;
        }
        AtomicBoolean allowed = new AtomicBoolean(true);
        FutureTask<iu> task = new FutureTask<>(() -> {
            String record = prepared;
            boolean dispatched = false;
            try {
                if (!allowed.get() || !authorized.getAsBoolean()) return new iu(iu.UNAVAILABLE, "");
                final int uid;
                try { uid = app.getPackageManager().getApplicationInfo(pkg, 0).uid; }
                catch (PackageManager.NameNotFoundException | RuntimeException failure) { return new iu(iu.UNAVAILABLE, ""); }
                ShellBackend backend = PrivilegeManager.e(app).n();
                if (backend == null) return new iu(iu.UNAVAILABLE, "");
                iu allowedMarker = backend.b(prepare(token));
                if (allowedMarker == null || !allowedMarker.a() || allowedMarker.a == null
                        || !allowedMarker.a.trim().matches("BOOT:([0-9]+|unknown)")
                        || !allowed.get() || !authorized.getAsBoolean()) return new iu(iu.UNAVAILABLE, "");
                record = "DISPATCH:" + token + ":" + allowedMarker.a.trim().substring(5);
                synchronized (LOCK) {
                    if (!prepared.equals(prefs(app).getString(pkg, null))
                            || !allowed.get() || !authorized.getAsBoolean()) return new iu(iu.UNAVAILABLE, "");
                    if (!prefs(app).edit().putString(pkg, record).commit()) return new iu(iu.UNAVAILABLE, "");
                    dispatched = true;
                }
                // Exactly one selected transport. No undisclosed replay if its command
                // status is lost. A timeout leaves the shell marker/journal for recovery.
                if (!allowed.get() || !authorized.getAsBoolean()) {
                    // The one dispatch has not been attempted, so clearing this token
                    // cannot race any future force-stop command.
                    if (clear(app, pkg, record)) cleanup(app, token);
                    return new iu(iu.UNAVAILABLE, "");
                }
                iu result = backend.b(dispatch(token, pkg, uid, cleanup));
                if (result != null && result.b >= 0 && result.b <= 255 && result.a != null) {
                    String marker = "__GUARLY_RESTART_DONE_" + token + "__:" + result.b;
                    for (String line : result.a.split("\\r?\\n")) {
                        if (marker.equals(line.trim())) {
                            if (clear(app, pkg, record)) cleanup(app, token);
                            return result;
                        }
                    }
                }
                return new iu(iu.UNKNOWN, "");
            } catch (RuntimeException | LinkageError failure) {
                return new iu(dispatched ? iu.UNKNOWN : iu.UNAVAILABLE, "");
            } finally {
                synchronized (LOCK) {
                    if (!dispatched) {
                        clear(app, pkg, prepared);
                        // A late prepare may have written allow after a timeout cleared
                        // the journal. This UUID never dispatched, so prune it now too.
                        cleanup(app, token);
                    }
                    if (token.equals(active)) active = null;
                }
            }
        });
        try {
            WORKER.execute(task);
            return task.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (RejectedExecutionException rejected) {
            synchronized (LOCK) {
                if (clear(app, pkg, prepared)) cleanup(app, token);
                if (token.equals(active)) active = null;
            }
            return new iu(iu.UNAVAILABLE, "");
        } catch (Exception ignored) {}
        // Do not interrupt a dispatched mutation, and do not launch on uncertainty.
        // If the worker is still preparing, it will observe this before dispatch.
        allowed.set(false);
        synchronized (LOCK) {
            // The durable phase transition and this cancellation use the same lock.
            // If still PREPARE, no dispatch was authorized; the worker now sees
            // allowed=false/record removed before it can enter DISPATCH.
            if (prepared.equals(prefs(app).getString(pkg, null)) && clear(app, pkg, prepared)) {
                cleanup(app, token);
            }
        }
        // If the backend is slow before claiming allow, try to cancel that marker
        // immediately without delaying the UI or dispatching another stop.
        try { CLEANUP.execute(() -> reconcile(app, pkg, token)); }
        catch (RejectedExecutionException ignored) {}
        return new iu(iu.UNKNOWN, "");
    }
}
