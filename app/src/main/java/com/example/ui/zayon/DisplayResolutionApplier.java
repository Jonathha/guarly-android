package com.example.ui.zayon;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.example.data.logs.AppLogStore;
import com.zayon.optimize.overlay.ResolutionManager$RevertReceiver;
import com.zayon.optimize.overlay.OverlayService;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

public abstract class DisplayResolutionApplier {
    public static final String a = "/data/local/tmp/".concat(d60.f("2022062ce9651c3fe124d00ede00c2bcb9db"));
    public static final String b = "/data/local/tmp/".concat(d60.f("2022062ce9651c3fe124d00ede00c2bcbada8b"));
    public static final Handler c = new Handler(Looper.getMainLooper());
    public static final ExecutorService d = Executors.newSingleThreadExecutor(new MergedThreadFactory(1));
    public static volatile boolean e;
    public static boolean f;

    private static final Object OPERATIONS = new Object();
    // One shell-call worker. A lost Binder/stream must not strand the UI or
    // allow a second command to overtake an uncertain mutation.
    private static final ThreadPoolExecutor SHELL_CALLS = new ThreadPoolExecutor(
            1, 1, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), task -> {
        Thread thread = new Thread(task, "guarly-resolution-shell");
        thread.setDaemon(true);
        return thread;
    });

    private static <T> T bounded(Callable<T> task, long millis, T fallback) {
        FutureTask<T> future = new FutureTask<>(task);
        try {
            SHELL_CALLS.execute(future);
            return future.get(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            future.cancel(true);
            SHELL_CALLS.remove(future);
            Thread.currentThread().interrupt();
            return fallback;
        } catch (Exception | LinkageError failure) {
            future.cancel(true);
            SHELL_CALLS.remove(future);
            return fallback;
        }
    }

    private static boolean accessMissing(Context app) {
        return bounded(() -> !f(app), 1500L, false);
    }
    private static final String ORIGINAL = "guarly_wm_original_v1";
    public static final String PENDING = "guarly_wm_pending_v1";
    private static final String OWNER = "guarly_wm_owner";
    private static final String PRIOR = "guarly_wm_prior";
    private static final String TARGET = "guarly_wm_target";
    private static final String PRIOR_OWNED = "guarly_wm_prior_owned";
    // These keys describe temporary game ownership only; the confirmed profile
    // is a separate per-package preference and is never removed by lifecycle restore.
    private static final String GAME_OWNER = "guarly_wm_game_owner";
    private static final String GAME_PACKAGE = "guarly_wm_game_package";
    private static final String GAME_PROFILE = "guarly_wm_profile:";
    private static final Object SCOPE_LOCK = new Object();
    private static volatile GameScope desiredGame;

    public static final class GameScope {
        final String pkg, owner;
        final Object admission;
        GameScope(String pkg, String owner, Object admission) {
            this.pkg = pkg; this.owner = owner; this.admission = admission;
        }
    }

    public static boolean canMutate(GameScope scope) {
        return scope != null && desiredGame == scope
                && OverlayService.gameResolutionAccessAllowed(scope.pkg, scope.admission)
                && desiredGame == scope;
    }

    private static boolean sameScope(SharedPreferences prefs, GameScope scope) {
        return scope != null && scope.owner.equals(prefs.getString(GAME_OWNER, null))
                && scope.pkg.equals(prefs.getString(GAME_PACKAGE, null));
    }

    private static SharedPreferences.Editor clearGameScope(SharedPreferences.Editor editor) {
        return editor.remove(GAME_OWNER).remove(GAME_PACKAGE);
    }

    private static GameScope requestedScope(String owner) {
        GameScope scope = desiredGame;
        return scope != null && scope.owner.equals(owner) ? scope : null;
    }

    /** Called on authenticated foreground transitions; no shell operation on the UI thread. */
    public static void enterGameSession(Context context, String pkg, String owner) {
        if (!GfxProfileApplier.C(pkg) || owner == null || owner.isEmpty()) return;
        Context app = context.getApplicationContext();
        Object admission = OverlayService.captureGameResolutionAccess(pkg);
        if (admission == null) return;
        synchronized (SCOPE_LOCK) {
            GameScope previous = desiredGame;
            if (previous != null && previous.owner.equals(owner) && previous.pkg.equals(pkg)
                    && previous.admission == admission) return;
            GameScope scope = new GameScope(pkg, owner, admission);
            desiredGame = scope;
            d.execute(() -> {
                synchronized (OPERATIONS) {
                    safely(() -> {
                        if (!prepareGameScope(app, scope)) return false;
                        // Only the verified feature chooses whether/how to reapply a
                        // saved profile. The host still owns the journal and rollback.
                        CloudGameEffects effects = CloudGameEffects.orNull();
                        return effects != null && effects.applySavedResolutionProfile(
                                app, scope, saved(i(app), GAME_PROFILE + scope.pkg));
                    });
                }
            });
        }
    }

    /** Ignore stale callbacks from old controllers; restore owned state, not the saved preference. */
    public static void leaveGameSession(Context context, String owner) {
        if (owner == null) return;
        synchronized (SCOPE_LOCK) {
            GameScope scope = requestedScope(owner);
            if (scope != null) endScope(context.getApplicationContext(), scope);
        }
    }

    /** Host cleanup survives exceptions in the cloud panel's own close callback. */
    public static void endHostGameSession(Context context, Object admission) {
        if (admission == null) return;
        synchronized (SCOPE_LOCK) {
            GameScope scope = desiredGame;
            if (scope != null && scope.admission == admission) endScope(context.getApplicationContext(), scope);
        }
    }

    // The lifecycle lock serializes task submission, never waits for a shell.
    private static void endScope(Context app, GameScope scope) {
        desiredGame = null;
        d.execute(() -> {
            synchronized (OPERATIONS) {
                SharedPreferences prefs = i(app);
                if (sameScope(prefs, scope)) restoreGameScope(app);
            }
        });
    }

    private static boolean restoreGameScope(Context app) {
        boolean restored = resetInternal(app);
        if (!needsRecovery(app)) clearGameScope(i(app).edit()).commit();
        if (!restored) AppLogStore.warn("gamespace", "Restauração de resolução da sessão não confirmada");
        return restored;
    }

    private static boolean prepareGameScope(Context app, GameScope scope) {
        if (!canMutate(scope)) return false;
        SharedPreferences prefs = i(app);
        if (!sameScope(prefs, scope)) {
            // Do not overwrite another session's actual settings or unfinished
            // preview. The existing ORIGINAL and rollback guards resolve them.
            if (needsRecovery(app) && !restoreGameScope(app)) return false;
            if (!canMutate(scope)) return false;
            return prefs.edit().putString(GAME_OWNER, scope.owner).putString(GAME_PACKAGE, scope.pkg).commit();
        }
        return true;
    }

    /** Game-bound preview/confirmation. The exact existing transaction remains the authority. */
    public static void previewGame(int w, int h, int dpi, String previewOwner, String sessionOwner,
                                   dt0 callback, Context context) {
        Context app = context.getApplicationContext();
        GameScope scope = requestedScope(sessionOwner);
        if (scope == null || previewOwner == null || previewOwner.isEmpty()) { h(callback, false, false); return; }
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> prepareGameScope(app, scope)
                        && applyInternal(app, w, h, dpi, previewOwner, false, scope));
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    public static void confirmGamePreview(Context context, String previewOwner, String sessionOwner, dt0 callback) {
        Context app = context.getApplicationContext();
        GameScope scope = requestedScope(sessionOwner);
        if (scope == null) { h(callback, false, false); return; }
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> canMutate(scope) && sameScope(i(app), scope)
                        && confirmInternal(app, previewOwner, scope.pkg, scope, () -> CloudGameEffects.orNull() != null));
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    public static void resetGameResolution(Context context, String sessionOwner, dt0 callback) {
        Context app = context.getApplicationContext();
        GameScope scope = requestedScope(sessionOwner);
        if (scope == null) { h(callback, false, false); return; }
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> prepareGameScope(app, scope) && resetInternal(app)
                        && i(app).edit().remove(GAME_PROFILE + scope.pkg).commit());
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    static { SHELL_CALLS.allowCoreThreadTimeOut(true); }
    private static final ArrayList<Runnable> recoveryCallbacks = new ArrayList<>();
    private static boolean recoveryQueued;
    private static volatile String livePreview; // only the serialized process owns this marker

    public static int[] a(Context context) {
        SharedPreferences sharedPreferencesI = i(context);
        if (sharedPreferencesI.getBoolean("applied", false)) {
            String pending = sharedPreferencesI.getString(PENDING, null);
            if (pending != null && !pending.equals(livePreview)) return null;
            int w = sharedPreferencesI.getInt("applied_w", 0), h = sharedPreferencesI.getInt("applied_h", 0);
            int dpi = sharedPreferencesI.getInt("applied_dpi", 0);
            if (w > 0 && h > 0 && dpi > 0) return new int[]{w, h, dpi};
        }
        return null;
    }

    public static void b(Context context) { recover(context, null); }

    public static void recover(Context context, Runnable completion) {
        Context app = context.getApplicationContext();
        synchronized (DisplayResolutionApplier.class) {
            if (completion != null) recoveryCallbacks.add(completion);
            if (recoveryQueued) return;
            recoveryQueued = true;
        }
        d.execute(() -> {
            try {
                synchronized (OPERATIONS) {
                    if (!e) {
                        bounded(() -> {
                            if (!e) {
                                PrivilegeManager.e(app).b(new cg0(3, app));
                                e = true;
                            }
                            return true;
                        }, 3000L, false);
                    }
                    safely(() -> reconcileInternal(app));
                }
            } finally {
                ArrayList<Runnable> callbacks;
                synchronized (DisplayResolutionApplier.class) {
                    recoveryQueued = false;
                    callbacks = new ArrayList<>(recoveryCallbacks);
                    recoveryCallbacks.clear();
                }
                for (Runnable callback : callbacks) {
                    try { callback.run(); } catch (RuntimeException ignored) {}
                }
            }
        });
    }

    public static String c(String str, String str2, String str3, String str4) {
        String strN = pj.n("pidof ", str3, " >/dev/null");
        return n(str, str2, new String[]{"echo $$ > ".concat(str2), pj.n("i=0; while [ $i -lt 20 ] && ! ", strN, "; do sleep 3; i=$((i+1)); done"), "while ! " + strN + " && ps -A -o NAME= 2>/dev/null | grep -q '^" + str3 + ":'; do sleep 3; done", "while :; do", "  sleep 3", pj.n("  ", strN, " && continue"), "  sleep 3", pj.n("  ", strN, " || break"), "done", str4, "rm -f " + str2 + " " + str});
    }

    public static String d(String str, String str2) {
        StringBuilder sb = new StringBuilder("[ -f ");
        sb.append(str2);
        sb.append(" ] && p=$(cat ");
        sb.append(str2);
        sb.append(") && case \"$(tr '\\0' ' ' 2>/dev/null < /proc/$p/cmdline)\" in *");
        return pj.o(sb, str, "*) true;; *) false;; esac");
    }

    public static String e(Context context, String str, String str2, String str3, boolean z) {
        String packageName = context.getPackageName();
        String strN = z ? pj.n("  i=0; while [ $i -lt 30 ]; do sleep 2; pidof ", packageName, " >/dev/null || break 2; i=$((i+1)); done") : "  sleep 10";
        return n(str, str2, new String[]{"echo $$ > " + str2, "A=" + context.getApplicationInfo().sourceDir, "while :; do", "  if [ ! -f \"$A\" ]; then", "    P=", pj.n("    for i in 1 2 3; do sleep 3; P=$(pm path ", packageName, " 2>/dev/null | head -n 1 | cut -d: -f2); [ -n \"$P\" ] && break; done"), "    if [ -n \"$P\" ]; then A=$P; else break; fi", "  fi", strN, "done", str3, "rm -f " + str2 + " " + str});
    }

    public static boolean f(Context context) {
        ShellBackend dc1VarN = PrivilegeManager.e(context).n();
        return dc1VarN != null && dc1VarN.a() >= 1;
    }

    public static String g(String str, String str2) {
        StringBuilder sb = new StringBuilder("if ");
        sb.append(d(str, str2));
        sb.append("; then kill $p 2>/dev/null; pkill -P $p 2>/dev/null; fi ; rm -f ");
        sb.append(str2);
        return pj.o(sb, " ", str);
    }

    public static void h(dt0 dt0Var, boolean z, boolean z2) {
        if (dt0Var != null) {
            c.post(() -> dt0Var.e(z, z2));
        }
    }

    public static SharedPreferences i(Context context) {
        return context.getApplicationContext().getSharedPreferences("zayon_resolution", 0);
    }

    public static boolean needsRecovery(Context context) {
        SharedPreferences prefs = i(context);
        return prefs.getBoolean("applied", false) || prefs.contains(PENDING);
    }

    public static void j(Context context, dt0 callback) {
        Context app = context.getApplicationContext();
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                String pkg = i(app).getString(GAME_PACKAGE, null);
                ok = resetInternal(app);
                if (ok && pkg != null) ok = i(app).edit().remove(GAME_PROFILE + pkg).commit();
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    public static boolean k(Context context) {
        synchronized (OPERATIONS) { return resetInternal(context.getApplicationContext()); }
    }

    public static void l(int w, int h, int dpi, dt0 callback, Context context, boolean permanent) {
        applyAsync(w, h, dpi, permanent ? "" : UUID.randomUUID().toString(), callback, context, permanent);
    }

    // The UI supplies an owner unique to its preview. Old overlay callbacks cannot affect
    // a subsequent controller's trial, even after a service recreation.
    public static void preview(int w, int h, int dpi, String owner, dt0 callback, Context context) {
        if (owner == null || owner.isEmpty()) {
            h(callback, false, false);
            return;
        }
        applyAsync(w, h, dpi, owner, callback, context, false);
    }

    private static void applyAsync(int w, int h, int dpi, String owner, dt0 callback, Context context, boolean permanent) {
        Context app = context.getApplicationContext();
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> applyInternal(app, w, h, dpi, owner, permanent));
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    public static void confirmPreview(Context context, String owner, dt0 callback) {
        Context app = context.getApplicationContext();
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> confirmInternal(app, owner, null, null, () -> CloudGameEffects.orNull() != null));
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    public static void revertPreview(Context context, String owner, dt0 callback) {
        Context app = context.getApplicationContext();
        d.execute(() -> {
            boolean ok;
            synchronized (OPERATIONS) {
                ok = safely(() -> {
                    SharedPreferences prefs = i(app);
                    if (!prefs.contains(PENDING)) return true;
                    if (owner == null || !owner.equals(prefs.getString(OWNER, null))) return false;
                    return rollback(app);
                });
            }
            h(callback, ok, !ok && accessMissing(app));
        });
    }

    private interface Operation { boolean run(); }

    private static boolean safely(Operation operation) {
        try {
            return operation.run();
        } catch (RuntimeException | LinkageError failure) {
            AppLogStore.warn("gamespace", "Falha na transação de resolução", failure);
            return false;
        }
    }

    public static final class Read {
        final ShellBackend backend;
        public final ResolutionShellState state;
        Read(ShellBackend backend, ResolutionShellState state) { this.backend = backend; this.state = state; }
    }

    private static ResolutionShellState read(ShellBackend backend) {
        try {
            iu result = command(backend, ResolutionShellState.QUERY, 5000L);
            return result != null && result.a() ? ResolutionShellState.parse(result.a) : null;
        } catch (RuntimeException | LinkageError failure) {
            return null;
        }
    }

    // Querying is read-only and may select another available transport. Once selected,
    // dispatch each mutation on that transport only (an unknown response may have run).
    public static Read read(Context context) {
        ArrayList<?> backends = bounded(() -> PrivilegeManager.e(context).c(), 3000L, new ArrayList<>());
        for (Object entry : backends) {
            ShellBackend backend = (ShellBackend) entry;
            ResolutionShellState state = read(backend);
            if (state != null) return new Read(backend, state);
        }
        AppLogStore.warn("gamespace", "Resolução/DPI não puderam ser consultados");
        return null;
    }

    private static iu command(ShellBackend backend, String command, long timeoutMs) {
        return bounded(() -> backend.b(command), timeoutMs, new iu(iu.UNKNOWN, ""));
    }

    private static boolean execute(ShellBackend backend, String command) {
        return execute(backend, command, 5000L);
    }

    private static boolean execute(ShellBackend backend, String command, long timeoutMs) {
        iu result = command(backend, command, timeoutMs);
        return result != null && result.a();
    }

    private static String shellQuote(String value) { return "'" + value.replace("'", "'\\''") + "'"; }

    private static String path(String token) {
        if (token == null || !token.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Invalid resolution transaction");
        return "/data/local/tmp/guarly-resolution-" + token;
    }

    private static String cleanup(String path) {
        return "rm -f " + path + ".ready " + path + ".result " + path + ".result.tmp "
                + path + ".dirty " + path + ".actual " + path + ".boot " + path + ".identity " + path + ".cancelled "
                + path + ".confirmed " + path + ".rollback.result";
    }

    /**
     * Detached worker owns both mutation and the abandoned-preview fallback. The fallback
     * cannot race the two wm writes: it is part of the same worker and starts only after
     * they return. The app's existing 8-second UI timer is unchanged. This extra fallback
     * is for process loss; a confirmed/cancelled marker cannot be claimed by the worker.
     */
    private static String startCommand(Context context, String token, ResolutionShellState prior,
                                       ResolutionShellState target, ResolutionShellState original) {
        String p = path(token);
        String body = "echo $$ > " + p + ".ready; "
                + "{ id -u; id -Z 2>/dev/null || echo; (set -- $(sed 's/^.*) //' /proc/$$/stat 2>/dev/null); printf '%s\\n%s\\n' \"${20}\" \"$3\"); } > " + p + ".identity; rc=1; "
                + "if ! mv " + p + ".pending " + p + ".executing 2>/dev/null; then rm -f " + p + ".ready; exit 1; fi; "
                + "if " + prior.guardMatch() + " && : > " + p + ".dirty; then "
                + target.command() + "; rc=$?; { " + ResolutionShellState.QUERY + "; } > " + p + ".actual; fi; "
                + "mv " + p + ".executing " + p + ".pending || exit 1; "
                + "printf '%s\\n' \"$rc\" > " + p + ".result.tmp && mv " + p + ".result.tmp " + p + ".result; "
                + "sleep 20; if mv " + p + ".pending " + p + ".rolling 2>/dev/null; then "
                + "if [ -f " + p + ".dirty ] && [ -s " + p + ".actual ] && "
                + "CURRENT=$(" + ResolutionShellState.QUERY + ") && [ \"$CURRENT\" = \"$(cat " + p + ".actual)\" ] && "
                + "printf '%s\\n' \"$CURRENT\" | grep -Eq " + shellQuote("^[[:space:]]*Physical size:[[:space:]]*" + prior.physicalWidth + "x" + prior.physicalHeight + "[[:space:]]*$") + " && "
                + "printf '%s\\n' \"$CURRENT\" | grep -Eq " + shellQuote("^[[:space:]]*Physical density:[[:space:]]*" + prior.physicalDensity + "[[:space:]]*$") + "; then "
                + "if [ ! -f " + shellQuote(context.getApplicationInfo().sourceDir) + " ] && PKGS=$(pm list packages "
                + shellQuote(context.getPackageName()) + " 2>/dev/null) && [ -z \"$PKGS\" ]; then "
                + original.restoreCommand() + " && " + original.guardMatch()
                + "; else " + prior.restoreCommand() + " && " + prior.guardMatch() + "; fi; rr=ATTEMPT:$?; "
                + "else rr=SKIPPED; fi; printf '%s\\n' \"$rr\" > " + p + ".rollback.result; "
                + "rm -f " + p + ".rolling; fi";
        return "umask 022; settings get global boot_count > " + p + ".boot 2>/dev/null; : > " + p + ".pending && { "
                + "if command -v setsid >/dev/null 2>&1; then (setsid sh -c " + shellQuote(body)
                + " </dev/null >/dev/null 2>&1 &); else (nohup sh -c " + shellQuote(body)
                + " </dev/null >/dev/null 2>&1 &); fi; } && "
                + "i=0; while [ ! -f " + p + ".result ] && [ \"$i\" -lt 150 ]; do sleep 0.1; i=$((i+1)); done; "
                + "[ -f " + p + ".result ] && [ \"$(cat " + p + ".result)\" = 0 ] && [ -f " + p + ".pending ]";
    }

    // A revert must not write while the detached mutation or its fallback is still
    // running. Atomically take the pending marker if the worker has finished its writes.
    // If it has already claimed rollback, wait briefly for that write to finish.
    private static String cancelCommand(String token) {
        String p = path(token);
        return "mv " + p + ".pending " + p + ".cancelled 2>/dev/null || :; "
                + "if [ -f " + p + ".executing ] || [ -f " + p + ".rolling ]; then "
                + "dead=0; old=$(cat " + p + ".boot 2>/dev/null); now=$(settings get global boot_count 2>/dev/null); "
                + "case \"$old:$now\" in *[!0-9:]*|:*|*:) :;; *) [ \"$old\" = \"$now\" ] || dead=1;; esac; "
                + "pid=$(cat " + p + ".ready 2>/dev/null); case \"$pid\" in ''|*[!0-9]*) :;; *) "
                + "start=$(sed -n '3p' " + p + ".identity 2>/dev/null); pgid=$(sed -n '4p' " + p + ".identity 2>/dev/null); "
                + "current=$(set -- $(sed 's/^.*) //' /proc/$pid/stat 2>/dev/null); printf '%s' \"${20}\"); "
                + "if [ -n \"$pgid\" ] && [ \"$pgid\" = \"$pid\" ]; then "
                + "case \"$start:$current\" in *[!0-9:]*|:*|*:) :;; *) [ \"$start\" = \"$current\" ] || dead=1;; esac; "
                + "owner=$(sed -n '1p' " + p + ".identity 2>/dev/null); domain=$(sed -n '2p' " + p + ".identity 2>/dev/null); "
                + "if [ -n \"$owner\" ] && [ -n \"$domain\" ] && [ \"$owner\" = \"$(id -u)\" ] && [ \"$domain\" = \"$(id -Z 2>/dev/null)\" ] "
                + "&& ! kill -0 \"$pid\" 2>/dev/null && PIDS=$(ps -A -o PID=,PGID= 2>/dev/null) "
                + "&& printf '%s\\n' \"$PIDS\" | grep -Eq \"^[[:space:]]*$$[[:space:]]+[0-9]+[[:space:]]*$\" "
                + "&& ! printf '%s\\n' \"$PIDS\" | grep -Eq \"^[[:space:]]*($pid[[:space:]]+[0-9]+|[0-9]+[[:space:]]+$pid)[[:space:]]*$\"; then dead=1; fi; fi;; esac; "
                + "if [ \"$dead\" = 1 ]; then mv " + p + ".executing " + p + ".cancelled 2>/dev/null || :; "
                + "rm -f " + p + ".rolling; fi; fi; "
                + "i=0; while [ -f " + p + ".rolling ] && [ \"$i\" -lt 30 ]; do sleep 0.1; i=$((i+1)); done; "
                + "[ ! -f " + p + ".executing ] && [ ! -f " + p + ".pending ] && [ ! -f " + p + ".rolling ]";
    }

    private static ResolutionShellState saved(SharedPreferences prefs, String key) {
        return ResolutionShellState.decode(prefs.getString(key, null));
    }

    public static boolean isOwned(SharedPreferences prefs, ResolutionShellState observed) {
        return prefs.getBoolean("applied", false) && observed.matchesMetrics(
                prefs.getInt("applied_w", 0), prefs.getInt("applied_h", 0), prefs.getInt("applied_dpi", 0));
    }

    public static ResolutionShellState original(SharedPreferences prefs, ResolutionShellState observed, boolean owned) {
        if (!owned) return observed;
        ResolutionShellState exact = saved(prefs, ORIGINAL);
        if (exact != null) return exact;
        // Legacy versions stored only the effective portrait-oriented base snapshot.
        // Recover its effective values, resetting only fields equal to current physical.
        int w = prefs.getInt("base_w", 0), h = prefs.getInt("base_h", 0), dpi = prefs.getInt("base_dpi", 0);
        if (w <= 0 || h <= 0 || dpi <= 0) return null;
        if (observed.physicalWidth > observed.physicalHeight) {
            int swap = w; w = h; h = swap;
        }
        return observed.target(w, h, dpi);
    }

    private static SharedPreferences.Editor metrics(SharedPreferences.Editor editor, boolean owned, ResolutionShellState state) {
        editor.putBoolean("applied", owned);
        if (owned && state != null) editor.putInt("applied_w", state.width).putInt("applied_h", state.height).putInt("applied_dpi", state.density);
        else editor.remove("applied_w").remove("applied_h").remove("applied_dpi");
        return editor;
    }

    private static SharedPreferences.Editor cacheBase(SharedPreferences.Editor editor, ResolutionShellState original) {
        return editor.putInt("base_w", Math.min(original.width, original.height))
                .putInt("base_h", Math.max(original.width, original.height))
                .putInt("base_dpi", original.density).putInt("base_ver", 2);
    }

    private static SharedPreferences.Editor clearPending(SharedPreferences.Editor editor) {
        return editor.remove(PENDING).remove(OWNER).remove(PRIOR).remove(TARGET).remove(PRIOR_OWNED);
    }

    private static void showState(Context context, boolean owned, ResolutionShellState state) {
        try {
            if (owned) m(context, state.width, state.height, state.density);
            else {
                NotificationManager manager = (NotificationManager) context.getSystemService(NotificationManager.class);
                if (manager != null) manager.cancel(4301);
            }
        } catch (RuntimeException ignored) {
            // Notification permission is independent of the verified display state.
        }
    }

    private static boolean armPermanentGuard(Context context, ShellBackend backend,
                                             ResolutionShellState state, ResolutionShellState original) {
        if (state.matches(original)) return execute(backend, g(a, b));
        // Preserve the existing uninstall protection but restore only if the app-owned
        // settings are still present (do not overwrite an unrelated external change).
        String restore = "if " + state.guardMatch() + "; then " + original.restoreCommand() + "; fi";
        String start = e(context, a, b, restore, false);
        return execute(backend, start + " && { i=0; while [ ! -s " + b
                + " ]; do [ \"$i\" -lt 20 ] || exit 1; sleep 0.1; i=$((i+1)); done; }");
    }

    private static boolean applyInternal(Context context, int w, int h, int dpi, String owner, boolean permanent) {
        return applyInternal(context, w, h, dpi, owner, permanent, null);
    }

    private static boolean applyInternal(Context context, int w, int h, int dpi, String owner, boolean permanent,
                                         GameScope scope) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.applyResolution(context, w, h, dpi, owner, permanent, scope, null);
    }

    private static boolean transact(Context context, Read before, ResolutionShellState original,
                                    ResolutionShellState target, String owner, boolean permanent, boolean owned) {
        return transactInternal(context, before, original, target, owner, permanent, owned, null, null);
    }

    /** New writes require the verified generation throughout the transaction. Restoration uses
     * the private overload above and can always undo an earlier persisted transaction. */
    public static boolean transactWithAdmission(Context context, Read before, ResolutionShellState original,
                                    ResolutionShellState target, String owner, boolean permanent, boolean owned,
                                    GameScope scope, BooleanSupplier admission) {
        return transactInternal(context, before, original, target, owner, permanent, owned,
                scope, java.util.Objects.requireNonNull(admission));
    }

    private static boolean operationAllowed(GameScope scope, BooleanSupplier admission) {
        return (scope == null || canMutate(scope)) && (admission == null || admission.getAsBoolean());
    }

    private static boolean transactInternal(Context context, Read before, ResolutionShellState original,
                                    ResolutionShellState target, String owner, boolean permanent, boolean owned,
                                    GameScope scope, BooleanSupplier admission) {
        if (!operationAllowed(scope, admission)) return false;
        SharedPreferences prefs = i(context);
        if (!before.state.samePhysical(original) || !before.state.samePhysical(target)) return false;
        String token = UUID.randomUUID().toString().replace("-", "");
        // Durable BEFORE any write. A crash even between size and DPI retains the exact
        // rollback snapshot, independently of the UI's remembered selection.
        SharedPreferences.Editor journal = cacheBase(metrics(prefs.edit(), owned, before.state), original)
                .putString(ORIGINAL, original.encode()).putString(PENDING, token)
                .putString(OWNER, owner).putString(PRIOR, before.state.encode())
                .putString(TARGET, target.encode()).putBoolean(PRIOR_OWNED, owned);
        if (!journal.commit()) return false;
        livePreview = token;
        try {
            if (!operationAllowed(scope, admission)) {
                rollback(context);
                return false;
            }
            boolean dispatched = execute(before.backend, startCommand(context, token, before.state, target, original), 18000L);
            ResolutionShellState after = read(before.backend);
            if (!dispatched || after == null || !after.matches(target) || !execute(before.backend, "[ -f " + path(token) + ".pending ]")
                    || !operationAllowed(scope, admission)) {
                AppLogStore.warn("gamespace", "Resolução/DPI não confirmados; restaurando estado anterior");
                rollback(context);
                return false;
            }
            // A successful shell status alone is not proof. This marker+exact readback is.
            boolean applied = !after.matches(original);
            if (!metrics(prefs.edit(), applied, after).commit()) {
                rollback(context);
                return false;
            }
            showState(context, applied, after);
            if (permanent) return confirmInternal(context, owner, null, scope, admission);
            AppLogStore.milestone("gamespace", "Prévia de resolução/DPI confirmada: " + after.width + "x" + after.height + " / " + after.density);
            return true;
        } catch (RuntimeException | LinkageError failure) {
            livePreview = null;
            safely(() -> rollback(context));
            throw failure;
        }
    }

    private static boolean confirmInternal(Context context, String owner, String gamePackage, GameScope scope,
                                           BooleanSupplier admission) {
        if (scope != null && !canMutate(scope)) { rollback(context); return false; }
        SharedPreferences prefs = i(context);
        String token = prefs.getString(PENDING, null);
        if (token == null || owner == null || !owner.equals(prefs.getString(OWNER, null))
                || !token.equals(livePreview)) return false;
        if (!operationAllowed(scope, admission)) { rollback(context); return false; }
        ResolutionShellState target = saved(prefs, TARGET), original = saved(prefs, ORIGINAL);
        Read current = read(context);
        if (current == null || target == null || original == null || !current.state.matches(target)
                || !operationAllowed(scope, admission)) {
            rollback(context);
            return false;
        }
        String p = path(token);
        if (!execute(current.backend, "mv " + p + ".pending " + p + ".confirmed 2>/dev/null")) {
            rollback(context);
            return false;
        }
        // The marker is ours; the fallback may no longer take it.
        ResolutionShellState confirmed = read(current.backend);
        if (confirmed == null || !confirmed.matches(target) || !operationAllowed(scope, admission)
                || !armPermanentGuard(context, current.backend, target, original)) {
            rollback(context);
            return false;
        }
        ResolutionShellState committedState = read(current.backend);
        if (committedState == null || !committedState.matches(target) || !operationAllowed(scope, admission)) {
            rollback(context);
            return false;
        }
        boolean owned = !target.matches(original);
        SharedPreferences.Editor editor = clearPending(metrics(prefs.edit(), owned, target));
        if (!owned) editor.remove(ORIGINAL);
        if (gamePackage != null) {
            if (owned) editor.putString(GAME_PROFILE + gamePackage, target.encode());
            else editor.remove(GAME_PROFILE + gamePackage);
        }
        if (!editor.commit()) {
            rollback(context);
            return false;
        }
        livePreview = null;
        execute(current.backend, cleanup(p));
        showState(context, owned, target);
        AppLogStore.milestone("gamespace", "Resolução/DPI mantidos: " + target.width + "x" + target.height + " / " + target.density);
        return true;
    }

    public static boolean rollback(Context context) {
        SharedPreferences prefs = i(context);
        String token = prefs.getString(PENDING, null);
        if (token == null) return true;
        ResolutionShellState prior = saved(prefs, PRIOR), original = saved(prefs, ORIGINAL);
        if (prior == null || original == null) return false;
        Read current = read(context);
        if (current == null || !execute(current.backend, cancelCommand(token))) {
            livePreview = null; // durable recovery remains for the next access/boot.
            return false;
        }
        String p = path(token);
        ResolutionShellState observed = read(current.backend);
        if (observed == null) { livePreview = null; return false; }
        // The detached worker's dirty marker proves whether it entered mutation.
        // If the pre-write comparison failed, a concurrent external change must not
        // be overwritten by a rollback of a command that never started.
        iu changed = command(current.backend, "if [ -f " + p + ".dirty ]; then echo CHANGED; else echo UNCHANGED; fi", 5000L);
        if (changed == null || !changed.a() || changed.a == null) { livePreview = null; return false; }
        String evidence = changed.a.trim();
        boolean priorOwned = prefs.getBoolean(PRIOR_OWNED, false);
        if ("UNCHANGED".equals(evidence) && !observed.matches(prior)) {
            // No actual write. Relinquish stale ownership without changing external state.
            if (!execute(current.backend, g(a, b))) { livePreview = null; return false; }
            if (!clearPending(cacheBase(metrics(prefs.edit(), false, observed), observed)).remove(ORIGINAL).commit()) return false;
            livePreview = null;
            execute(current.backend, cleanup(p));
            showState(context, false, observed);
            return false;
        }
        if (!"CHANGED".equals(evidence) && !"UNCHANGED".equals(evidence)) { livePreview = null; return false; }
        if (!observed.matches(prior)) {
            if (!observed.samePhysical(prior)) {
                livePreview = null;
                AppLogStore.warn("gamespace", "A tela física mudou durante a prévia; recuperação preservada");
                return false;
            }
            // If a complete post-write snapshot exists, distinguish external drift
            // from the app's own partial or clamped write.
            iu written = command(current.backend, "cat " + p + ".actual", 5000L);
            ResolutionShellState expected = written != null && written.a() ? ResolutionShellState.parse(written.a) : null;
            if (expected == null) {
                ResolutionShellState requested = saved(prefs, TARGET);
                boolean known = requested != null && (observed.matches(requested)
                        || (observed.width == requested.width && observed.height == requested.height && observed.density == prior.density)
                        || (observed.width == prior.width && observed.height == prior.height && observed.density == requested.density));
                if (!known) {
                    livePreview = null;
                    AppLogStore.warn("gamespace", "Estado após interrupção de resolução desconhecido; recuperação preservada");
                    return false;
                }
            }
            if (expected != null && !observed.matches(expected)) {
                // The fallback itself may have restored only one of the two fields.
                // Its explicit failed-result marker plus a known intermediate state
                // distinguishes that case from an unrelated external alteration.
                iu fallback = command(current.backend, "cat " + p + ".rollback.result", 5000L);
                boolean partialFallback = fallback != null && fallback.a() && fallback.a != null
                        && fallback.a.trim().matches("ATTEMPT:[1-9][0-9]*")
                        && ((observed.width == prior.width && observed.height == prior.height)
                            || (observed.width == expected.width && observed.height == expected.height))
                        && (observed.density == prior.density || observed.density == expected.density);
                if (!partialFallback) {
                    if (!execute(current.backend, g(a, b))) { livePreview = null; return false; }
                    if (!clearPending(cacheBase(metrics(prefs.edit(), false, observed), observed)).remove(ORIGINAL).commit()) return false;
                    livePreview = null;
                    execute(current.backend, cleanup(p));
                    showState(context, false, observed);
                    return false;
                }
            }
            boolean restored = execute(current.backend, prior.restoreCommand());
            observed = read(current.backend);
            if (!restored || observed == null || !observed.matches(prior)) {
                livePreview = null;
                AppLogStore.warn("gamespace", "Restauração de resolução/DPI não confirmada; recuperação preservada");
                return false;
            }
        }
        if (!armPermanentGuard(context, current.backend, priorOwned ? prior : original, original)) {
            livePreview = null;
            return false;
        }
        SharedPreferences.Editor editor = clearPending(metrics(prefs.edit(), priorOwned, prior));
        if (!priorOwned) editor.remove(ORIGINAL);
        if (!editor.commit()) { livePreview = null; return false; }
        livePreview = null;
        execute(current.backend, cleanup(p));
        showState(context, priorOwned, prior);
        AppLogStore.milestone("gamespace", "Resolução/DPI anteriores restaurados");
        return true;
    }

    private static boolean resetInternal(Context context) {
        return safely(() -> {
            SharedPreferences prefs = i(context);
            if (prefs.contains(PENDING) && !rollback(context)) return false;
            if (!prefs.getBoolean("applied", false)) return true;
            Read before = read(context);
            if (before == null) return false;
            boolean owned = isOwned(prefs, before.state);
            if (!owned) {
                // The app no longer owns the actual state; don't erase an external override.
                ResolutionShellState oldOriginal = saved(prefs, ORIGINAL);
                return relinquish(context, before) && before.state.matches(oldOriginal);
            }
            ResolutionShellState original = original(prefs, before.state, true);
            if (original == null) return false;
            return transact(context, before, original, original, "", true, true);
        });
    }

    private static boolean relinquish(Context context, Read current) {
        if (!execute(current.backend, g(a, b))) return false;
        if (!cacheBase(metrics(i(context).edit(), false, current.state), current.state).remove(ORIGINAL).commit()) return false;
        showState(context, false, current.state);
        return true;
    }

    private static boolean reconcileInternal(Context context) {
        SharedPreferences prefs = i(context);
        GameScope scope = desiredGame;
        if (prefs.contains(GAME_OWNER) && (!sameScope(prefs, scope) || !canMutate(scope))) {
            // After process death or exit no authorised controller owns this
            // display override. Restore only from the durable original state.
            return restoreGameScope(context);
        }
        if (prefs.contains(PENDING)) {
            String token = prefs.getString(PENDING, null);
            if (token != null && token.equals(livePreview)) {
                ResolutionShellState target = saved(prefs, TARGET);
                Read current = read(context);
                if (current == null) return false;
                if (target != null && current.state.matches(target)
                        && execute(current.backend, "[ -f " + path(token) + ".pending ]")) return true;
                // The safety fallback may already have run or another actor changed the display.
                livePreview = null;
            }
            return rollback(context); // abandoned preview or interrupted apply/reset
        }
        Read current = read(context);
        if (current == null) return false;
        if (!prefs.getBoolean("applied", false)) {
            return cacheBase(prefs.edit(), current.state).remove(ORIGINAL).commit();
        }
        if (!isOwned(prefs, current.state)) return relinquish(context, current);
        ResolutionShellState original = original(prefs, current.state, true);
        if (original != null && !current.state.samePhysical(original)) return relinquish(context, current);
        if (original == null || !cacheBase(prefs.edit(), original).putString(ORIGINAL, original.encode()).commit()) return false;
        if (!armPermanentGuard(context, current.backend, current.state, original)) return false;
        showState(context, true, current.state);
        return true;
    }

    public static void m(Context context, int i, int i2, int i3) {
        NotificationManager notificationManager = (NotificationManager) context.getSystemService(NotificationManager.class);
        if (notificationManager == null) {
            return;
        }
        Context contextN = ee2.n(context);
        if (notificationManager.getNotificationChannel("zayon_resolusi") == null) {
            notificationManager.createNotificationChannel(new NotificationChannel("zayon_resolusi", contextN.getString(com.example.R.string.mo_res_notif_channel), 2));
        }
        PendingIntent broadcast = PendingIntent.getBroadcast(context, 0, new Intent(context, (Class<?>) ResolutionManager$RevertReceiver.class).setAction("com.zayon.optimize.overlay.RES_REVERT"), 201326592);
        try {
            SimpleNotificationBuilder pi0Var = new SimpleNotificationBuilder(context, "zayon_resolusi");
            pi0Var.u.icon = com.example.R.drawable.ic_zayon_mark;
            pi0Var.e = SimpleNotificationBuilder.c(contextN.getString(com.example.R.string.mo_res_notif_title));
            pi0Var.f = SimpleNotificationBuilder.c(i + " × " + i2 + " · " + i3 + " dpi");
            pi0Var.d(2, true);
            pi0Var.v = true;
            pi0Var.a(0, broadcast, contextN.getString(com.example.R.string.mo_res_notif_revert));
            notificationManager.notify(4301, pi0Var.b());
        } catch (RuntimeException unused) {
        }
    }

    public static String n(String str, String str2, String[] strArr) {
        StringBuilder sb = new StringBuilder("printf '%s\\n'");
        for (String str3 : strArr) {
            sb.append(' ');
            sb.append("'" + str3.replace("'", "'\\''") + "'");
        }
        sb.append(" > ");
        sb.append(str);
        StringBuilder sb2 = new StringBuilder("if command -v setsid >/dev/null 2>&1; then (setsid sh ");
        sb2.append(str);
        return g(str, str2) + " ; " + ((Object) sb) + " && " + b60.o(sb2, " </dev/null >/dev/null 2>&1 &); else (nohup sh ", str, " </dev/null >/dev/null 2>&1 &); fi");
    }
}
