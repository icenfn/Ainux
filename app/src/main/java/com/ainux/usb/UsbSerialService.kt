package com.ainux.usb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ainux.R

/** Keeps USB serial traffic alive while the app is in the background. */
class UsbSerialService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel_usb), NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_usb)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_usb_running))
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
        return START_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "ainux_usb"
        private const val NOTIFICATION_ID = 1002
        const val ACTION_STOP = "com.ainux.action.STOP_USB"

        fun startOrStop(context: Context, start: Boolean) {
            if (start) context.startForegroundService(Intent(context, UsbSerialService::class.java)) else stop(context)
        }

        fun start(context: Context) {
            context.startForegroundService(Intent(context, UsbSerialService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UsbSerialService::class.java))
        }
    }
}
