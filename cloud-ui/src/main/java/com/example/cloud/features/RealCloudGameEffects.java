package com.example.cloud.features;

import android.content.Context;
import android.content.SharedPreferences;
import android.app.NotificationManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import static com.example.ui.zayon.uc1.measureFramework;
import static com.example.ui.zayon.uc1.validSample;
import static com.example.ui.zayon.uc1.result;
import android.net.*;
import android.os.*;
import com.example.ui.zayon.*;
import com.zayon.optimize.core.ZyCore;
import java.util.HashSet;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import com.example.data.logs.AppLogStore;
import android.provider.Settings;
import com.example.license.GameSpaceSession;
import com.example.cloud.ui.CloudFrameRatePolicy;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Locale;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import static com.example.ui.zayon.GfxProfileApplier.*;

/** Active effects supplied by the verified cloud module. */
public final class RealCloudGameEffects implements CloudGameEffects {
    private boolean stillAuthorized() { return CloudGameEffects.orNull() == this; }

    @Override public boolean enableBatterySaver(BatterySaver owner) {
        if (owner.closed) {
            return false;
        }
        PrivilegeManager v1Instance = PrivilegeManager.e(owner.appContext);
        if (v1Instance.n() == null) {
            com.example.data.logs.AppLogStore.warn("power", "Economia de bateria indisponível: acesso shell ausente");
            return false;
        }
        String saverCommand = ZyCore.ovCmd(10, 0, 0, 0, null, null);
        if (saverCommand.isEmpty()) {
            com.example.data.logs.AppLogStore.warn("power", "Economia de bateria: comando nativo indisponível");
            return false;
        }
        if (!owner.prefs.getBoolean("applied", false)) {
            SharedPreferences.Editor editor = owner.prefs.edit().putBoolean("applied", true);
            PowerManager powerManager = (PowerManager) owner.appContext.getSystemService("power");
            if (powerManager == null || !editor.putBoolean("saver_by_us", !powerManager.isPowerSaveMode()).commit()) return false;
        }
        if (!uv0.a(owner.appContext, "hemat")) {
            com.example.data.logs.AppLogStore.warn("power", "Economia de bateria não pôde ser preparada");
            return false;
        }
        StringBuilder commands = new StringBuilder("true");
        if (owner.prefs.getBoolean("saver_by_us", false)) {
            commands.append("; ");
            commands.append(saverCommand);
        }
        if (!owner.extraCommandSent) {
            String extraCommand = ZyCore.ovCmd(11, 0, 0, 0, null, null);
            if (!extraCommand.isEmpty()) {
                commands.append("; ");
                commands.append(extraCommand);
            }
        }
        if (!stillAuthorized()) return false;
        int status = v1Instance.l(commands.toString()).b;
        if (status != 0) com.example.data.logs.AppLogStore.warn("power", "Economia de bateria não confirmada: código " + status);
        if (status < 0) {
            return false;
        }
        owner.extraCommandSent = true;
        return true;
    }
    @Override public boolean applyShowTouches(ShowTouchesHelper owner) {
        if (owner.closed) {
            return false;
        }
        PrivilegeManager v1Instance = PrivilegeManager.e(owner.appContext);
        if (v1Instance.n() == null) {
            com.example.data.logs.AppLogStore.warn("overlay", "Indicador de toques indisponível: acesso shell ausente");
            return false;
        }
        if (!owner.prefs.contains("orig")) {
            if (owner.prefs.getBoolean("applied", false)) return false;
            String original = EffectRecovery.read(v1Instance, "system show_touches", "null|[01]");
            if (original == null || !owner.prefs.edit().putString("orig", original).commit()) return false;
        }
        String command = ZyCore.ovCmd(12, 0, 0, 0, null, null);
        if (command.isEmpty()) {
            com.example.data.logs.AppLogStore.warn("overlay", "Indicador de toques: comando nativo indisponível");
            return false;
        }
        if (!owner.prefs.getBoolean("applied", false)) {
            if (!owner.prefs.edit().putBoolean("applied", true).commit()) return false;
        }
        if (!stillAuthorized()) return false;
        int status = v1Instance.l(command).b;
        if (status != 0) com.example.data.logs.AppLogStore.warn("overlay", "Indicador de toques não confirmado: código " + status);
        return status >= 0;
    }
    @Override public boolean blockNotifications(NotificationBlocker owner) {
        int filter;
        if (owner.notificationManager == null || owner.destroyed) {
            return false;
        }
        try {
            filter = Integer.parseInt(ZyCore.ovCmd(14, 0, 0, 0, null, null));
        } catch (NumberFormatException unused) {
            filter = -1;
        }
        if (filter < 0) {
            com.example.data.logs.AppLogStore.warn("overlay", "Bloqueio de notificações indisponível no motor nativo");
            return false;
        }
        if (!owner.notificationManager.isNotificationPolicyAccessGranted()) {
            String grantCommand = ZyCore.ovCmd(13, 0, 0, 0, owner.appContext.getPackageName(), null);
            if (grantCommand.isEmpty()) {
                com.example.data.logs.AppLogStore.warn("permissions", "Não foi possível preparar acesso a notificações");
                return false;
            }
            if (!stillAuthorized()) return false;
            PrivilegeManager.e(owner.appContext).l(grantCommand);
            if (!owner.notificationManager.isNotificationPolicyAccessGranted()) {
                com.example.data.logs.AppLogStore.warn("permissions", "Acesso ao bloqueio de notificações não confirmado");
                return false;
            }
        }
        synchronized (owner) {
            if (owner.destroyed) {
                return false;
            }
            try {
                if (!owner.prefs.contains("restore_to")) {
                    if (!owner.prefs.edit().putInt("restore_to", owner.notificationManager.getCurrentInterruptionFilter()).commit()) return false;
                }
                if (!stillAuthorized()) return false;
                owner.notificationManager.setInterruptionFilter(filter);
                return true;
            } catch (RuntimeException unused2) {
                com.example.data.logs.AppLogStore.error("overlay", "Bloqueio de notificações não confirmado: " + unused2.getClass().getSimpleName());
                return false;
            }
        }
    }
    @Override public void syncNetwork(NetworkOptimizer owner) {
        if (!owner.ownsEffects()) return;
        if (!stillAuthorized() || owner.confirmationCancelled()) {
            owner.restoreNetworkEffects();
            return;
        }
        if (owner.prefs.getBoolean("scan", false)) {
            // uv0.a uses this same class monitor. Keep the existing global
            // scan-holder serialization, but never switch to a different
            // generation if authorization changed after entering sync.
            synchronized (uv0.class) {
                if (stillAuthorized() && !owner.confirmationCancelled()) applyScanGuard(owner.appContext, "net");
            }
        } else {
            uv0.q(owner.appContext, "net");
        }
        if (!stillAuthorized() || owner.confirmationCancelled()) {
            owner.restoreNetworkEffects();
            return;
        }
        int mode = owner.prefs.getInt("dns", 0);
        if (mode == 0) owner.restorePrivateDns();
        else applyPrivateDns(owner, mode);
    }

