package com.example.cloud.features;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;
import com.example.ui.zayon.AngleTextureProfile;
import com.example.ui.zayon.GfxGameConfig;
import com.example.ui.zayon.GfxProfileApplier;
import com.example.ui.zayon.pj;
import com.zayon.optimize.core.ZyCore;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipFile;
import static com.example.ui.zayon.GfxProfileApplier.*;

/** Active texture capability policy, supplied only with the verified cloud effects. */
final class CloudGraphicsPolicy {
    private CloudGraphicsPolicy() {}

    static void warm(Context context, BooleanSupplier authorized) {
        if (!authorized.getAsBoolean() || GfxProfileApplier.i >= 0) return;
        synchronized (GfxProfileApplier.j) {
            if (!authorized.getAsBoolean() || GfxProfileApplier.i >= 0) return;
            int reason = ZyCore.vxReason();
            int hint = (reason == 0 || reason == 1) ? 0 : supportFlags(context.getApplicationContext());
            if (!authorized.getAsBoolean()) return;
            ZyCore.vxHint(hint);
            GfxProfileApplier.i = hint;
        }
    }

    static boolean textureBadgeSupported(Context context, BooleanSupplier authorized) {
        if (!authorized.getAsBoolean()) return false;
        warm(context, authorized);
        return authorized.getAsBoolean() && ZyCore.vxState() && authorized.getAsBoolean();
    }

    static boolean angleLibrariesPresent(ApplicationInfo applicationInfo) {
        boolean zIs64Bit = Process.is64Bit();
        String[] strArr = zIs64Bit ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        if (strArr.length == 0) {
            return false;
        }
        String strO = pj.o(new StringBuilder("lib/"), strArr[0], "/");
        String str = applicationInfo.sourceDir;
        String str2 = h;
        String str3 = g;
        if (str != null) {
            try {
                ZipFile zipFile = new ZipFile(applicationInfo.sourceDir);
                try {
                    if (zipFile.getEntry(strO + str3) != null) {
                        if (zipFile.getEntry(strO + str2) != null) {
                            zipFile.close();
                            return true;
                        }
                    }
                    zipFile.close();
                } catch (Throwable th) {
                    try {
                        zipFile.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (IOException | RuntimeException unused) {
            }
        }
        String str4 = applicationInfo.nativeLibraryDir;
        return str4 != null && str4.endsWith("64") == zIs64Bit && new File(str4, str3).exists() && new File(str4, str2).exists();
    }

    static boolean legacyGraphicsControlsAvailable(BooleanSupplier authorized) {
        try {
            return authorized.getAsBoolean() && ZyCore.premiumVerified() && authorized.getAsBoolean();
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }


    static boolean scopedAngleTexture(BooleanSupplier authorized) {
        return authorized.getAsBoolean() && Build.VERSION.SDK_INT >= 35;
    }

    // Android 15 per-app settings retain the original entitlement distinction.
    static boolean hasTextureAccess(GfxGameConfig profile, BooleanSupplier authorized) {
        if (!authorized.getAsBoolean()) return false;
        if (Build.VERSION.SDK_INT >= 35 || profile.m != 3) return authorized.getAsBoolean();
        if (ZyCore.premiumVerified()) return authorized.getAsBoolean();
        return authorized.getAsBoolean() && ZyCore.featureActive(2) && authorized.getAsBoolean();
    }

    static boolean textureSupported(Context context, String pkg, BooleanSupplier authorized) {
        if (!authorized.getAsBoolean() || !C(pkg) || y(context,pkg)) return false;
        if(Build.VERSION.SDK_INT >= 35){
            String lib=Process.is64Bit()?"lib64":"lib";
            if(AngleTextureProfile.systemLibrariesPresent(new File("/system/"+lib)))return authorized.getAsBoolean();
            if((supportFlags(context)&1)!=0)return authorized.getAsBoolean();
        }
        try { return textureBadgeSupported(context, authorized); }
        catch(RuntimeException|LinkageError unrecognized){return false;}
    }

    static int supportFlags(Context context) {
        int i2 = Build.FINGERPRINT.equals(context.getApplicationContext().getSharedPreferences("zayon_gfx_keep", 0).getString("tcf", null)) ? 4 : 0;
        try {
            PackageManager packageManager = context.getPackageManager();
            if (packageManager.hasSystemFeature("android.hardware.vulkan.version", 4198400)) {
                i2 |= 2;
            }
            List<ResolveInfo> listQueryIntentActivities = packageManager.queryIntentActivities(new Intent(f), 1048576);
            if (listQueryIntentActivities.size() != 1) {
                return i2;
            }
            ApplicationInfo applicationInfo = listQueryIntentActivities.get(0).activityInfo.applicationInfo;
            Intent intent = new Intent("android.intent.action.MAIN").addCategory("android.intent.category.LAUNCHER").setPackage(applicationInfo.packageName);
            if ((1 & applicationInfo.flags) == 0 || !packageManager.queryIntentActivities(intent, 0).isEmpty()) {
                return i2;
            }
            int i3 = i2 | 8;
            try {
                return angleLibrariesPresent(applicationInfo) ? i2 | 9 : i3;
            } catch (RuntimeException unused) {
                return i3;
            }
        } catch (RuntimeException unused2) {
            return i2;
        }
    }
}
