package com.pulsechat.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PulseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        getSharedPreferences("pulsechat", Context.MODE_PRIVATE).edit().putString("fcm_token", token).apply()
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val isCall = data["type"] == "incoming_call" || data["type"] == "call"
        val callId = data["callId"] ?: ""
        val title = data["title"] ?: if (isCall) "Incoming PulseChat Call" else "PulseChat"
        val body = data["body"] ?: if (isCall) "কল রিসিভ করতে ট্যাপ করুন" else "নতুন মেসেজ এসেছে"
        val channelId = if (isCall) "pulse_calls_v3" else "pulse_messages_v3"

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val rawSoundName = if (isCall) "ring" else "received"
        val rawResId = resources.getIdentifier(rawSoundName, "raw", packageName)
        val soundUri: Uri = if (rawResId != 0) {
            Uri.parse("android.resource://$packageName/$rawResId")
        } else {
            RingtoneManager.getDefaultUri(if (isCall) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                if (isCall) "Incoming Calls" else "Messages",
                if (isCall) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "PulseChat notifications"
                enableVibration(true)
                if (isCall) {
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(if (isCall) AudioAttributes.USAGE_NOTIFICATION_RINGTONE else AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                setSound(soundUri, attrs)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("callId", callId)
            putExtra("call_action", "open")
        }
        val openPending = PendingIntent.getActivity(
            this,
            (if (callId.isNotBlank()) callId.hashCode() else 1001),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isCall) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isCall) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_MESSAGE)
            .setSound(soundUri)
            .setAutoCancel(!isCall)
            .setContentIntent(openPending)

        if (isCall) {
            builder.setFullScreenIntent(openPending, true)
                .setVibrate(longArrayOf(0, 500, 200, 500, 200, 500))
        }

        if (isCall && callId.isNotBlank()) {
            val acceptIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("callId", callId)
                putExtra("call_action", "accept")
            }
            val rejectIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("callId", callId)
                putExtra("call_action", "reject")
            }

            val acceptPending = PendingIntent.getActivity(
                this,
                callId.hashCode() + 10,
                acceptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val rejectPending = PendingIntent.getActivity(
                this,
                callId.hashCode() + 20,
                rejectIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.setOngoing(true)
                .addAction(android.R.drawable.sym_call_incoming, "Accept", acceptPending)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Reject", rejectPending)
        }

        val notifId = if (isCall && callId.isNotBlank()) callId.hashCode() else (System.currentTimeMillis() % 10000).toInt()
        manager.notify(notifId, builder.build())
    }
}
