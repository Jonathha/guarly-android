package com.example.ui.zayon;

import com.example.cloud.ui.GameSpaceDefaults;
import com.example.cloud.ui.CloudGfxPresetPolicy;
import com.example.cloud.ui.CloudUiRuntime;
import com.example.data.logs.AppLogStore;

/*
 * Recovered from ORIGINAIS/Zayon_v1.0.6(14)_src/smali/t20.smali (original class name: t20), cross-checked
 * against the smali (fields a..t, <init>, a(), b(int,int,int), c(String), d(u20), e(), f()).
 *
 * Per-game graphics/GFX configuration model serialized in "zayon_gfx" SharedPreferences
 * (used by v20, p00, GameSpaceActivity, and u20 capability gating via d(u20)).
 */
public final class GfxGameConfig {
    public int a;
    public boolean f;
    public int g;
    public int h;
    public boolean i;
    public int j;
    public boolean k;
    public int l;
    public boolean n;
    public boolean o;
    public boolean p;
    public int s;
    public int b = 10;
    public int c = -1;
    public int d = 100;
    public int e = 4;
    public int m = 1;
    private final GameSpaceDefaults defaults = GameSpaceDefaults.current();
    private boolean hasSavedPreset;
    public int q = defaults.resolutionPercent;
    public int r = 10;
    public int t = defaults.fpsOption;

    /** Explicit reset of the opt-in graphics preset. New inactive profiles
     * keep neutral saturation and color: on devices without resolution control
     * these two fields themselves decide whether the profile is active. */
    public static GfxGameConfig defaultsForExplicitPreset() {
        GfxGameConfig profile = new GfxGameConfig();
        profile.r = profile.defaults.saturationTenths;
        profile.s = profile.defaults.colorOption;
        return profile;
    }

    public static int b(int i, int i2, int i3) {
        return Math.max(i2, Math.min(i3, i));
    }

    public static GfxGameConfig c(String str) {
        GfxGameConfig t20Var = new GfxGameConfig();
        if (str != null) {
            try {
                String[] strArrSplit = str.split(",");
                int i = Integer.parseInt(strArrSplit[0]);
                if (i <= 0) {
                    i = 0;
                } else if (strArrSplit.length < 15) {
                    int[] iArr = GfxProfileApplier.a;
                    if (i < 4) {
                        i = iArr[i];
                    }
                }
                t20Var.a = i;
                t20Var.b = b(Integer.parseInt(strArrSplit[1]), 8, 20);
                int i2 = Integer.parseInt(strArrSplit[2]);
                int[] iArr2 = GfxProfileApplier.a;
                t20Var.c = b(i2, -1, 2);
                t20Var.d = b(Integer.parseInt(strArrSplit[3]), 50, 100);
                t20Var.e = b(Integer.parseInt(strArrSplit[4]), 0, 4);
                t20Var.f = "1".equals(strArrSplit[5]);
                t20Var.g = b(Integer.parseInt(strArrSplit[6]), 0, 2);
                t20Var.h = b(Integer.parseInt(strArrSplit[7]), 0, 2);
                t20Var.i = "1".equals(strArrSplit[8]);
                t20Var.j = b(Integer.parseInt(strArrSplit[9]), 0, 2);
                if (strArrSplit.length >= 15) {
                    t20Var.k = "1".equals(strArrSplit[10]);
                    t20Var.l = Math.max(-1, Math.min(3, Integer.parseInt(strArrSplit[11])));
                    t20Var.m = Math.max(0, Math.min(4, Integer.parseInt(strArrSplit[12])));
                    t20Var.n = "1".equals(strArrSplit[13]);
                    t20Var.o = "1".equals(strArrSplit[14]);
                }
                if (strArrSplit.length >= 20) {
                    t20Var.p = "1".equals(strArrSplit[15]);
                    t20Var.q = b((Integer.parseInt(strArrSplit[16]) / 5) * 5, 50, 90);
                    t20Var.r = b(Integer.parseInt(strArrSplit[17]), 8, 20);
                    t20Var.s = b(Integer.parseInt(strArrSplit[18]), 0, 2);
                    t20Var.t = b(Integer.parseInt(strArrSplit[19]), 0, 3);
                    t20Var.hasSavedPreset = true;
                }
            } catch (RuntimeException unused) {
                return new GfxGameConfig();
            }
        }
        return t20Var;
    }