    @Override public void applyPrivateDns(NetworkOptimizer owner, int mode) {
        if (!stillAuthorized() || owner.confirmationCancelled() || mode < 1) return;
        ConnectivityManager connectivityManager;
        PrivilegeManager v1Instance = PrivilegeManager.e(owner.appContext);
        if (v1Instance.n() == null) {
            return;
        }
        String dnsHost = CloudNetworkPolicy.dnsHost(mode);
        if (dnsHost == null) return;
        if (dnsHost.equals(owner.appliedDnsHost)) {
            return;
        }
        if (!owner.prefs.contains("prev_mode") || !owner.prefs.contains("prev_spec")) {
            if (owner.prefs.getBoolean("dns_applied", false)) return;
            String oldMode = EffectRecovery.read(v1Instance, "global private_dns_mode", "null|off|opportunistic|hostname");
            String oldSpec = EffectRecovery.read(v1Instance, "global private_dns_specifier", "null|[A-Za-z0-9.-]{1,253}");
            if (oldMode == null || oldSpec == null || !owner.prefs.edit().putString("prev_mode", oldMode).putString("prev_spec", oldSpec).commit()) return;
        }
        String dnsCommand = ZyCore.ovCmd(8, mode, 0, 0, null, null);
        if (dnsCommand.isEmpty()) {
            com.example.data.logs.AppLogStore.warn("network", "Configuração de DNS privado indisponível no motor nativo");
            return;
        }
        if (!owner.prefs.getBoolean("dns_applied", false)) {
            if (!owner.prefs.edit().putBoolean("dns_applied", true).commit()) return;
        }
        if (!stillAuthorized() || owner.confirmationCancelled()) return;
        iu result = v1Instance.l(dnsCommand);
        if (result.b < 0) {
            // Transport unavailable or outcome unknown: keep the recovery marker.
            com.example.data.logs.AppLogStore.warn("network", "Configuração de DNS privado sem confirmação de execução");
            return;
        }
        if (result.a() && Build.VERSION.SDK_INT >= 28
                && (connectivityManager = (ConnectivityManager) owner.appContext.getSystemService("connectivity")) != null
                && awaitNetworkConfirmation(() -> {
                    Network activeNetwork = connectivityManager.getActiveNetwork();
                    if (activeNetwork == null) return false;
                    LinkProperties linkProperties = connectivityManager.getLinkProperties(activeNetwork);
                    NetworkCapabilities networkCapabilities = connectivityManager.getNetworkCapabilities(activeNetwork);
                    return linkProperties != null && linkProperties.isPrivateDnsActive()
                            && dnsHost.equals(linkProperties.getPrivateDnsServerName())
                            && networkCapabilities != null && networkCapabilities.hasCapability(16);
                }, owner::confirmationCancelled, SystemClock::uptimeMillis, SystemClock::sleep)
                && stillAuthorized() && !owner.confirmationCancelled()) {
            owner.appliedDnsHost = dnsHost;
            com.example.data.logs.AppLogStore.milestone("network", "DNS privado confirmado na rede ativa");
            return;
        }
        // A known command failure or missing network confirmation uses the
        // existing restore-and-notify path, without waiting needlessly.
        // A replaced panel leaves the recovery snapshot for its successor.
        if (!owner.ownsEffects()) return;
        if (stillAuthorized() && !owner.confirmationCancelled()) com.example.data.logs.AppLogStore.warn("network", "DNS privado não confirmado na rede ativa; restaurando configuração");
        owner.restorePrivateDns();
        // Exiting a game or losing authorization is not a network failure.
        // Preserve the user's saved DNS choice.
        if (!stillAuthorized() || owner.confirmationCancelled()) {
            return;
        }
        owner.prefs.edit().putInt("dns", 0).commit();
        owner.mainHandler.post(owner.dnsFailureCallback::a);
    }
    @Override public boolean awaitNetworkConfirmation(BooleanSupplier confirmed, BooleanSupplier cancelled,
            java.util.function.LongSupplier uptimeMillis, java.util.function.LongConsumer sleep) {
        return stillAuthorized() && CloudNetworkPolicy.awaitConfirmation(confirmed,
                () -> !stillAuthorized() || cancelled.getAsBoolean(), uptimeMillis, sleep)
                && stillAuthorized();
    }

    @Override public boolean applyScanGuard(Context context, String str) {
        try {
            PrivilegeManager v1VarE = PrivilegeManager.e(context);
            if (v1VarE.n() == null) {
                return false;
            }
            SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_scan_guard", 0);
            if (!sharedPreferences.contains("prev_wifi") || !sharedPreferences.contains("prev_ble")) {
                if (sharedPreferences.getBoolean("saved", false)) return false;
                String wifi = EffectRecovery.read(v1VarE, "global wifi_scan_always_enabled", "null|[01]");
                String ble = EffectRecovery.read(v1VarE, "global ble_scan_always_enabled", "null|[01]");
                if (wifi == null || ble == null || !sharedPreferences.edit().putString("prev_wifi", wifi).putString("prev_ble", ble).commit()) return false;
            }
            String strOvCmd = ZyCore.ovCmd(9, 0, 0, 0, null, null);
            if (strOvCmd.isEmpty()) {
                return false;
            }
            if (!sharedPreferences.getBoolean("saved", false)) {
                if (!sharedPreferences.edit().putBoolean("saved", true).commit()) return false;
            }
            HashSet<String> hashSet = new HashSet<>(sharedPreferences.getStringSet("holders", new HashSet<>()));
            hashSet.add(str);
            if (!sharedPreferences.edit().putStringSet("holders", hashSet).commit()) return false;
            if (!stillAuthorized()) return false;
            return v1VarE.l(strOvCmd).b >= 0;
        } catch (Throwable th) {
            throw th;
        }
    }
    @Override public void warmGraphicsCapabilities(Context context) {
        CloudGraphicsPolicy.warm(context, this::stillAuthorized);
    }
    @Override public boolean textureBadgeSupported(Context context) {
        return CloudGraphicsPolicy.textureBadgeSupported(context, this::stillAuthorized);
    }
    @Override public boolean angleLibrariesPresent(android.content.pm.ApplicationInfo applicationInfo) {
        return stillAuthorized() && CloudGraphicsPolicy.angleLibrariesPresent(applicationInfo) && stillAuthorized();
    }
    @Override public int graphicsSupportFlags(Context context) {
        if (!stillAuthorized()) return 0;
        int flags = CloudGraphicsPolicy.supportFlags(context);
        return stillAuthorized() ? flags : 0;
    }
    @Override public boolean legacyGraphicsControlsAvailable() {
        return CloudGraphicsPolicy.legacyGraphicsControlsAvailable(this::stillAuthorized);
    }
    @Override public boolean scopedAngleTexture() {
        return CloudGraphicsPolicy.scopedAngleTexture(this::stillAuthorized);
    }
    @Override public boolean hasTextureAccess(GfxGameConfig profile) {
        return CloudGraphicsPolicy.hasTextureAccess(profile, this::stillAuthorized);
    }
    @Override public boolean textureSupported(Context context, String pkg) {
        return CloudGraphicsPolicy.textureSupported(context, pkg, this::stillAuthorized);
    }

