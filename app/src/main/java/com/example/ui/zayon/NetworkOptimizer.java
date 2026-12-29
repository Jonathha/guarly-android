package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/uh0.smali (original class name: uh0).
 *
 * Network helper of the floating panel (OverlayPanelController field "q", now network).
 * Evidence for the role, all from the smali:
 *   - SharedPreferences file "zayon_network" with the keys "scan" (boolean), "dns" (int 0..2),
 *     "dns_applied", "prev_mode" and "prev_spec";
 *   - static host table { null, "one.one.one.one", "dns.google" } indexed by the "dns" mode;
 *   - applyPrivateDns() sends ZyCore.ovCmd(8, ...) and then waits up to 8 s (0x1f40) until the active
 *     network reports Private DNS active with that host (LinkProperties.isPrivateDnsActive /
 *     getPrivateDnsServerName); on failure it restores the previous DNS and resets "dns" to 0;
 *   - restorePrivateDns() sends ZyCore.ovCmd(20, 8, ...) + ovCmd(20, 9, ...) with the saved
 *     "prev_mode" / "prev_spec" and clears the saved keys.
 *
 * Original members: a = appContext, b = prefs, c = dnsFailureCallback (th0), d = mainHandler,
 * e = workerExecutor, f = active, g = destroyed, h = appliedDnsHost, static i = DNS_HOSTS,
 * a(int) = applyPrivateDns, b() = restorePrivateDns, c() = requestSync, d() = sync.
 */
public final class NetworkOptimizer {
    // Private DNS and the scan guard are device-global, not tied to a Java
    // helper instance. Serialize the old and replacement overlay workers.
    private static final Object EFFECT_LOCK = new Object();
    private volatile BooleanSupplier ownerCheck = () -> true;
    private volatile BooleanSupplier accessCheck = () -> true;
    public final Context appContext;
    public final SharedPreferences prefs;
    public final DnsFailureCallback dnsFailureCallback;
    public final Handler mainHandler = new Handler(Looper.getMainLooper());
    public final ExecutorService workerExecutor = Executors.newSingleThreadExecutor(new MergedThreadFactory(0));
    /** Set by OverlayPanelController / lk0 together with the panel on/off state (smali field f, volatile). */
    public volatile boolean active;
    /** Set by OverlayPanelController / OverlayService on shutdown (smali field g, volatile). */
    public volatile boolean destroyed;
    /** Host of the Private DNS currently confirmed on the active network (smali field h). */
    public String appliedDnsHost;

    public NetworkOptimizer(Context context, DnsFailureCallback th0Var) {
        Context applicationContext = context.getApplicationContext();
        this.appContext = applicationContext;
        this.prefs = applicationContext.getSharedPreferences("zayon_network", 0);
        this.dnsFailureCallback = th0Var;
    }

    public void setOwnerCheck(BooleanSupplier ownerCheck) {
        this.ownerCheck = java.util.Objects.requireNonNull(ownerCheck);
    }

    public void setAccessCheck(BooleanSupplier accessCheck) {
        this.accessCheck = java.util.Objects.requireNonNull(accessCheck);
    }

    public boolean ownsEffects() { return ownerCheck.getAsBoolean(); }

    static boolean confirmationCancelled(boolean active, boolean destroyed, boolean ownsEffects) {
        return !active || destroyed || !ownsEffects;
    }

    public boolean confirmationCancelled() {
        return confirmationCancelled(active && accessCheck.getAsBoolean(), destroyed, ownsEffects());
    }

    /** Original method a(int). */
    public final void applyPrivateDns(int mode) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.applyPrivateDns(this, mode);
    }

    /** Compatibility delegate; bounded active-network polling belongs to the cloud. */
    public static boolean awaitConfirmation(BooleanSupplier confirmed, BooleanSupplier destroyed,
                                            LongSupplier uptimeMillis, LongConsumer sleep) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.awaitNetworkConfirmation(confirmed, destroyed, uptimeMillis, sleep);
    }

    /** Original method b(). */
    public final void restorePrivateDns() {
        if (!ownsEffects()) return;
        this.appliedDnsHost = null;
        SharedPreferences sharedPreferences = this.prefs;
        if (sharedPreferences.getBoolean("dns_applied", false)) {
            PrivilegeManager v1Instance = PrivilegeManager.e(this.appContext);
            if (v1Instance.n() == null) {
                com.example.data.logs.AppLogStore.warn("network", "Restauração de DNS privado aguarda acesso shell");
                return;
            }
            if (!EffectRecovery.restore(v1Instance, sharedPreferences, "prev_spec", "global private_dns_specifier", "null|[A-Za-z0-9.-]{1,253}")
                    || !EffectRecovery.restore(v1Instance, sharedPreferences, "prev_mode", "global private_dns_mode", "null|off|opportunistic|hostname")) {
                // Keep the backup marker on any failed restore, including a
                // positive shell exit code, so later cleanup can retry.
                com.example.data.logs.AppLogStore.warn("network", "Restauração de DNS privado não confirmada");
                return;
            }
            sharedPreferences.edit().remove("dns_applied").remove("prev_mode").remove("prev_spec").commit();
        }
    }

    /** Original method c(): queues NetworkOptimizerSyncRunnable(this, 1) on the worker executor. */
    public final void requestSync() {
        if (this.destroyed) {
            return;
        }
        try {
            this.workerExecutor.execute(new NetworkOptimizerSyncRunnable(this, 1));
        } catch (RuntimeException unused) {
        }
    }

    /** Restore-only entry, valid without a downloaded module or active KEY. */
    public void restoreNetworkEffects() {
        synchronized (EFFECT_LOCK) {
            if (!ownsEffects()) return;
            uv0.q(this.appContext, "net");
            restorePrivateDns();
        }
    }

    /** The settings are global; a per-instance monitor cannot serialize replacement panels. */
    public final void sync() {
        synchronized (EFFECT_LOCK) {
            if (!ownsEffects()) return;
            CloudGameEffects effects = CloudGameEffects.orNull();
            if (effects == null || confirmationCancelled()) {
                restoreNetworkEffects();
                return;
            }
            effects.syncNetwork(this);
        }
    }
}
