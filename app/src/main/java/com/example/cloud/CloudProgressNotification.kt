package com.example.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.text.format.Formatter
import androidx.core.app.NotificationCompat

/** Never prompt for a new notification permission. Existing app permission is enough. */
internal class CloudProgressNotification(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var last = 0L
    fun update(done: Int, total: Int, bytes: Long, expected: Long) {
        if (manager == null || !manager.areNotificationsEnabled() ||
            Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val now = SystemClock.elapsedRealtime()
        if (now - last < 1000 && last != 0L && done != total) return
        last = now
        runCatching {
            if (Build.VERSION.SDK_INT >= 26)
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "Atualizações", NotificationManager.IMPORTANCE_LOW))
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val pending = launch?.let { PendingIntent.getActivity(context, ID, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
            val progress = cloudProgressDisplay(bytes, expected) { Formatter.formatShortFileSize(context, it) }
            manager.notify(ID, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Atualizando o aplicativo")
                .setContentText(progress.text)
                .setProgress(100, progress.percent, progress.indeterminate)
                .setContentIntent(pending).setOnlyAlertOnce(true).setOngoing(false).build())
        }
    }
    fun clear() { runCatching { manager?.cancel(ID) } }
    companion object { private const val CHANNEL = "guarly_cloud"; private const val ID = 8049 }
}

/** Text and bar use the same retained-byte progress; cached objects count as prepared. */
internal data class CloudProgressDisplay(val text: String, val percent: Int, val indeterminate: Boolean)

internal fun cloudProgressDisplay(bytes: Long, expected: Long, formatSize: (Long) -> String): CloudProgressDisplay {
    if (expected <= 0L) return CloudProgressDisplay("Preparando atualização…", 0, true)
    val prepared = bytes.coerceIn(0L, expected)
    val percent = if (prepared == expected) 100 else
        (prepared.toDouble() / expected * 100).toInt().coerceIn(0, 99)
    return CloudProgressDisplay("${formatSize(prepared)} de ${formatSize(expected)} · $percent%", percent, false)
}
