package com.example.data.games

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.provider.Settings

/** Installed source of factual package and UsageStats observations.
 * Permission, self-exclusion and the requested package subset remain here.
 * Classification, sorting, visual formatting and icon rasterization belong
 * to the verified, protected CloudGameCatalog module. */
object PlaytimeCollector {

    data class ObservedApp(
        val packageName: String,
        val label: String,
        /** Actual reported foreground time; null when inaccessible or absent. */
        val playtimeMinutes: Long?,
        /** Category is available only on API 26+. */
        val category: Int?,
        val legacyGameFlag: Boolean
    )

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        return appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    /** Intent do fluxo de concessão (tela de Acesso a dados de uso do sistema). */
    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Minutos em primeiro plano do pacote; nulo sem acesso ou sem registro. */
    fun playtimeMinutes(context: Context, packageName: String): Long? {
        if (!hasUsageAccess(context)) return null
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return null
        val stats = try {
            usageStatsManager.queryAndAggregateUsageStats(0L, System.currentTimeMillis())
        } catch (failure: RuntimeException) {
            com.example.data.logs.AppLogStore.warn("playtime", "Consulta de tempo de uso falhou: ${failure.javaClass.simpleName}")
            null
        } ?: return null
        return stats[packageName]?.totalTimeInForeground?.div(60000)
    }

    /** Facts, in package-manager order; only the elected presentation
     * label source differs between the Home/picker and Game Space catalogs. */
    fun observeLaunchable(context: Context, packages: Set<String>?, applicationLabel: Boolean): List<ObservedApp> {
        if (packages != null && packages.isEmpty()) return emptyList()
        val pm: PackageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = try {
            pm.queryIntentActivities(intent, 0)
        } catch (failure: Exception) {
            com.example.data.logs.AppLogStore.warn("playtime", "Consulta de aplicativos lançáveis falhou: ${failure.javaClass.simpleName}")
            emptyList()
        }
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        val usageStats = if (hasUsageAccess(context) && usageStatsManager != null) {
            try {
                usageStatsManager.queryAndAggregateUsageStats(0L, System.currentTimeMillis())
            } catch (failure: RuntimeException) {
                com.example.data.logs.AppLogStore.warn("playtime", "Consulta agregada de uso falhou: ${failure.javaClass.simpleName}")
                null
            }
        } else {
            null
        }
        val seen = HashSet<String>()
        val entries = ArrayList<ObservedApp>()
        for (info in activities) {
            val appInfo: ApplicationInfo = info.activityInfo?.applicationInfo ?: continue
            val pkg = appInfo.packageName
            if (packages != null && pkg !in packages) continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = try {
                (if (applicationLabel) appInfo.loadLabel(pm) else info.loadLabel(pm))?.toString()?.trim()
            } catch (_: Exception) {
                null
            } ?: pkg
            val minutes = usageStats?.get(pkg)?.totalTimeInForeground?.div(60000)
            val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appInfo.category else null
            val legacyGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            entries.add(ObservedApp(pkg, label, minutes, category, legacyGame))
        }
        return entries
    }

    /** Look up the actual installed drawable. Scaling and rendering are
     * presentation details handled by the cloud module. */
    fun loadIcon(context: Context, packageName: String): Drawable? {
        val pm: PackageManager = context.packageManager
        return try {
            pm.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            try {
                pm.defaultActivityIcon
            } catch (_: Exception) {
                null
            }
        }
    }
}
