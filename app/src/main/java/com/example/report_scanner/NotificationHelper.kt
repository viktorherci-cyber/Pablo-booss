package com.example.report_scanner

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_SCANNER = "channel_report_scanner"
    const val CHANNEL_PANEL = "channel_floating_panel"
    const val NOTIF_ID_SCANNER = 1001
    const val NOTIF_ID_PANEL = 1002

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val scannerChannel = NotificationChannel(
                CHANNEL_SCANNER,
                context.getString(R.string.notif_channel_scanner),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Уведомление активного OCR-сканера репортов"
                setShowBadge(false)
            }
            val panelChannel = NotificationChannel(
                CHANNEL_PANEL,
                context.getString(R.string.notif_channel_panel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Уведомление независимой плавающей панели ADMIN"
                setShowBadge(false)
            }
            nm.createNotificationChannel(scannerChannel)
            nm.createNotificationChannel(panelChannel)
        }
    }

    fun buildScannerNotification(context: Context, stopIntent: Intent): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            context,
            11,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_SCANNER)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notif_scanner_title))
            .setContentText(context.getString(R.string.notif_scanner_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, context.getString(R.string.action_stop), stopPending)
            .build()
    }

    fun buildPanelNotification(context: Context, stopIntent: Intent): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            20,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            context,
            21,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(context, CHANNEL_PANEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notif_panel_title))
            .setContentText(context.getString(R.string.notif_panel_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, context.getString(R.string.action_stop), stopPending)
            .build()
    }
}
