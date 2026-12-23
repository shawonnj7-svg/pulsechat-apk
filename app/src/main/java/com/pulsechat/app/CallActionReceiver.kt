package com.pulsechat.app

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getStringExtra("callId") ?: return
        val action = when (intent.action) {
            ACTION_ACCEPT -> "accept"
            ACTION_REJECT -> "reject"
            else -> return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(callId.hashCode())

        val launch = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("callId", callId)
            putExtra("call_action", action)
        }
        context.startActivity(launch)
    }

    companion object {
        const val ACTION_ACCEPT = "com.pulsechat.app.ACCEPT_CALL"
        const val ACTION_REJECT = "com.pulsechat.app.REJECT_CALL"
    }
}
