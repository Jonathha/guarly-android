package com.example.ui.zayon;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.os.Build;
import com.example.data.logs.AppLogStore;
import com.zayon.optimize.core.ZyCore;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/*
 * Graphics profile manager of the floating panel (class name kept: v20).
 * Source: ORIGINAIS/Zayon_v1.0.6(14)_src/smali/v20.smali (JADX output cross-checked with the smali:
 * every string constant and every ZyCore call matches 1:1; m() was compared block by block).
 *
 * Roles identified from the smali (names intentionally not changed, see report):
 *   prefs files: zayon_gfx (per-package config), zayon_gfx_state (applied profile), zayon_gfx_keep
 *   (Vulkan/"nov_" keep state), zayon_gfx_game (per-game command state), zayon_mr_caps (capabilities cache)
 *   c(ctx, pkg, cancel)  apply the profile of a package (mask bits in "zayon_gfx_state")
 *   u(ctx, PrivilegeManager, prefs)    restore what c() applied      t(PrivilegeManager, prefs)  restore the keep state
 *   s(ctx, cancel)       restore everything            w(PrivilegeManager, ctx)    restore all game entries
 *   m(ctx, PrivilegeManager, pkg, t20) apply the keep (FragmentHostCallback) state     n / v         load / save the t20 config of a package
 *   b(ctx)               true while anything is applied (used by OverlayService)
 *   a[] refresh rates, b[] frame limits, c[] color modes; d/e/f/g/h decoded paths and library names
 */public abstract class GfxProfileApplier {
    public static final int[] a = {60, 90, 120, 144};
    public static final int[] b = {30, 60, 90, 120, 0};
    public static final int[] c = {0, 1, 2};
    public static final String d = "/data/local/tmp/".concat(d60.f("2022062ce9650922cd1cc21acd1688e1a2"));
    public static final String e = "/data/local/tmp/".concat(d60.f("2022062ce9650922cd1cc21acd1688e2a3d7"));
    public static final String f = d60.f("3b2d1b31e8530a74f30bc755de11d2fba5ddc1f2b9ed928f5dad68b970a35846686c1667");
    public static final String g = d60.f("362a1d06c076313bfc1cdb1e9101c9");
    public static final String h = d60.f("362a1d04cb7f3d2ca024d615d81ec3bcb9dc");
    public static volatile int i = -1;
    public static final Object j = new Object();

    public static void A(Context context) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.warmGraphicsCapabilities(context);
    }

    public static String B(SharedPreferences p) {
        if ((p.getInt("mask",0)&4)!=0) {
            String[] before=angleSnapshot(p,"angle_old_"), after=angleSnapshot(p,"angle_new_");
            return before==null||after==null?"":AngleTextureProfile.restore(before,after);
        }
        return restoreCommand(p.getInt("mask",0),p.getString("o_c",null),
                p.getString("o_a",null),p.getString("o_b",null));
    }

    public static String restoreCommand(int mask,String override,String pkgs,String values) {
        String command="";
        if((mask&2)!=0){
            if(override==null)return "";
            String t;
            try{t="null".equals(override)?null:ZyCore.vxCmd(4,0,0,0,override,null);}catch(RuntimeException|LinkageError error){t=null;}
            if(!nonempty(t))t=TextureRuntimeEvidence.overrideRestoreCommand(override);
            if(!nonempty(t))return "";
            command="("+t+")";
        }
        if((mask&1)!=0){
            String a=TextureRuntimeEvidence.settingRestoreCommand(true,pkgs);
            String b=TextureRuntimeEvidence.settingRestoreCommand(false,values);
            if(a==null||b==null)return "";
            if(!command.isEmpty())command+=" && ";
            command+="("+a+" && "+b+")";
        }
        return command;
    }

    public static boolean C(String str) {
        return str != null && str.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+");
    }

    public static boolean a(ApplicationInfo applicationInfo) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.angleLibrariesPresent(applicationInfo);
    }

    public static boolean b(Context context) {
        return context.getSharedPreferences("zayon_gfx_state", 0).getBoolean("applied", false) || context.getApplicationContext().getSharedPreferences("zayon_gfx_keep", 0).getBoolean("applied", false) || !context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0).getAll().isEmpty();
    }

    /** The two legacy native controls must use the same verified capability as apply. */
    public static boolean legacyGraphicsControlsAvailable() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.legacyGraphicsControlsAvailable();
    }

    public static synchronized boolean c(Context context, String str, BooleanSupplier booleanSupplier) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.applyGraphics(context, str, booleanSupplier);
    }

    public static boolean appendAvailable(StringBuilder out, Supplier<String> operation, String warning) {
        try {
            String command = operation.get();
            if (nonempty(command)) {
                out.append(command);
                return true;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            AppLogStore.warn("gamespace", warning, unavailable);
            return false;
        }
        AppLogStore.warn("gamespace", warning);
        return false;
    }

    // Read-only verification of Android's own min/peak setting, never game FPS.
    // Exit 0 from a generated native command is not proof these values changed.
    static final String REFRESH_READBACK = "settings get system peak_refresh_rate && settings get system min_refresh_rate";
    public static boolean refreshSettingConfirmed(PrivilegeManager privilege, int hz) {
        try {
            iu result = privilege.l(REFRESH_READBACK);
            if (result != null && result.a() && result.a != null) {
                String[] values = result.a.trim().split("\\r?\\n", -1);
                if (values.length == 2 && Math.abs(Double.parseDouble(values[0].trim()) - hz) < .1
                        && Math.abs(Double.parseDouble(values[1].trim()) - hz) < .1) return true;
            }
        } catch (RuntimeException | LinkageError unavailable) { /* no confirmation */ }
        AppLogStore.warn("gamespace", "Taxa de atualização sem leitura confirmada");
        return false;
    }

    /** Rate read back from system settings after a confirmed command; not a measurement of the display. */
    public static int confirmedRefreshRate(Context context, String pkg) {
        if (pkg == null || BatterySaver.isBatterySaverOn(context)) return 0;
        SharedPreferences state = context.getSharedPreferences("zayon_gfx_state", 0);
        if (!state.getBoolean("applied", false) || !pkg.equals(state.getString("pkg", null))
                || state.getBoolean("commandPending", false) || (state.getInt("mask", 0) & 1) == 0) return 0;
        return state.getInt("refresh_dispatched_hz", 0);
    }

    /** Save the UI choice and confirm the actual refresh command before the overlay reports success. */
    public static synchronized boolean updateRefreshRate(Context context, String pkg, int hz) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.changeRefreshRate(context, pkg, hz);
    }

    public static String d(String str) {
        return b60.o(new StringBuilder(), d, "_", str);
    }

    public static String e(String str) {
        return b60.o(new StringBuilder(), e, "_", str);
    }

    public static void f(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.applyGameProfile(context, v1Var, str, t20Var);
    }

    public static boolean g(Context context, String str) {
        if (!C(str)) {
            return false;
        }
        PrivilegeManager v1VarE = PrivilegeManager.e(context);
        if (v1VarE.n() == null) {
            return false;
        }
        return GameSpaceRestartProbe.queryBlocking(context, str, 8000L) == GameSpaceRestartProbe.Result.RUNNING;
    }

    public static void h(PrivilegeManager v1Var, SharedPreferences sharedPreferences, String str) {
        String string = sharedPreferences.getString(str, null);
        if (string == null) {
            return;
        }
        String strD = d(str);
        String strE = e(str);
        String strI;
        try { strI = i(str, true, string); }
        catch (RuntimeException | LinkageError unavailable) {
            AppLogStore.warn("gamespace", "Restauração por jogo indisponível; backup preservado", unavailable);
            return;
        }
        if (!nonempty(strI)) return;
        StringBuilder sb = new StringBuilder("if ");
        sb.append(DisplayResolutionApplier.d(strD, strE));
        sb.append("; then :; elif pidof ");
        sb.append(str);
        sb.append(" >/dev/null; then ");
        b60.w(sb, DisplayResolutionApplier.c(strD, strE, str, strI), " ; else ", strI, "rm -f ");
        iu iuVarL = v1Var.l(pj.p(sb, strE, " ", strD, "; echo @gone; fi"));
        if (iuVarL.b < 0 || !iuVarL.a.contains("@gone")) {
            return;
        }
        sharedPreferences.edit().remove(str).commit();
    }

    public static String i(String str, boolean z, String str2) {
        boolean z2 = !str2.endsWith(",0") || Build.VERSION.SDK_INT == 33;
        StringBuilder sb = new StringBuilder();
        sb.append(ZyCore.ovCmd(23, 0, 0, 0, str, null));
        sb.append(z2 ? ZyCore.ovCmd(24, z ? 1 : 0, 0, 0, str, null) : "");
        return sb.toString();
    }

    public static String j(String str) {
        try {
            java.lang.Process processExec = Runtime.getRuntime().exec(new String[]{"getprop", str});
            try {
                BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(processExec.getInputStream()));
                try {
                    String line = bufferedReader.readLine();
                    String strTrim = line == null ? "" : line.trim();
                    bufferedReader.close();
                    processExec.destroy();
                    return strTrim;
                } catch (Throwable th) {
                    try {
                        bufferedReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                processExec.destroy();
                throw th3;
            }
        } catch (Exception unused) {
            return "";
        }
    }

    public static void k(StringBuilder sb, SharedPreferences sharedPreferences) {
        String string = sharedPreferences.getString("o_user", null);
        sb.append(r(0, sharedPreferences.getString("o_peak", null)));
        sb.append(r(1, sharedPreferences.getString("o_min", null)));
        sb.append(ZyCore.ovCmd(20, 2, (sharedPreferences.contains("o_user") && (string == null || string.isEmpty() || "null".equals(string))) ? 0 : 1, 0, string, null));
    }

    public static String refreshRestoreCommand(SharedPreferences prefs) {
        String user = prefs.getString("o_user", null);
        String peak = r(0, prefs.getString("o_peak", null));
        String min = r(1, prefs.getString("o_min", null));
        String mode = ZyCore.ovCmd(20, 2,
                prefs.contains("o_user") && (user == null || user.isEmpty() || "null".equals(user)) ? 0 : 1,
                0, user, null);
        if (!nonempty(peak) || !nonempty(min) || !nonempty(mode)) return null;
        return peak + min + mode;
    }

    public static String l(int i2, SharedPreferences sharedPreferences) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? "" : effects.refreshApplyCommand(i2, sharedPreferences);
    }

    /** Reports only texture configuration readback, independent of other graphics adjustments. */
    public static boolean textureConfirmed(Context context,String pkg,GfxGameConfig profile) {
        if(!profile.k||!(profile.m>0||profile.n||profile.o))return true;
        SharedPreferences keep=context.getApplicationContext().getSharedPreferences("zayon_gfx_keep",0);
        String signature=profile.g+","+profile.m+","+profile.n+","+profile.o;
        return pkg!=null&&pkg.equals(keep.getString("pkg",null))&&signature.equals(keep.getString("sig",null))
                &&(keep.getInt("mask",0)&6)!=0&&keep.getBoolean("applied",false)
                &&keep.getBoolean("textureAccepted",false);
    }

    public static boolean scopedAngleTexture() {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.scopedAngleTexture();
    }

    public static boolean hasTextureAccess(GfxGameConfig profile) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.hasTextureAccess(profile);
    }

    public static boolean textureSupported(Context context, String pkg) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects != null && effects.textureSupported(context, pkg);
    }

    public static String[] angleSnapshot(SharedPreferences p,String prefix) {
        String[] out=new String[AngleTextureProfile.KEYS.length];
        for(int i=0;i<out.length;i++){out[i]=p.getString(prefix+i,null);if(out[i]==null)return null;}
        return out;
    }

    public static String[] readScopedAngle(PrivilegeManager p) {
        String[] out=new String[AngleTextureProfile.KEYS.length];
        for(int i=0;i<out.length;i++){
            iu r=p.l("v=$(settings get global "+AngleTextureProfile.KEYS[i]+") && printf '@b\\n%s\\n@e\\n' \"$v\"");
            out[i]=TextureRuntimeEvidence.settingSnapshot(r.b,r.a);if(out[i]==null)return null;
        }
        return out;
    }



    public static boolean nonempty(String s){return s!=null&&!s.trim().isEmpty();}

    public static String readTextureOverride(PrivilegeManager p) {
        String command=ZyCore.vxCmd(0,0,0,0,null,null);
        if(!nonempty(command))return null;
        iu r=p.l(command);
        return TextureRuntimeEvidence.overrideRead(r.b,r.a);
    }

    private static String readTextureOverrideForRestore(PrivilegeManager p) {
        // Pure readback does not need the native renderer's command generator,
        // particularly when restoring after a service or authorization loss.
        iu r=p.l("v=$(getprop debug.angle.feature_overrides_enabled) && printf '@c\\n%s\\n@z\\n' \"$v\"");
        return TextureRuntimeEvidence.overrideRead(r.b,r.a);
    }

    public static String readAngleSetting(PrivilegeManager p, boolean pkgs) {
        String key="angle_gl_driver_selection_"+(pkgs?"pkgs":"values");
        iu r=p.l("v=$(settings get global "+key+") && printf '@b\\n%s\\n@e\\n' \"$v\"");
        return TextureRuntimeEvidence.settingSnapshot(r.b,r.a);
    }

    public static boolean textureReadback(PrivilegeManager p,String pkg,String command) {
        return TextureRuntimeEvidence.applicationConfirmed(0,pkg,
                TextureRuntimeEvidence.expectedOverride(command),readTextureOverride(p),
                readAngleSetting(p,true),readAngleSetting(p,false));
    }

    private static String legacyAngleBackup(PrivilegeManager p,boolean pkgs){
        String path="/data/local/tmp/zayon_oa"+(pkgs?"p":"v");
        iu r=p.l("if [ -f "+path+" ]; then echo @b; cat "+path+" && echo @e; fi");
        return TextureRuntimeEvidence.settingSnapshot(r.b,r.a);
    }

    /* JADX WARN: Code duplicated, block: B:15:0x0034  */
    public static void m(Context context, PrivilegeManager v1Var, String str, GfxGameConfig t20Var) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        if (effects != null) effects.applyTexture(context, v1Var, str, t20Var);
    }

    public static GfxGameConfig n(Context context, String str) {
        return GfxGameConfig.c(context.getSharedPreferences("zayon_gfx", 0).getString(str, null));
    }

    public static GfxDeviceCapabilities o(Context context) {
        GfxDeviceCapabilities u20VarQ = q();
        boolean z = false;
        SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_mr_caps", 0);
        if (sharedPreferences.getString("sat_key", "").equals(p(context)) && sharedPreferences.getBoolean("sat", false)) {
            z = true;
        }
        u20VarQ.b = z;
        return u20VarQ;
    }

    public static String p(Context context) {
        String str;
        ShellBackend dc1VarN = PrivilegeManager.e(context).n();
        int iA = dc1VarN == null ? 1 : dc1VarN.a();
        if (iA == 1) {
            str = "NONE";
        } else if (iA == 2) {
            str = "ADB";
        } else if (iA == 3) {
            str = "SHIZUKU";
        } else {
            if (iA != 4) {
                throw null;
            }
            str = "ROOT";
        }
        return str + "|" + Build.FINGERPRINT;
    }

    public static GfxDeviceCapabilities q() {
        int i2 = 0;
        GfxDeviceCapabilities u20Var = new GfxDeviceCapabilities();
        int i3 = Build.VERSION.SDK_INT;
        u20Var.a = i3 >= 33;
        String strJ = j("ro.surface_flinger.enable_frame_rate_override");
        u20Var.d = u20Var.a && ("true".equals(strJ) || (strJ.isEmpty() && i3 >= 34));
        try {
            Resources system = Resources.getSystem();
            int identifier = system.getIdentifier("config_availableColorModes", "array", "android");
            if (identifier != 0) {
                i2 = 0;
                for (int i4 : system.getIntArray(identifier)) {
                    try {
                        int i5 = 0;
                        while (true) {
                            int[] iArr = c;
                            if (i5 < 3) {
                                if (i4 == iArr[i5]) {
                                    i2 |= 1 << i5;
                                }
                                i5++;
                            }
                        }
                    } catch (RuntimeException unused) {
                    }
                }
            } else {
                i2 = 0;
            }
        } catch (RuntimeException unused2) {
        }
        u20Var.c = i2 == 7;
        return u20Var;
    }

    public static String r(int i2, String str) {
        return ZyCore.ovCmd(20, i2, 0, 0, str, null);
    }

    public static synchronized void s(Context context, BooleanSupplier booleanSupplier) {
        try {
            if (booleanSupplier.getAsBoolean()) {
                return;
            }
            PrivilegeManager v1VarE = PrivilegeManager.e(context);
            if (v1VarE.n() == null) {
                return;
            }
            SharedPreferences sharedPreferences = context.getSharedPreferences("zayon_gfx_state", 0);
            if (sharedPreferences.getBoolean("applied", false)) {
                u(context, v1VarE, sharedPreferences);
            }
            if (booleanSupplier.getAsBoolean()) return;
            t(v1VarE, context.getApplicationContext().getSharedPreferences("zayon_gfx_keep", 0));
            if (booleanSupplier.getAsBoolean()) return;
            w(v1VarE, context);
        } catch (Throwable th) {
            throw th;
        }
    }

    public static boolean t(PrivilegeManager p, SharedPreferences prefs) {
        if(!prefs.getBoolean("applied",false))return true;
        prefs.edit().remove("textureAccepted").apply();
        int mask=prefs.getInt("mask",0);
        if((mask&4)!=0){
            String[] before=angleSnapshot(prefs,"angle_old_"),after=angleSnapshot(prefs,"angle_new_");
            if(before==null||after==null){AppLogStore.warn("texture","Backup ANGLE incompleto");return false;}
            // If the device already restored the exact original state, only retire the watchdog.
            String[] current=readScopedAngle(p);
            if(!AngleTextureProfile.matches(before,current)){
                iu restored=p.l(AngleTextureProfile.restore(before,after));
                if(!restored.a()||!AngleTextureProfile.matches(before,readScopedAngle(p))){
                    AppLogStore.warn("texture","Restauração ANGLE não confirmada; backup preservado");return false;
                }
            }
            if(!p.l(DisplayResolutionApplier.g(d,e)).a())return false;
            SharedPreferences.Editor clear=prefs.edit().remove("applied").remove("pkg").remove("mask").remove("sig");
            for(int i=0;i<before.length;i++)clear.remove("angle_old_"+i).remove("angle_new_"+i);
            return clear.commit();
        }
        String backupOverride=prefs.getString("o_c",null);
        String backupPkgs=prefs.getString("o_a",null), backupValues=prefs.getString("o_b",null);
        if((mask&1)!=0){
            if(backupPkgs==null)backupPkgs=legacyAngleBackup(p,true);
            if(backupValues==null)backupValues=legacyAngleBackup(p,false);
            if(backupPkgs==null||backupValues==null){
                AppLogStore.warn("texture","Restauração pendente: estado ANGLE anterior incompleto");
                return false;
            }
            if(!prefs.edit().putString("o_a",backupPkgs).putString("o_b",backupValues).commit())return false;
        }
        String restore=B(prefs);
        if(!nonempty(restore)||((mask&2)!=0&&backupOverride==null)){
            AppLogStore.warn("texture","Restauração pendente: estado anterior incompleto");
            return false;
        }
        iu result=p.l(restore);
        boolean confirmed=TextureRuntimeEvidence.restorationConfirmed(result.b,mask,backupOverride,
                (mask&2)!=0?readTextureOverrideForRestore(p):null,backupPkgs,
                (mask&1)!=0?readAngleSetting(p,true):null,backupValues,
                (mask&1)!=0?readAngleSetting(p,false):null);
        if(!confirmed){
            AppLogStore.warn("texture","Restauração não confirmada; backup preservado");
            return false;
        }
        if((mask&1)!=0&&!p.l("if [ -f /data/local/tmp/zayon_oap ]; then mv -f /data/local/tmp/zayon_oap /data/local/tmp/zayon_oapd; fi && if [ -f /data/local/tmp/zayon_oav ]; then mv -f /data/local/tmp/zayon_oav /data/local/tmp/zayon_oavd; fi").a())return false;
        if(!p.l(DisplayResolutionApplier.g(d,e)).a())return false;
        return prefs.edit().remove("applied").remove("textureAccepted").remove("pkg").remove("mask").remove("sig").remove("o_a").remove("o_b").remove("o_c").commit();
    }

    public static void u(Context context, PrivilegeManager v1Var, SharedPreferences sharedPreferences) {
        int i2 = sharedPreferences.getInt("mask", 0);
        String string = sharedPreferences.getString("pkg", "");
        // Restore independently understood Android settings even if the native
        // bundle has already been revoked. Keep unresolved opaque masks/journals.
        if ((i2 & 1) != 0) {
            EffectRecovery.restore(v1Var, sharedPreferences, sharedPreferences.contains("saved_peak_safe") ? "saved_peak_safe" : "o_peak", "system peak_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
            EffectRecovery.restore(v1Var, sharedPreferences, sharedPreferences.contains("saved_min_safe") ? "saved_min_safe" : "o_min", "system min_refresh_rate", "null|[0-9]+(?:\\.[0-9]+)?");
        }
        if ((i2 & 32) != 0 && EffectRecovery.restore(v1Var, sharedPreferences, "o_gd",
                "global updatable_driver_production_opt_in_apps", "null|[A-Za-z0-9_.,]+")) {
            i2 &= ~32;
            sharedPreferences.edit().putInt("mask", i2).commit();
        }
        if ((i2 & 512) != 0) {
            boolean wa = EffectRecovery.restore(v1Var, sharedPreferences, "o_wa", "global window_animation_scale", "null|[0-9]+(?:\\.[0-9]+)?");
            boolean ta = EffectRecovery.restore(v1Var, sharedPreferences, "o_ta", "global transition_animation_scale", "null|[0-9]+(?:\\.[0-9]+)?");
            boolean ad = EffectRecovery.restore(v1Var, sharedPreferences, "o_ad", "global animator_duration_scale", "null|[0-9]+(?:\\.[0-9]+)?");
            if (wa && ta && ad) {
                i2 &= ~512;
                sharedPreferences.edit().putInt("mask", i2).commit();
            }
        }
        StringBuilder sb = new StringBuilder();
        if ((i2 & 1) != 0) {
            String command;
            try {
                command = refreshRestoreCommand(sharedPreferences);
            } catch (RuntimeException | LinkageError unavailable) {
                AppLogStore.warn("gamespace", "Restauração da taxa de atualização indisponível; backup preservado", unavailable);
                return;
            }
            if (!nonempty(command)) {
                AppLogStore.warn("gamespace", "Restauração da taxa de atualização indisponível; backup preservado");
                return;
            }
            sb.append(command);
        }
        if ((i2 & 2) != 0) {
            if (!appendAvailable(sb, () -> ZyCore.ovCmd(21, 0, 0, 0, null, null), "Restauração de saturação indisponível; backup preservado")) return;
        }
        if ((i2 & 4) != 0) {
            if (!appendAvailable(sb, () -> r(3, sharedPreferences.getString("o_cm", null)), "Restauração de cor indisponível; backup preservado")) return;
        }
        if ((i2 & 8) != 0 && C(string)) {
            SharedPreferences sharedPreferences2 = context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0);
            if (!sharedPreferences2.contains(string)) {
                SharedPreferences.Editor editorEdit = sharedPreferences2.edit();
                StringBuilder sb2 = new StringBuilder("0,0,");
                sb2.append((i2 & 128) != 0 ? 1 : 0);
                editorEdit.putString(string, sb2.toString()).commit();
            }
            h(v1Var, sharedPreferences2, string);
        }
        if ((i2 & 16) != 0) {
            if (!appendAvailable(sb, () -> ZyCore.ovCmd(22, 0, 0, 0, null, null), "Restauração de MSAA indisponível; backup preservado")) return;
        }
        if ((i2 & 32) != 0) {
            if (!appendAvailable(sb, () -> r(4, sharedPreferences.getString("o_gd", null)), "Restauração de driver indisponível; backup preservado")) return;
        }
        if ((i2 & 64) != 0) {
            if (!appendAvailable(sb, () -> ZyCore.vxCmd(2, 0, 0, 0, null, null), "Restauração gráfica indisponível; backup preservado")) return;
        }
        if ((i2 & 128) != 0 && !context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0).contains(string)) {
            if (!appendAvailable(sb, () -> ZyCore.ovCmd(24, 0, 0, 0, string, null), "Restauração por jogo indisponível; backup preservado")) return;
        }
        if ((i2 & 256) != 0) {
            if (!appendAvailable(sb, () -> ZyCore.ovCmd(25, 0, 0, 0, null, null), "Restauração de ajuste gráfico indisponível; backup preservado")) return;
        }
        if ((i2 & 512) != 0) {
            if (!appendAvailable(sb, () -> r(5, sharedPreferences.getString("o_wa", null)), "Restauração de animação indisponível; backup preservado")
                    || !appendAvailable(sb, () -> r(6, sharedPreferences.getString("o_ta", null)), "Restauração de animação indisponível; backup preservado")
                    || !appendAvailable(sb, () -> r(7, sharedPreferences.getString("o_ad", null)), "Restauração de animação indisponível; backup preservado")) return;
        }
        if (sb.length() <= 0) {
            if (sharedPreferences.getBoolean("commandPending", false) && i2 != 0) {
                AppLogStore.warn("gamespace", "Restauração gráfica pendente sem comando; backup preservado");
                return;
            }
            sharedPreferences.edit().clear().commit();
            return;
        }
        iu restored = v1Var.l(sb.toString());
        if (restored != null && restored.a()) {
            sharedPreferences.edit().clear().commit();
        } else {
            AppLogStore.warn("gamespace", "Restauração de perfil gráfico sem confirmação; backup preservado");
        }
    }

    public static void v(Context context, String str, GfxGameConfig t20Var) {
        SharedPreferences.Editor editorEdit = context.getSharedPreferences("zayon_gfx", 0).edit();
        if (t20Var.f()) {
            editorEdit.remove(str);
        } else {
            editorEdit.putString(str, t20Var.e());
        }
        editorEdit.apply();
    }

    public static void w(PrivilegeManager v1Var, Context context) {
        SharedPreferences sharedPreferences = context.getApplicationContext().getSharedPreferences("zayon_gfx_game", 0);
        for (String str : sharedPreferences.getAll().keySet()) {
            if (C(str)) {
                h(v1Var, sharedPreferences, str);
            } else {
                sharedPreferences.edit().remove(str).commit();
            }
        }
    }

    public static HashMap x(String str) {
        return parseFields(str, false);
    }

    private static HashMap parseFields(String str, boolean keepTrailingEmpty) {
        HashMap map = new HashMap();
        String strSubstring = null;
        for (String str2 : str.split("\n", keepTrailingEmpty ? -1 : 0)) {
            String strTrim = str2.trim();
            if (strTrim.startsWith("@")) {
                strSubstring = strTrim.substring(1);
            } else if (strSubstring != null && !map.containsKey(strSubstring)) {
                map.put(strSubstring, strTrim);
            }
        }
        return map;
    }

    public static boolean y(Context context, String str) {
        // Legacy nov_ flags were created even from an empty/failed aggregated
        // GPU dump. They cannot prove runtime or APK-version incompatibility.
        return false;
    }

    public static int z(Context context) {
        CloudGameEffects effects = CloudGameEffects.orNull();
        return effects == null ? 0 : effects.graphicsSupportFlags(context);
    }
}
