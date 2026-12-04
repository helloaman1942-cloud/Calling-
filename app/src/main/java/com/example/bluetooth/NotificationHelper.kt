package com.example.bluetooth

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.telecom.CallActionReceiver
import com.example.telecom.CallActivity

object NotificationHelper {
    const val CHANNEL_BT_SERVICE = "viva_bt_service"
    const val CHANNEL_BT_ALERTS = "viva_bt_alerts"
    const val CHANNEL_INCOMING_CALL = "viva_incoming_calls"
    const val CHANNEL_FIND_PHONE = "viva_find_phone"

    const val NOTIF_ID_BT_SERVICE = 1001
    const val NOTIF_ID_BT_ALERT = 1002
    const val NOTIF_ID_CALL = 2001
    const val NOTIF_ID_FIND_PHONE = 3001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val serviceChannel = NotificationChannel(
            CHANNEL_BT_SERVICE,
            "Bluetooth Companion Link",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps VIVA Bluetooth calling and HFP status active"
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_BT_ALERTS,
            "Connection Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Notifies when your Bluetooth watch or headset disconnects or reconnects"
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val callChannel = NotificationChannel(
            CHANNEL_INCOMING_CALL,
            "Incoming & Active Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Displays incoming and ongoing VIVA Bluetooth call controls"
            setSound(
                ringtoneUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
        }

        val findPhoneChannel = NotificationChannel(
            CHANNEL_FIND_PHONE,
            "Find My Phone Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Active Find My Phone alarm controls"
        }

        manager.createNotificationChannels(
            listOf(serviceChannel, alertsChannel, callChannel, findPhoneChannel)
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

    fun postIncomingCallNotification(
        context: Context,
        callerName: String,
        callerNumber: String,
        isRinging: Boolean
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val fullScreenIntent = Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            21,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_INCOMING_CALL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(callerName)
            .setContentText(if (isRinging) "Incoming call • $callerNumber" else "Ongoing call • $callerNumber")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(fullScreenPending)

        if (isRinging) {
            builder.setFullScreenIntent(fullScreenPending, true)
            val answerIntent = PendingIntent.getBroadcast(
                context,
                22,
                Intent(context, CallActionReceiver::class.java).apply {
                    action = CallActionReceiver.ACTION_ANSWER_CALL
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val rejectIntent = PendingIntent.getBroadcast(
                context,
                23,
                Intent(context, CallActionReceiver::class.java).apply {
                    action = CallActionReceiver.ACTION_REJECT_CALL
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Answer", answerIntent)
            builder.addAction(0, "Reject", rejectIntent)
        } else {
            val endIntent = PendingIntent.getBroadcast(
                context,
                24,
                Intent(context, CallActionReceiver::class.java).apply {
                    action = CallActionReceiver.ACTION_END_CALL
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "End Call", endIntent)
        }

        context.getSystemService(NotificationManager::class.java)
            ?.notify(NOTIF_ID_CALL, builder.build())
    }

    fun cancelCallNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_ID_CALL)
    }

    fun postFindPhoneAlarmNotification(context: Context) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val stopIntent = PendingIntent.getBroadcast(
            context,
            31,
            Intent(context, CallActionReceiver::class.java).apply {
                action = CallActionReceiver.ACTION_STOP_FIND_PHONE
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
            .setContentTitle("Find My Phone Alarm Active")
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
