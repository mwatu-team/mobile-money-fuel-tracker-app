package com.mobilemoneyfueltracker.gateway.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SubscriptionManager
import android.provider.Telephony
import com.mobilemoneyfueltracker.gateway.GatewayApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class IncomingSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isEmpty()) return
        val sender = parts.first().originatingAddress ?: return
        if (parts.any { it.originatingAddress != sender }) return
        val app = context.applicationContext as GatewayApplication
        if (!TrustedSenderMatcher.isAllowed(sender, app.settingsRepository.settings.value.trustedSenders)) {
            return
        }
        val originalBody = parts.joinToString(separator = "") { it.messageBody.orEmpty() }
        val receivedAt = parts.maxOf { it.timestampMillis }
        val extras = intent.extras
        @Suppress("DEPRECATION")
        val subscriptionId = receivingSubscriptionId(
            extras?.get(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX),
            extras?.get("subscription"),
        )
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Queue the exact evidence before scheduling an upload.
                app.queueRepository.persistIncoming(sender, originalBody, receivedAt, subscriptionId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
