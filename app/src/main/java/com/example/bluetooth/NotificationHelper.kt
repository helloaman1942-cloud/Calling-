package com.example.bluetooth

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.telecom.FindPhoneActionReceiver

object NotificationHelper {
    const val CHANNEL_BT_SERVICE = "viva_bt_service"
    const val CHANNEL_BT_ALERTS = "viva_bt_alerts"
    const val CHANNEL_FIND_PHONE = "viva_find_phone"

    const val NOTIF_ID_BT_SERVICE = 1001
    const val NOTIF_ID_BT_ALERT = 1002
    const val NOTIF_ID_FIND_PHONE = 3001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val serviceChannel = NotificationChannel(
            CHANNEL_BT_SERVICE,
            "Bluetooth Companion Link",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Maintains stable Bluetooth companion connection and reconnection status"
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_BT_ALERTS,
            "Connection Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when your Bluetooth companion disconnects or reconnects"
        }

        val findPhoneChannel = NotificationChannel(
            CHANNEL_FIND_PHONE,
            "Find My Device Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Active Find My Device alarm controls"
        }

        manager.createNotificationChannels(
            listOf(serviceChannel, alertsChannel, findPhoneChannel)
        )
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildServiceNotification(context: Context, statusText: String): Notification {
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_BT_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("VIVA Bluetooth")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .build()
    }

    fun postConnectionAlert(context: Context, title: String, message: String) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_BT_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(NOTIF_ID_BT_ALERT, notification)
    }

    fun postFindPhoneAlarmNotification(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val stopIntent = PendingIntent.getBroadcast(
            context,
            31,
            Intent(context, FindPhoneActionReceiver::class.java).apply {
                action = FindPhoneActionReceiver.ACTION_STOP_FIND_PHONE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            context,
            32,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_FIND_PHONE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Find My Device Alarm Active")
            .setContentText("Tap Stop Alarm to silence ringing and flashlight")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Alarm", stopIntent)
            .build()

        context.getSystemService(NotificationManager::class.java)
            ?.notify(NOTIF_ID_FIND_PHONE, notification)
    }

    fun cancelFindPhoneNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID_FIND_PHONE)
    }
}