    @Override public boolean applyGraphics(Context context, String str, BooleanSupplier booleanSupplier) {
        if (str != null) {
            if (booleanSupplier != null) {
                try {
                    if (booleanSupplier.getAsBoolean()) {
                        return false;
                    }
                } catch (Throwable th) {
                    throw th;
                }
            }
            PrivilegeManager v1VarE = PrivilegeManager.e(context);
            if (v1VarE.n() == null) {
                return false;
            }
            GfxGameConfig t20VarN = n(context, str);
            SharedPreferences sharedPreferences = context.getSharedPreferences("zayon_gfx_state", 0);
            if (sharedPreferences.getBoolean("applied", false)
                    && ((sharedPreferences.getInt("mask", 0) & 72) != 0
                    || sharedPreferences.getBoolean("commandPending", false))) {
                u(context, v1VarE, sharedPreferences);
                if (sharedPreferences.getBoolean("applied", false)) {
                    return false;
                }
            }
            m(context, v1VarE, str, t20VarN);
            String str2 = null;
            if (sharedPreferences.getBoolean("applied", false)) {
                if (str.equals(sharedPreferences.getString("pkg", null))) {
                    return true;
                }
                u(context, v1VarE, sharedPreferences);
                if (sharedPreferences.getBoolean("applied", false)) {
                    return false;
                }
            }
            if (t20VarN.a()) {
                return true;
            }
            GfxGameConfig t20VarD = t20VarN.d(o(context));
            boolean zC = ll3.c(context);
            boolean wantsLegacyControls = t20VarD.f || t20VarD.j != 0;
            boolean zPremiumVerified = wantsLegacyControls && legacyGraphicsControlsAvailable();
            if (wantsLegacyControls && !zPremiumVerified) {
                AppLogStore.warn("gamespace", "MSAA ou animações indisponíveis no backend gráfico");
            }
            int i2 = (t20VarD.a <= 0 || zC) ? 0 : 1;
            if (t20VarD.b != 10) {
                i2 |= 2;
            }
            if (t20VarD.c >= 0) {
                i2 |= 4;
            }
            if (zPremiumVerified && t20VarD.f) {
                i2 |= 16;
            }
            if (t20VarD.g == 1) {
                i2 |= 32;
            }
            if (t20VarD.i) {
                i2 |= 256;
            }
            if (zPremiumVerified && t20VarD.j != 0) {
                i2 |= 512;
            }
            int i3 = i2;
            if (i3 == 0) {
                return true;
            }
            if ((i3 & 32) != 0) {
                iu iuVarL = v1VarE.l("echo @gd; settings get global updatable_driver_production_opt_in_apps; ");
                if (iuVarL != null && iuVarL.a() && iuVarL.a != null) {
                    str2 = (String) x(iuVarL.a).get("gd");
                }
                if (str2 == null) {
                    AppLogStore.warn("gamespace", "Estado do driver gráfico indisponível");
                    i3 &= ~32;
                }
            }
            SharedPreferences.Editor snapshot = sharedPreferences.edit();
            if ((i3 & 1) != 0) {
                String peak = EffectRecovery.read(v1VarE, "system peak_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
                String min = EffectRecovery.read(v1VarE, "system min_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
                if (peak == null || min == null) i3 &= ~1;
                else snapshot.putString("saved_peak_safe", peak).putString("saved_min_safe", min);
            }
            if ((i3 & 32) != 0) snapshot.putString("o_gd", str2);
            if ((i3 & 512) != 0) {
                String wa = EffectRecovery.read(v1VarE, "global window_animation_scale", "null|[0-9]+(?:\\.[0-9]+)?");
                String ta = EffectRecovery.read(v1VarE, "global transition_animation_scale", "null|[0-9]+(?:\\.[0-9]+)?");
                String ad = EffectRecovery.read(v1VarE, "global animator_duration_scale", "null|[0-9]+(?:\\.[0-9]+)?");
                if (wa == null || ta == null || ad == null) i3 &= ~512;
                else snapshot.putString("o_wa", wa).putString("o_ta", ta).putString("o_ad", ad);
            }
            if (!snapshot.commit()) return false;
            StringBuilder sb = new StringBuilder();
            if ((i3 & 1) != 0 && !appendAvailable(sb, () -> l(t20VarD.a, sharedPreferences),
                    "Comando de taxa de atualização indisponível")) {
                // The preference stays saved, but this unsupported command must not
                // abort the already independent texture state or remaining controls.
                i3 &= ~1;
            }
            if ((i3 & 4) != 0 && !appendAvailable(sb, () -> ZyCore.ovCmd(2, c[t20VarD.c], 0, 1, null, null),
                    "Comando de cor indisponível")) i3 &= ~4;
            final String driverBefore = str2;
            if ((i3 & 32) != 0 && !appendAvailable(sb, () -> ZyCore.ovCmd(4, 0, 0, 1, str, driverBefore),
                    "Comando de driver indisponível")) i3 &= ~32;
            if ((i3 & 256) != 0 && !appendAvailable(sb, () -> ZyCore.ovCmd(6, 0, 0, 0, null, null),
                    "Comando de ajuste gráfico indisponível")) i3 &= ~256;
            // Only request controls tracked by the restore mask. In particular,
            // never pass a denied MSAA/animation value to the native command.
            if ((i3 & (2 | 16 | 512)) != 0) {
                String command = null;
                try {
                    command = ZyCore.gfxPremiumCmd(t20VarD.b, (i3 & 16) != 0 ? 1 : 0,
                            (i3 & 512) != 0 ? t20VarD.j : 0);
                } catch (RuntimeException | LinkageError unavailable) {
                    AppLogStore.warn("gamespace", "Comando gráfico nativo indisponível", unavailable);
                }
                if (nonempty(command)) {
                    sb.append(command);
                } else {
                    AppLogStore.warn("gamespace", "Sem comando para os controles gráficos nativos solicitados");
                    i3 &= ~(2 | 16 | 512);
                }
            }
            // No supported adjustment remains. The return value permits ordinary
            // launch; it is not evidence that every requested effect was applied.
            if (sb.length() == 0) {
                return true;
            }
            if (!sharedPreferences.edit().putBoolean("applied", true).putBoolean("commandPending", true)
                    .putString("pkg", str).putInt("mask", i3).remove("refresh_dispatched_hz").commit()) {
                AppLogStore.warn("gamespace", "Não foi possível salvar o estado de restauração gráfica");
                return false;
            }
            if (!stillAuthorized() || (booleanSupplier != null && booleanSupplier.getAsBoolean())) return false;
            iu result = v1VarE.l(sb.toString());
            if (result == null || !result.a()) {
                // Retain the backup: a partial command may have changed graphics.
                // The launch coordinator owns the compensating restoration.
                AppLogStore.warn("gamespace", "Comando de perfil gráfico sem confirmação");
                return false;
            }
            // A later launch must restore a partial attempt before reusing it.
            SharedPreferences.Editor confirmed = sharedPreferences.edit().remove("commandPending");
            if ((i3 & 1) != 0 && refreshSettingConfirmed(v1VarE, t20VarD.a))
                confirmed.putInt("refresh_dispatched_hz", t20VarD.a);
            return confirmed.commit();
        }
        return false;
    }
    @Override public boolean changeRefreshRate(Context context, String pkg, int hz) {
        try {
            if (!C(pkg)) return false;
            GfxGameConfig config = n(context, pkg);
            config.a = Math.max(0, hz);
            v(context, pkg, config);
            PrivilegeManager privilege = PrivilegeManager.e(context);
            if (privilege.n() == null) return false;
            SharedPreferences state = context.getSharedPreferences("zayon_gfx_state", 0);
            if (!state.getBoolean("applied", false) || !pkg.equals(state.getString("pkg", null))
                    || state.getBoolean("commandPending", false)) {
                if (!c(context, pkg, null)) return false;
                return config.a == 0 || BatterySaver.isBatterySaverOn(context)
                        || confirmedRefreshRate(context, pkg) == config.a;
            }
            int mask = state.getInt("mask", 0);
            if (config.a > 0 && !BatterySaver.isBatterySaverOn(context)) {
                if ((mask & 1) == 0) {
                    String peak = EffectRecovery.read(privilege, "system peak_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
                    String min = EffectRecovery.read(privilege, "system min_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
                    if (peak == null || min == null || !state.edit().putString("saved_peak_safe", peak).putString("saved_min_safe", min).commit()) return false;
                }
                String command = l(config.a, state);
                if (!nonempty(command)) {
                    AppLogStore.warn("gamespace", "Comando de taxa de atualização indisponível");
                    return false;
                }
                if (!state.edit().putInt("mask", mask | 1).putBoolean("commandPending", true)
                        .remove("refresh_dispatched_hz").commit()) {
                    return false;
                }
                if (!stillAuthorized()) return false;
                iu result = privilege.l(command);
                if (result == null || !result.a()) return false;
                boolean confirmed = refreshSettingConfirmed(privilege, config.a);
                SharedPreferences.Editor complete = state.edit().remove("commandPending");
                if (confirmed) complete.putInt("refresh_dispatched_hz", config.a);
                return complete.commit() && confirmed;
            }
            if ((mask & 1) != 0) {
                String command = refreshRestoreCommand(state);
                if (!nonempty(command)) return false;
                if (!state.edit().putBoolean("commandPending", true).commit()) return false;
                iu result = privilege.l(command);
                if (result == null || !result.a()) return false;
                return state.edit().putInt("mask", mask & ~1).remove("o_peak").remove("o_min")
                        .remove("o_user").remove("saved_peak_safe").remove("saved_min_safe").remove("refresh_dispatched_hz").remove("commandPending").commit();
            }
            // Default mode or a battery-limited refresh requires no new write.
            return true;
        } catch (RuntimeException | LinkageError unavailable) {
            AppLogStore.warn("gamespace", "Falha ao alterar a taxa de atualização", unavailable);
            return false;
        }
    }
    @Override public void applyGameProfile(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var) {
        SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0);
        boolean z = (t20Var.d == 100 && t20Var.e == 4 && t20Var.h == 0) ? false : true;
        String string = sharedPreferences.getString(str, null);
        if ((z || string != null) && C(str)) {
            GameSpaceRestartProbe.Result process = GameSpaceRestartProbe.queryBlocking(context, str, 8000L);
            if (process != GameSpaceRestartProbe.Result.STOPPED) {
                if (process == GameSpaceRestartProbe.Result.RUNNING && string != null) {
                    h(v1Var, sharedPreferences, str);
                } else if (process == GameSpaceRestartProbe.Result.UNKNOWN) {
                    AppLogStore.warn("gamespace", "Perfil por jogo não aplicado: estado de execução não confirmado");
                }
                return;
            }
            StringBuilder sb = new StringBuilder();
            if (z) {
                int i3 = t20Var.h;
                if (i3 != 0) {
                    sb.append(ZyCore.ovCmd(5, i3, 0, 0, str, null));
                }
                sb.append(ZyCore.ovCmd(3, b[t20Var.e], t20Var.d, t20Var.h, str, null));
            }
            if (sb.length() == 0) {
                if (string == null || v1Var.l(i(str, true, string).concat(DisplayResolutionApplier.g(d(str), e(str)))).b < 0) {
                    return;
                }
                sharedPreferences.edit().remove(str).commit();
                return;
            }
            String str3 = t20Var.d + "," + t20Var.e + "," + t20Var.h;
            String strI = (string == null || string.equals(str3)) ? "" : i(str, false, string);
            sharedPreferences.edit().putString(str, str3).commit();
            if (!stillAuthorized()) return;
            v1Var.l(DisplayResolutionApplier.c(d(str), e(str), str, i(str, true, str3)) + " ; " + strI + ((Object) sb));
        }
    }
    @Override public void applyTexture(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var) {
        if (!stillAuthorized()) return;
        boolean z;
        String str2;
        String strVxCmd;
        SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_gfx_keep", 0);
        if (scopedAngleTexture() && t20Var.k && (t20Var.m > 0 || t20Var.n || t20Var.o)) {
            if(textureSupported(context,str))applyScopedTexture(context,v1Var,str,t20Var,sharedPreferences);
            else {
                if(sharedPreferences.getBoolean("applied",false))t(v1Var,sharedPreferences);
                AppLogStore.warn("texture","ANGLE indisponível para o jogo neste dispositivo");
            }
            return;
        }
        if (t20Var.k && (t20Var.m > 0 || t20Var.n || t20Var.o)) {
            boolean supported = textureBadgeSupported(context);
            if (!stillAuthorized()) return;
            if (!supported) {
                AppLogStore.warn("texture", "Textura indisponível no dispositivo, motivo=" + ZyCore.vxReason());
                z = false;
            } else if (y(context, str)) {
                AppLogStore.warn("texture", "Textura indisponível para este jogo");
                z = false;
            } else if (!hasTextureAccess(t20Var)) {
                AppLogStore.warn("texture", "Acesso nativo à textura não confirmado, nível=" + t20Var.m);
                z = false;
            } else {
                z = true;
            }
        } else {
            z = false;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(t20Var.g);
        sb.append(",");
        if (z) {
            str2 = t20Var.m + "," + t20Var.n + "," + t20Var.o;
        } else {
            str2 = "-";
        }
        sb.append(str2);
        String string = sb.toString();
        if (sharedPreferences.getBoolean("applied", false)) {
            if (str.equals(sharedPreferences.getString("pkg", null)) && string.equals(sharedPreferences.getString("sig", null))) {
                if (!z) return;
                String expectedCommand=ZyCore.vxCmd(3,t20Var.m,t20Var.n?1:0,t20Var.o?1:0,sharedPreferences.getString("o_c",null),null);
                if ((sharedPreferences.getInt("mask",0)&2)!=0
                        && sharedPreferences.getBoolean("textureAccepted",false)
                        && textureReadback(v1Var,str,expectedCommand)) {
                    AppLogStore.info("texture", "Configuração ANGLE anteriormente confirmada; efeito visual não verificado");
                    return;
                }
                sharedPreferences.edit().remove("textureAccepted").apply();
                if(!nonempty(expectedCommand)){
                    AppLogStore.warn("texture","Comando de reaplicação indisponível, nível="+t20Var.m);
                    return;
                }
            }
            if (!t(v1Var, sharedPreferences)) {
                return;
            }
        }
        if (t20Var.g == 2 || z) {
            boolean z2 = z;
            String strVxCmd2 = ZyCore.vxCmd(1, 0, 0, 0, str, null);
            if (!nonempty(strVxCmd2)) {
                if (z2) AppLogStore.warn("texture", "Comando de preparação indisponível");
                return;
            }
            String original=readTextureOverride(v1Var);
            if(original==null){
                if(z2)AppLogStore.warn("texture","Estado inicial da textura não confirmado");
                return;
            }
            strVxCmd=z2?ZyCore.vxCmd(3,t20Var.m,t20Var.n?1:0,t20Var.o?1:0,original,null):"";
            if(z2&&!nonempty(strVxCmd))AppLogStore.warn("texture","Comando de textura indisponível");
            int mask=nonempty(strVxCmd)?2:0;
            if(t20Var.g==2||mask!=0)mask|=1;
            if(mask==0)return;
            String originalPkgs=readAngleSetting(v1Var,true),originalValues=readAngleSetting(v1Var,false);
            if(originalPkgs==null||originalValues==null){
                AppLogStore.warn("texture","Estado ANGLE anterior não confirmado; perfil salvo");
                return;
            }
            String restore=restoreCommand(mask,original,originalPkgs,originalValues);
            if(!nonempty(restore)){
                AppLogStore.warn("texture","Comando de restauração indisponível");
                return;
            }
            if(!sharedPreferences.edit().putBoolean("applied",true).remove("textureAccepted")
                    .putString("pkg",str).putInt("mask",mask).putString("sig",string)
                    .putString("o_c",original).putString("o_a",originalPkgs).putString("o_b",originalValues).commit())return;
            if (!stillAuthorized()) return;
            iu result=v1Var.l(DisplayResolutionApplier.e(context,d,e,restore,true)+" ; "+strVxCmd2+(strVxCmd==null?"":strVxCmd));
            if((mask&2)!=0){
                if(result.a()&&textureReadback(v1Var,str,strVxCmd)){
                    sharedPreferences.edit().putBoolean("textureAccepted",true).apply();
                    AppLogStore.info("texture","Configuração ANGLE confirmada por leitura; efeito visual não verificado");
                }else{
                    AppLogStore.warn("texture","Configuração de textura sem confirmação, saída="+result.b);
                }
            }
        }
    }
    private void applyScopedTexture(Context context,PrivilegeManager p,String pkg,GfxGameConfig profile,
                                           SharedPreferences prefs) {
        String signature=profile.g+","+profile.m+","+profile.n+","+profile.o;
        iu global=p.l("settings get global angle_gl_driver_all_angle");
        if(!global.a()||global.a==null||"1".equals(global.a.trim())){
            // With all-ANGLE enabled AOSP returns before setting the per-app feature index.
            prefs.edit().remove("textureAccepted").apply();
            if(prefs.getBoolean("applied",false))t(p,prefs);
            AppLogStore.warn("texture","ANGLE global ativo ou não foi possível consultar; ajuste por jogo não confirmado");return;
        }
        if(prefs.getBoolean("applied",false)){
            String[] applied=angleSnapshot(prefs,"angle_new_");
            if((prefs.getInt("mask",0)&4)!=0&&pkg.equals(prefs.getString("pkg",null))
                    &&signature.equals(prefs.getString("sig",null))
                    &&applied!=null&&AngleTextureProfile.matches(applied,readScopedAngle(p))){
                prefs.edit().putBoolean("textureAccepted",true).apply();
                return;
            }
            if(!t(p,prefs))return;
        }
        String[] before=readScopedAngle(p);
        if(before==null){AppLogStore.warn("texture","Não foi possível ler as opções ANGLE do jogo");return;}
        AngleTextureProfile plan=AngleTextureProfile.create(pkg,profile.m,profile.n,profile.o,before[0],before[1],before[2]);
        if(plan==null){AppLogStore.warn("texture","Opções ANGLE existentes inconsistentes; nenhum ajuste aplicado");return;}
        SharedPreferences.Editor backup=prefs.edit().putBoolean("applied",true).remove("textureAccepted")
                .putString("pkg",pkg).putString("sig",signature).putInt("mask",4);
        for(int i=0;i<before.length;i++)backup.putString("angle_old_"+i,plan.before[i]).putString("angle_new_"+i,plan.after[i]);
        if(!backup.commit())return;
        String restore=AngleTextureProfile.restore(plan.before,plan.after);
        // Install the existing restoration watchdog before writing the platform's settings.
        if (!stillAuthorized()) return;
        iu guard=p.l(DisplayResolutionApplier.e(context,d,e,restore,true));
        if(!guard.a()){
            AppLogStore.warn("texture","Não foi possível preparar restauração de ANGLE");
            t(p,prefs);return;
        }
        if (!stillAuthorized()) { t(p,prefs); return; }
        iu applied=p.l(AngleTextureProfile.apply(plan.before,plan.after));
        if(applied.a()&&AngleTextureProfile.matches(plan.after,readScopedAngle(p))){
            prefs.edit().putBoolean("textureAccepted",true).apply();
            AppLogStore.info("texture","Configuração ANGLE por aplicativo confirmada; efeito visual depende do driver do jogo");
        } else {
            AppLogStore.warn("texture","Configuração ANGLE por aplicativo não confirmada");
            t(p,prefs);
        }
    }
    @Override public String refreshApplyCommand(int i2, SharedPreferences sharedPreferences) {
        String string;
        boolean zContains = sharedPreferences.contains("o_peak");
        return ZyCore.ovCmd(1, i2, (!zContains || (string = sharedPreferences.getString("o_user", null)) == null || string.isEmpty() || "null".equals(string)) ? 0 : 1, !zContains ? 1 : 0, null, null);
    }
    @Override public void selectGameSpace(GameSpaceActivity activity, Context context, String pkg, long selectionId) {
                final GameSpaceActivity gameSpaceActivity = activity;

                final String str = pkg;
                GfxGameConfig t20VarN = GfxProfileApplier.n(context, str);
                boolean nonNeutral = !t20VarN.a();
                boolean overlayMode = t20VarN.g == 2;
                boolean textureSupported = false;
                if (t20VarN.k && (t20VarN.m > 0 || t20VarN.n || t20VarN.o)) {
                    textureSupported = GfxProfileApplier.textureSupported(context, str);
                }
                boolean savedProfile = context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0).contains(str);
                boolean wantsOverlay = gameSpaceActivity.chooseGraphicsPolicy(nonNeutral, overlayMode, textureSupported, savedProfile);
                // Billing validates the signed admission for this game before applying its profile.
                final boolean z = GameSpaceSession.confirmed() && wantsOverlay
                        && PrivilegeManager.e(context).n() != null && Settings.canDrawOverlays(context);
                final boolean textureUnavailable = t20VarN.k && t20VarN.m >= 3
                        && (!z || !textureSupported);
                if (t20VarN.k) {
                    String selection = "Game Space: nível=" + t20VarN.m
                            + ", suporte=" + textureSupported + ", perfil gráfico=" + z
                            + (t20VarN.m >= 3 ? ", suporte preliminar=" + !textureUnavailable : "");
                    if (textureUnavailable) AppLogStore.warn("texture", selection);
                    else AppLogStore.milestone("texture", selection);
                }
                gameSpaceActivity.F.post(() -> {
                    if (!gameSpaceActivity.completeLaunchSelection(selectionId, str) || !stillAuthorized()) return;
                    gameSpaceActivity.G(str, z);
                });

            }
    @Override public void restartGameSpace(GameSpaceActivity activity, String pkg) {
                GameSpaceActivity gameSpaceActivity2 = activity;
                String str2 = pkg;
                // Keep legacy callers on the same bounded restart coordinator.
                gameSpaceActivity2.F.post(() -> { if (stillAuthorized()) gameSpaceActivity2.G(str2, true); });

            }
    @Override public boolean applySavedResolutionProfile(Context context, DisplayResolutionApplier.GameScope scope,
                                                         ResolutionShellState savedProfile) {
        if (savedProfile == null || !DisplayResolutionApplier.canMutate(scope)) return true;
        // A preference is not ownership. Reapply only through the same guarded
        // transaction as a new choice, with an exact typed target and fresh readback.
        return applyResolutionSelection(context, "", true, scope, savedProfile, before -> savedProfile);
    }

    @Override public boolean applyResolution(Context context, int w, int h, int dpi, String owner, boolean permanent,
                            DisplayResolutionApplier.GameScope scope, ResolutionShellState savedProfile) {
        return applyResolutionSelection(context, owner, permanent, scope, savedProfile,
                before -> before.target(w, h, dpi));
    }

    private boolean applyResolutionSelection(Context context, String owner, boolean permanent,
                            DisplayResolutionApplier.GameScope scope, ResolutionShellState savedProfile,
                            java.util.function.Function<ResolutionShellState, ResolutionShellState> selectTarget) {
        if (scope != null && !DisplayResolutionApplier.canMutate(scope)) return false;
        SharedPreferences prefs = DisplayResolutionApplier.i(context);
        if (prefs.contains(DisplayResolutionApplier.PENDING) && !DisplayResolutionApplier.rollback(context)) return false;
        DisplayResolutionApplier.Read before = DisplayResolutionApplier.read(context);
        if (before == null || (scope != null && !DisplayResolutionApplier.canMutate(scope))) return false;
        if (savedProfile != null) {
            if (!before.state.samePhysical(savedProfile)) return false;
            if (before.state.matches(savedProfile)) return true; // no ownership of an external matching value
        }
        boolean owned = DisplayResolutionApplier.isOwned(prefs, before.state);
        ResolutionShellState original = DisplayResolutionApplier.original(prefs, before.state, owned);
        if (original == null) {
            AppLogStore.warn("gamespace", "Base original de resolução não identificada");
            return false;
        }
        ResolutionShellState target = selectTarget.apply(before.state);
        // An explicit ordered choice of WxH must remain ordered, including the swap control.
        return DisplayResolutionApplier.transactWithAdmission(context, before, original, target, owner, permanent, owned, scope, this::stillAuthorized);
        }
    @Override public RamCleanResult clearRam(Context context) {
        long[] before = measureFramework(context);
        boolean framework = validSample(before);
        if (!framework) before = uc1.f();
        if (!validSample(before)) {
            AppLogStore.warn("memory", "Limpeza de RAM sem leitura de memória disponível");
            return new RamCleanResult(0, 0, 0L, false);
        }
        try {
            PrivilegeManager privilege = PrivilegeManager.e(context);
            if (privilege.n() == null) {
                AppLogStore.warn("memory", "Limpeza de RAM indisponível: acesso shell ausente");
                return result(before, before, false);
            }
            // Preserve the existing authorised backend command. No force-stop,
            // kill-all or close-package fallback is introduced during gameplay.
            String command = ZyCore.ovCmd(11, 0, 0, 0, null, null);
            if (command == null || command.trim().isEmpty()) {
                AppLogStore.warn("memory", "Limpeza de RAM indisponível: comando nativo vazio");
                return result(before, before, false);
            }
            if (!stillAuthorized()) return result(before, before, false);
            iu dispatched = privilege.l(command);
            if (dispatched == null || !dispatched.a()) {
                AppLogStore.warn("memory", "Limpeza de RAM sem confirmação do shell");
                return result(before, before, false);
            }
            SystemClock.sleep(600L);
            long[] after = framework ? measureFramework(context) : uc1.f();
            RamCleanResult observed = result(before, after, true);
            if (!observed.a) AppLogStore.warn("memory", "Comando executado sem aumento de RAM disponível confirmado");
            return observed;
        } catch (RuntimeException | LinkageError unavailable) {
            AppLogStore.warn("memory", "Limpeza de RAM indisponível", unavailable);
            return result(before, before, false);
        }
    }
    @Override public Bitmap captureScreenshot(Context context) {
        Bitmap bitmapCreateBitmap;
        byte[] bArrM;
        PrivilegeManager v1VarE = PrivilegeManager.e(context);
        String strOvCmd = ZyCore.ovCmd(16, 0, 0, 0, null, null);
        if (!strOvCmd.isEmpty()) {
            byte[] bArrM2 = v1VarE.m(strOvCmd);
            if (bArrM2 == null || bArrM2.length < 16) {
                bitmapCreateBitmap = null;
            } else {
                ByteBuffer byteBufferOrder = ByteBuffer.wrap(bArrM2).order(ByteOrder.LITTLE_ENDIAN);
                int i = byteBufferOrder.getInt(0);
                int i2 = byteBufferOrder.getInt(4);
                int i3 = byteBufferOrder.getInt(8);
                if (i <= 0 || i2 <= 0 || i > 8192 || i2 > 8192) {
                    bitmapCreateBitmap = null;
                } else {
                    long j = ((long) i) * ((long) i2) * 4;
                    long length = ((long) bArrM2.length) - j;
                    if ((i3 == 1 || i3 == 2) && length >= 12 && length <= 32) {
                        bitmapCreateBitmap = Bitmap.createBitmap(i, i2, Bitmap.Config.ARGB_8888);
                        bitmapCreateBitmap.copyPixelsFromBuffer(ByteBuffer.wrap(bArrM2, (int) length, (int) j));
                        bitmapCreateBitmap.setHasAlpha(false);
                    } else {
                        bitmapCreateBitmap = null;
                    }
                }
            }
            if (bitmapCreateBitmap != null) {
                return bitmapCreateBitmap;
            }
            String strOvCmd2 = ZyCore.ovCmd(16, 1, 0, 0, null, null);
            if (!strOvCmd2.isEmpty() && (bArrM = v1VarE.m(strOvCmd2)) != null && bArrM.length >= 64) {
                return BitmapFactory.decodeByteArray(bArrM, 0, bArrM.length);
            }
        }
        return null;
    }
    @Override public float sampleCpu(ik owner) {
        PrivilegeManager privilegeManager = (PrivilegeManager) owner.j;
        if (privilegeManager.n() == null) return owner.reset();
        String command = ZyCore.ovCmd(16, 2, 0, 0, null, null);
        if (command == null || command.isEmpty()) return owner.reset();
        iu response = privilegeManager.l(command);
        if (response == null || !response.a()) return owner.reset();
        return owner.measuredCpu(response.a);
    }
    @Override public GfxDeviceCapabilities queryTextureCapability(Context context) {
        boolean z2=false;
        final GfxDeviceCapabilities u20VarQ = GfxProfileApplier.q();
        PrivilegeManager v1VarE = PrivilegeManager.e(context);
        SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_mr_caps", 0);
        String strP = GfxProfileApplier.p(context);
        if (v1VarE.n() != null && !strP.equals(sharedPreferences.getString("sat_key", ""))) {
            if (!stillAuthorized()) return u20VarQ;
            iu iuVarL = v1VarE.l(ZyCore.ovCmd(21, 0, 0, 0, null, null));
            if (iuVarL.b >= 0) {
                String str5 = iuVarL.a;
                sharedPreferences.edit().putString("sat_key", strP).putBoolean("sat", (!str5.contains("Parcel(") || str5.contains("Error") || str5.contains("not permitted")) ? false : true).apply();
            }
        }
        if (sharedPreferences.getString("sat_key", "").equals(strP) && sharedPreferences.getBoolean("sat", false)) {
            z2 = true;
        }
        u20VarQ.b = z2;
        return u20VarQ;
    }
    @Override public ShellProcessHandle startGpuStream(PrivilegeManager shell, ShellLineCallback callback, Runnable ended) {
        String command = ZyCore.ovCmd(16, 6, 2, 0, null, null);
        return command == null || command.isEmpty() || !stillAuthorized() ? null : shell.p(command, callback, ended);
    }
    @Override public int sampleFps(mx owner) {
        // The local parity fallback exists only for a faulty calculation
        // within an already authenticated, verified protected generation.
        // It does not expose the protected feature before authorization.
        CloudFrameRatePolicy policy = owner.currentPolicy();
        long featureRevision = GameSpaceSession.activityRevision();
        String selected = owner.requestedTarget;
        if (policy == null || !owner.frameAccess(featureRevision, selected)) return -1;
        if (!Objects.equals(owner.target, selected)) {
            owner.target = selected;
            owner.clearLayer();
            owner.candidates.clear();
            owner.nextDiscoveryAt = 0;
            owner.missingLayerDiscoveries = 0;
        }
        if (owner.target == null || owner.privilege.n() == null) {
            owner.clearLayer();
            owner.candidates.clear();
            owner.nextDiscoveryAt = 0;
            owner.missingLayerDiscoveries = 0;
            owner.report(owner.target == null ? "indisponível sem jogo selecionado" : "permissão de diagnóstico indisponível");
            return -1;
        }
        if (owner.layer == null) {
            if (owner.candidates.isEmpty()) {
                long now = SystemClock.elapsedRealtime();
                if (now < owner.nextDiscoveryAt) return -1;
                owner.nextDiscoveryAt = now + mx.DISCOVERY_INTERVAL_MS;
                iu list = owner.privilege.l("dumpsys -t 2 SurfaceFlinger --list");
                if (list == null || !list.a()) {
                    owner.missingLayerDiscoveries = 0;
                    owner.report("SurfaceFlinger indisponível");
                    return -1;
                }
                owner.candidates.addAll(mx.candidateLayers(list.a, owner.target));
                if (owner.candidates.isEmpty()) {
                    owner.missingLayerDiscoveries = Math.min(4, owner.missingLayerDiscoveries + 1);
                    owner.nextDiscoveryAt = SystemClock.elapsedRealtime() + mx.missingLayerRetryMs(owner.missingLayerDiscoveries);
                    owner.report("superfície do jogo ainda não encontrada");
                    return -1;
                }
                owner.missingLayerDiscoveries = 0;
            }
            owner.layer = owner.candidates.removeFirst();
            owner.lastPresented = 0;
            owner.missedSamples = 0;
        }

        // Keep the measured FrameTracker source used by the previous sampler,
        // but issue its read-only Android command explicitly. The old native
        // method generated the command string and could return an empty result.
        iu latency = owner.privilege.l("dumpsys -t 2 SurfaceFlinger --latency " + mx.quoteLayer(owner.layer));
        if (latency == null || !latency.a()) {
            owner.miss("medição da superfície indisponível");
            return -1;
        }
        long[] frames = mx.actualPresentTimes(latency.a);
        // A grant/generation can become unavailable while the read-only shell
        // query is running. Do not hand a stale sample to a protected policy.
        if (!owner.frameAccess(featureRevision, selected) || owner.currentPolicy() != policy) return -1;
        int fps = mx.measureWithPolicy(frames, System.nanoTime(), policy, owner::reportPolicyFallback);
        if (fps < 0 || frames[frames.length - 1] == owner.lastPresented) {
            owner.miss("sem quadros novos suficientes para medir");
            return -1;
        }
        if (!Objects.equals(owner.target, owner.requestedTarget) || !owner.frameAccess(featureRevision, selected)
                || owner.currentPolicy() != policy) return -1;
        owner.lastPresented = frames[frames.length - 1];
        owner.missedSamples = 0;
        owner.report("quadros apresentados do jogo confirmados");
        return fps;
    }
    @Override public void mapTouchGeometry(r41 owner, int i, int i2, int i3, int i4, int i5) {
        int i6;
        int i7;
        boolean z = true;
        if (i != 1 && i != 3) {
            z = false;
        }
        int i9 = z ? i5 : i4;
        if (!z) {
            i4 = i5;
        }
        if (i9 > 0 && i4 > 0 && i2 > 0 && i3 > 0) {
            long j = i3;
            long j2 = ((long) i9) * j;
            long j3 = i2;
            long j4 = ((long) i4) * j3;
            if (j2 < j4) {
                i7 = (int) (j2 / j3);
                i6 = i9;
            } else {
                i6 = (int) (j4 / j);
                i7 = i4;
            }
            int i8 = i9 - i6;
            if (i8 > 2 || i4 - i7 > 2) {
                owner.t = i9;
                owner.u = i4;
                owner.v = i8 / 2.0f;
                owner.w = (i4 - i7) / 2.0f;
                owner.x = (float) i6 / i2;
                owner.y = (float) i7 / i3;
                return;
            }
        }
        owner.t = i2;
        owner.u = i3;
        owner.w = 0.0f;
        owner.v = 0.0f;
        owner.y = 1.0f;
        owner.x = 1.0f;
    }
    @Override public void updateManualTouch(r41 owner, TouchSensitivityState state, long generation, boolean stopLegacy) {
        // Snapshot the saved slider values and the currently mapped display geometry on the UI thread.
        // Game Space focus, the signed grant and lock/display state are proved again by ManualTouchGate.
        final int zone = state.c;
        final int rotation = owner.q;
        final boolean eligible = owner.o && !owner.n && !owner.p && owner.r > 1 && owner.s > 1
            && zone >= 0 && zone < 4 && (zone != 3 || owner.C != null);
        if (!eligible) owner.disableManualTouch();
        final float gx = zone >= 0 && zone < 4 ? state.d[zone] : 1f;
        final float gy = zone >= 0 && zone < 4 ? state.e[zone] : 1f;
        final float cx = (owner.D * owner.d * owner.x + owner.v) / owner.t;
        final float cy = (owner.E * owner.d * owner.y + owner.w) / owner.u;
        final float radiusX = owner.C == null ? .5f : (owner.C.d * .5f * owner.d * owner.x) / owner.t;
        final float radiusY = owner.C == null ? .5f : (owner.C.d * .5f * owner.d * owner.y) / owner.u;
        final boolean accel = state.b;
        owner.b.execute(() -> {
            if (owner.p || owner.touchGeneration.get() != generation || !owner.manualMode) return;
            if (CloudGameEffects.orNull() != this) { owner.stopEffectsWithoutModule(); return; }
            // No input device is ever claimed by the new session until queued legacy work is retired.
            owner.legacyRetrySince = 0L;
            try {
                if (stopLegacy || owner.g != null) owner.c();
            } catch (RuntimeException | LinkageError failure) {
                owner.publishManualTouch(generation, () -> {
                    owner.legacyBlocked = true;
                    owner.disableManualTouch();
                    owner.stateListener.changed("UNAVAILABLE");
                    com.example.data.logs.AppLogStore.error("overlay", "Falha ao encerrar motor anterior", failure);
                });
                return;
            }
            // UI pause/rotation/close advances the same generation under this
            // lock. A delayed worker cannot reactivate touch after that pause.
            // No shell work is executed while holding the publication lock.
            owner.publishManualTouch(generation, () -> {
                if (owner.g != null) {
                    owner.disableManualTouch();
                    if (!owner.legacyBlocked) {
                        owner.legacyBlocked = true;
                        owner.stateListener.changed("UNAVAILABLE");
                        com.example.data.logs.AppLogStore.warn("overlay", "Motor anterior ainda não encerrou; sensibilidade não aplicada");
                    }
                    return;
                }
                owner.legacyBlocked = false;
                owner.manualTouch.update(eligible, gx, gy, rotation, zone,
                    zone == 3 ? cx : .5f, zone == 3 ? cy : .5f,
                    zone == 3 ? radiusX : .5f, zone == 3 ? radiusY : .5f, accel);
            });
        });
    }
    @Override public void updateTouch(r41 owner) {
        OverlayControlConfig fl0Var;
        final long generation;
        synchronized (owner.touchGeneration) {
            if (owner.p) return;
            generation = owner.touchGeneration.incrementAndGet();
            if (owner.e.requestsManualEffect()) {
                final boolean entered = !owner.manualMode;
                owner.manualMode = true;
                // This queues work and synchronously pauses the gate if the
                // new UI state cannot accept manual touch.
                owner.updateManualTouch(owner.e.a(), generation, entered);
                return;
            }
            owner.manualMode = false;
            owner.legacyBlocked = false;
            owner.disableManualTouch();
        }
        OverlayControlConfig[] fl0VarArr = owner.z;
        ArrayList arrayList = owner.f;
        boolean z = false;
        if (owner.o && !z) {
            for (Object macro : arrayList) {
                if (((OverlayMacroConfig) macro).e) {
                    z = true;
                    break;
                }
            }
        }
        if (owner.o && !z) {
            for (OverlayControlConfig control : fl0VarArr) {
                if (control != null && control.b) {
                    z = true;
                    break;
                }
            }
        }
        // The legacy process receives neutral sensitivity; only explicitly
        // enabled independent controls can start it in this branch.
        ArrayList arrayList2 = new ArrayList();
        arrayList2.add("1 1 1 0 0 " + owner.q);
        ArrayList arrayList3 = new ArrayList();
        boolean z5 = owner.n;
        float f = owner.d;
        if (!z5) {
            int size2 = arrayList.size();
            int i4 = 0;
            while (i4 < size2) {
                Object obj2 = arrayList.get(i4);
                i4++;
                OverlayMacroConfig hl0Var = (OverlayMacroConfig) obj2;
                boolean z6 = hl0Var.e;
                int[][] iArr = hl0Var.h;
                if (z6) {
                    arrayList3.add(String.format(Locale.US, "%.1f %.1f %.1f %.1f %.1f %d %d %d", Float.valueOf((hl0Var.a * f * owner.x) + owner.v), Float.valueOf((hl0Var.b * f * owner.y) + owner.w), Float.valueOf((hl0Var.f / 2.0f) * f * owner.x), Float.valueOf((hl0Var.c * f * owner.x) + owner.v), Float.valueOf((hl0Var.d * f * owner.y) + owner.w), Integer.valueOf(hl0Var.g), Integer.valueOf(iArr[hl0Var.g][0]), Integer.valueOf(iArr[hl0Var.g][1])));
                }
            }
        }
        arrayList2.add(owner.t + " " + owner.u + " " + arrayList3.size());
        arrayList2.addAll(arrayList3);
        ArrayList arrayList4 = new ArrayList();
        if (!owner.n) {
            OverlayControlConfig fl0Var3 = fl0VarArr[0];
            int i5 = (fl0Var3 == null || (fl0Var = fl0VarArr[1]) == null || fl0Var.i >= fl0Var3.i) ? 0 : 1;
            int i6 = 0;
            while (i6 < 2) {
                int i7 = i6 == 0 ? i5 : 1 - i5;
                OverlayControlConfig fl0Var4 = fl0VarArr[i7];
                if (fl0Var4 != null && fl0Var4.b) {
                    arrayList4.add(String.format(Locale.US, "%.1f %.1f %.1f %d %d %d", Float.valueOf((owner.A[i7] * f * owner.x) + owner.v), Float.valueOf((owner.B[i7] * f * owner.y) + owner.w), Float.valueOf((fl0Var4.d / 2.0f) * f * owner.x), Integer.valueOf(fl0Var4.c), Integer.valueOf(fl0Var4.a == 0 ? -1 : 1), Integer.valueOf(fl0Var4.f)));
                }
                i6++;
            }
        }
        arrayList2.add(String.valueOf(arrayList4.size()));
        arrayList2.addAll(arrayList4);
        // Capture the UI state before queuing it. Native calls must not block the
        // window thread while opening or closing a full-screen overlay modal.
        final String[] lines = (String[]) arrayList2.toArray(new String[0]);
        final boolean active = z;
        owner.b.execute(() -> owner.dispatchUpdate(lines, active, generation));
    }
    @Override public void dispatchTouchUpdate(r41 owner, String[] lines, boolean active, long generation) {
        if (owner.p || owner.manualMode || owner.touchGeneration.get() != generation) return;
        if (CloudGameEffects.orNull() != this) { owner.stopEffectsWithoutModule(); return; }
        if (active && !owner.manualTouch.isQuiescent()) {
            // The implementation of other legacy tabs is unchanged. Never start their
            // process while the new manual service still owns, or may own, the device.
            long now = SystemClock.elapsedRealtime();
            if (owner.legacyRetrySince == 0L) owner.legacyRetrySince = now;
            if (now - owner.legacyRetrySince < 5000L) {
                if (owner.legacyRetryScheduled.compareAndSet(false, true)) {
                    owner.l.postDelayed(() -> {
                        owner.legacyRetryScheduled.set(false);
                        if (!owner.p && !owner.manualMode) owner.d();
                    }, 200L);
                }
            } else {
                com.example.data.logs.AppLogStore.warn("overlay", "Controle anterior não restaurado: encerramento pendente");
            }
            return;
        }
        owner.legacyRetrySince = 0L;
        String[] command = lines;
        if (active) {
            // The same native permit is still required by the existing touch engine.
            // This call and the subsequent command now run on the same FIFO worker.
            final String permit;
            try {
                permit = ZyCore.featurePermit(0);
                if (permit == null) throw new IllegalStateException("Resposta nativa ausente");
            } catch (RuntimeException | LinkageError error) {
                com.example.data.logs.AppLogStore.error("overlay", "Falha na autorização do controle de toque", error);
                return;
            }
            if (owner.p || owner.manualMode || owner.touchGeneration.get() != generation) return;
        if (CloudGameEffects.orNull() != this) { owner.stopEffectsWithoutModule(); return; }
            if (!permit.isEmpty() && permit.indexOf(39) < 0) {
                command = java.util.Arrays.copyOf(lines, lines.length + 1);
                command[lines.length] = "P ".concat(permit);
            }
        }
        if (owner.p || owner.manualMode || owner.touchGeneration.get() != generation) return;
        if (CloudGameEffects.orNull() != this) { owner.stopEffectsWithoutModule(); return; }
        owner.dispatchLegacyTransport(command, active);
    }
    @Override public void prepareGameLaunch(GameSpaceActivity gameSpaceActivity, boolean z2, Context context, String str2) {
                boolean profileFailed = false;
                boolean textureUnavailable = false;
                try {
                    if (stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics()) {
                        PrivilegeManager privilege = PrivilegeManager.e(context);
                        if (z2 && GfxProfileApplier.C(str2)) {
                            iu stop = GameSpaceRestartStop.stop(context, str2,
                                    DisplayResolutionApplier.g(GfxProfileApplier.d(str2), GfxProfileApplier.e(str2)),
                                    () -> stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics(), 8000L);
                            if (stop == null || stop.b < 0) {
                                // Never dispatch a game while the explicitly requested stop may
                                // still execute. No new mutation/restore or duplicate stop.
                                AppLogStore.warn("gamespace", "Reinício solicitado não confirmado; abertura interrompida");
                                gameSpaceActivity.runOnUiThread(() -> {
                                    gameSpaceActivity.w0 = false;
                                    GameSpaceActivity.launchingOverlay = false;
                                    gameSpaceActivity.billing.cancelPrepared();
                                    gameSpaceActivity.billing.finishGraphicsPreparation();
                                    gameSpaceActivity.setStartEnabled(true);
                                    gameSpaceActivity.showLaunchIssue("Reinício ainda não confirmado. Aguarde antes de abrir novamente.");
                                });
                                return;
                            }
                            boolean stopped = false;
                            long deadline = SystemClock.elapsedRealtime() + 8000L;
                            while (stop != null && stop.a() && stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics()) {
                                long remaining = deadline - SystemClock.elapsedRealtime();
                                if (remaining <= 0) break;
                                GameSpaceRestartProbe.Result state = GameSpaceRestartProbe.queryBlocking(context, str2, remaining);
                                if (state == GameSpaceRestartProbe.Result.STOPPED) {
                                    stopped = true;
                                    break;
                                }
                                if (state != GameSpaceRestartProbe.Result.RUNNING) break;
                                SystemClock.sleep(100L);
                            }
                            profileFailed = !stopped;
                            if (stopped) AppLogStore.milestone("gamespace", "Reinício solicitado: jogo encerrado e confirmado");
                        }
                        if (!profileFailed && stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics()) {
                            synchronized (GfxProfileApplier.class) {
                                if (stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics()) {
                                    GfxGameConfig profile = GfxProfileApplier.n(context, str2);
                                    // Preserve the previous free legacy path on API <35, but only after
                                    // the signed launch permit. Never buy an additional feature here.
                                    if (!GfxProfileApplier.scopedAngleTexture() && profile.k && profile.m == 3) {
                                        try {
                                            if (GfxProfileApplier.textureSupported(context, str2)
                                                    && !GfxProfileApplier.hasTextureAccess(profile)) {
                                                int[] info = ZyCore.featureInfo(2);
                                                if (info != null && info.length > 0 && info[0] == 0
                                                        && stillAuthorized() && gameSpaceActivity.billing.canPrepareGraphics()) {
                                                    ZyCore.featureOpen(2, str2);
                                                }
                                                textureUnavailable = !GfxProfileApplier.hasTextureAccess(profile);
                                                if (textureUnavailable) AppLogStore.warn("texture", "Controle de textura legado indisponível neste início");
                                            }
                                        } catch (RuntimeException | LinkageError error) {
                                            textureUnavailable = true;
                                            AppLogStore.warn("texture", "Controle de textura legado indisponível", error);
                                        }
                                    }
                                    if (!GfxProfileApplier.c(context, str2,
                                            () -> !stillAuthorized() || !gameSpaceActivity.billing.canPrepareGraphics())) {
                                        profileFailed = true;
                                    } else if (gameSpaceActivity.billing.canPrepareGraphics() && privilege.n() != null) {
                                        if (profile.p) profile = profile.d(GfxProfileApplier.o(context));
                                        GfxProfileApplier.f(context, privilege, str2, profile);
                                        if (profile.k && (profile.m > 0 || profile.n || profile.o)) {
                                            try {
                                                if (!GfxProfileApplier.textureConfirmed(context, str2, profile)) {
                                                    textureUnavailable = true;
                                                    AppLogStore.warn("texture", "Configuração de textura não confirmada");
                                                }
                                            } catch (RuntimeException | LinkageError error) {
                                                textureUnavailable = true;
                                                AppLogStore.warn("texture", "Falha ao consultar configuração de textura", error);
                                            }
                                        }
                                    } else {
                                        profileFailed = true;
                                    }
                                }
                            }
                        }
                    }
                } catch (RuntimeException | LinkageError error) {
                    profileFailed = true;
                    AppLogStore.error("gamespace", "Falha ao preparar perfil gráfico", error);
                }
                if (profileFailed) {
                    AppLogStore.warn("gamespace", "Perfil gráfico não confirmado; continuando apenas com autorização válida");
                    // Compensate while this launch still owns the graphics work.
                    GameSpaceActionRunnable.restoreGraphicsNow(context);
                }
                // Optional graphics failures remain in the logs; one Guarly confirmation is shown until dispatch.
                if (!stillAuthorized()) {
                    GameSpaceActionRunnable.restoreGraphicsNow(context);
                    gameSpaceActivity.runOnUiThread(() -> {
                        gameSpaceActivity.w0 = false;
                        GameSpaceActivity.launchingOverlay = false;
                        gameSpaceActivity.billing.cancelPrepared();
                        gameSpaceActivity.billing.finishGraphicsPreparation();
                        gameSpaceActivity.setStartEnabled(true);
                    });
                    return;
                }
                gameSpaceActivity.runOnUiThread(() -> {
                    // Final dispatch still goes through host billing and signed game admission.
                    new GameSpaceActionRunnable(gameSpaceActivity, str2, context).run();
                });
                return;
    }
}
