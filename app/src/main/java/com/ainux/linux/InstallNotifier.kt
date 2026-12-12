package com.ainux.linux

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ainux.R

/**
 * Progress notifications for rootfs downloads, so an install keeps reporting while Ainux is in the
 * background. Notifications are only posted when the runtime permission is granted (Android 13+).
 */
class InstallNotifier(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_install),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = context.getString(R.string.notif_channel_install_desc) }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun update(title: String, progress: InstallProgress) {
        if (!canPost()) return
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(progress.stage)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.percent.coerceAtLeast(0), progress.indeterminate)
            .build()
        runCatching { manager.notify(ID, notification) }
    }

    fun finished(title: String, message: String) {
        post(title, message, ongoing = false)
    }

    private fun post(title: String, message: String, ongoing: Boolean) {
        if (!canPost()) return
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_check)
            .setContentTitle(title)
            .setContentText(message)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .build()
        runCatching { manager.notify(ID, notification) }
    }

    fun cancel() = runCatching { manager.cancel(ID) }

    private companion object {
        const val CHANNEL_ID = "ainux_install"
        const val ID = 2001
    }
}
