package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TITLE)
            ?: "SocietyPay Monthly Reminder"
        val message = intent.getStringExtra(NotificationHelper.EXTRA_MESSAGE)
            ?: "Please review your upcoming monthly society collection or subscription."
        NotificationHelper.showPaymentNotification(
            context = context,
            notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            title = title,
            message = message
        )
    }
}