    public final boolean a() {
        return this.a <= 0 && this.b == 10 && this.c < 0 && this.d == 100 && this.e == 4 && !this.f && this.g != 1 && this.h == 0 && !this.i && this.j == 0 && !this.p;
    }

    public final GfxGameConfig d(GfxDeviceCapabilities capabilities) {
        return d(capabilities, CloudUiRuntime.gfxPresetPolicyOrNull());
    }

    // The host retains the original mapping for non-presentation/recovery paths.
    // A verified cloud revision can correct only the pure preset transformation.
    final GfxGameConfig d(GfxDeviceCapabilities capabilities, CloudGfxPresetPolicy policy) {
        GfxGameConfig applied = c(e());
        if (!this.p) return applied;

        CloudGfxPresetPolicy.Values values = null;
        if (policy != null) {
            try {
                values = policy.resolve(this.q, this.r, this.s, this.t);
                if (!validPresetValues(values)) {
                    AppLogStore.warn("gamespace", "Mapeamento do perfil Nuvem indisponível; usando o preset instalado", null);
                    values = null;
                }
            } catch (RuntimeException | LinkageError failure) {
                AppLogStore.warn("gamespace", "Falha no mapeamento do perfil Nuvem; usando o preset instalado", failure);
            }
        }
        if (values == null) {
            int colorMode = !capabilities.c ? applied.c : this.s == 0 ? -1 : GfxProfileApplier.c[this.s];
            values = new CloudGfxPresetPolicy.Values(this.q, this.r, colorMode, this.t >= 3 ? 4 : this.t);
        }

        // Cloud policy cannot grant a device capability or enable an inactive profile.
        if (capabilities.a) applied.d = values.resolutionPercent;
        if (capabilities.b) applied.b = values.saturationTenths;
        if (capabilities.c) applied.c = values.colorMode;
        if (capabilities.d) applied.e = values.fpsMode;
        return applied;
    }

    private static boolean validPresetValues(CloudGfxPresetPolicy.Values values) {
        return values != null
                && values.resolutionPercent >= 50 && values.resolutionPercent <= 100
                && values.saturationTenths >= 8 && values.saturationTenths <= 20
                && values.colorMode >= -1 && values.colorMode <= 2
                && values.fpsMode >= 0 && values.fpsMode <= 4;
    }

    public final String e() {
        return this.a + "," + this.b + "," + this.c + "," + this.d + "," + this.e + "," + (this.f ? 1 : 0) + "," + this.g + "," + this.h + "," + (this.i ? 1 : 0) + "," + this.j + "," + (this.k ? 1 : 0) + "," + this.l + "," + this.m + "," + (this.n ? 1 : 0) + "," + (this.o ? 1 : 0) + "," + (this.p ? 1 : 0) + "," + this.q + "," + this.r + "," + this.s + "," + this.t;
    }

    public final boolean f() {
        // Do not discard a stored non-baseline preset just because a later
        // cloud default now happens to match the saved values. Complete legacy
        // neutral configs still use the original discard semantics.
        boolean discardable = !hasSavedPreset || GameSpaceDefaults.matchesBaselinePreset(this.q, this.t);
        return discardable && a() && this.g == 0 && !this.k && this.l == 0 && this.m == 1
                && !this.n && !this.o && this.q == defaults.resolutionPercent
                && this.r == 10 && this.s == 0 && this.t == defaults.fpsOption;
    }
}
