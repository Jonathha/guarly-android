package com.zayon.optimize.core;

import android.content.Context;
import com.example.cloud.ui.CloudNativeLibraries;
import java.io.File;
import com.example.ui.zayon.ew0;
import com.example.ui.zayon.t70;
import com.example.ui.zayon.PrivilegeManager;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Guarly native-core interface for initialization, device state, licensing,
 * balance and feature operations.
 *
 * Native methods are implemented in protected cloud-native libzycore.so
 * (arm64-v8a); keep their
 * signatures and the package name compatible with the native library.
 * Initialization retains the existing version fallback and Integrity context.
 * Historical reconstruction details are preserved in the repository history.
 */
public final class ZyCore {
    public static volatile boolean a;
    private static boolean initializing;
    private static String loadedToken;
    private static Throwable startupFailure;
    public static volatile Context b;

    public static native int balance();

    public static native int balanceState();

    public static native String billingAccountId();

    public static String bootIdShell() {
        Context context = b;
        if (context == null) {
            return "";
        }
        PrivilegeManager v1VarE = PrivilegeManager.e(context);
        if (!v1VarE.d()) {
            return "";
        }
        FutureTask futureTask = new FutureTask(new t70(1, v1VarE));
        Thread thread = new Thread(futureTask, "zayon-bootid");
        thread.setDaemon(true);
        thread.start();
        try {
            return (String) futureTask.get(3L, TimeUnit.SECONDS);
        } catch (Exception unused) {
            return "";
        }
    }

    private static native String cachedPlayerId();

    public static native int checkin();

    public static native int[] economy();

    public static native boolean featureActive(int i);

    public static native int featureContinue(int i);

    public static native int[] featureInfo(int i);

    public static native int featureOpen(int i, String str);

    public static native boolean featurePaid(int i);

    public static native String featurePermit(int i);

    public static native String fetchConfig();

    public static native String fixTouchCmd(String str, int i, int i2);

    public static native String fixTouchUndo(String str, String str2, String str3, int i, int i2, int i3);

    public static native String gfxPremiumCmd(int i, int i2, int i3);

    private static native void init(Context context, String str, String str2);

    public static native int[] levelInfo();

    public static native String ovCmd(int i, int i2, int i3, int i4, String str, String str2);

    public static native boolean overlayStats(String str);

    public static native boolean ping();

    public static native String[] plan();

    public static String playerId() {
        return cachedPlayerId();
    }

    public static native boolean premium();

    public static native boolean premiumVerified();

    public static native int premiumVerify(String str, String str2);

    public static native int refreshBalance(boolean z);

    public static native String[] restriction();

    public static synchronized void start(Context context, Runnable runnable) {
        String str;
        if (startupFailure != null) {
            throw new IllegalStateException("Inicialização anterior do motor falhou", startupFailure);
        }
        String token = CloudNativeLibraries.verifiedModuleTokenOrNull();
        if (token == null || CloudNativeLibraries.moduleIdOrNull("zycore") == null
                || (loadedToken != null && !loadedToken.equals(token))) {
            throw new IllegalStateException("Motor indisponível na revisão Nuvem ativa");
        }
        if (initializing) throw new IllegalStateException("Inicialização nativa em andamento");
        if (a) {
            if (runnable != null) {
                new Thread(runnable, "zayon-id2").start();
            }
            return;
        }
        // Only the active, verified cloud generation can supply this ARM64
        // motor. Missing authorization/module/ABI is not a failed Java class
        // initializer: a later authorized generation may still start it.
        File motor = CloudNativeLibraries.libraryFileOrNull("zycore");
        if (motor == null || !token.equals(CloudNativeLibraries.verifiedModuleTokenOrNull())) {
            throw new IllegalStateException("Motor indisponível na revisão Nuvem ativa");
        }
        initializing = true;
        try {
            // JNI symbols are bound to ZyCore's own host classloader. There is
            // no APK copy to fall back to and no path supplied by feature UI.
            System.load(motor.getAbsolutePath());
            b = context.getApplicationContext();
            try {
                str = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            } catch (Exception unused) {
                str = "";
            }
            Integrity.a = context.getApplicationContext();
            String absolutePath = context.getFilesDir().getAbsolutePath();
            if (str == null) {
                str = "";
            }
            init(context, absolutePath, str);
            loadedToken = token;
            a = true;
            new Thread(new a(), "zayon-int").start();
            new Thread(new ew0(15, runnable), "zayon-id").start();
        } catch (RuntimeException | LinkageError failure) {
            // A partial JNI initialization cannot safely be retried in this process.
            // Never report success just because the old startup latch was set.
            startupFailure = failure;
            a = false;
            try { CloudNativeLibraries.reportLoadFailure("zycore"); }
            catch (RuntimeException | LinkageError ignored) { /* retain original JNI failure */ }
            throw failure;
        } finally {
            initializing = false;
        }
    }

    public static native String sync();

    public static native String[] tokenRow();

    public static native long[] vipInfo();

    public static native int vxCheck(String str, String str2);

    public static native String vxCmd(int i, int i2, int i3, int i4, String str, String str2);

    public static native void vxHint(int i);

    public static native int vxReason();

    public static native boolean vxState();

    public static void start(Context context) {
        start(context, null);
    }
}
