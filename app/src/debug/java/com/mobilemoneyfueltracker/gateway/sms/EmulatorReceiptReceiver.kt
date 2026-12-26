package com.mobilemoneyfueltracker.gateway.sms

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mobilemoneyfueltracker.gateway.GatewayApplication
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

// Debug-only injection into the queue. Real telephony broadcasts always use Android metadata.
class EmulatorReceiptReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Build.HARDWARE.startsWith("ranchu") && !Build.HARDWARE.startsWith("goldfish")) return
        val name = intent.getStringExtra("fixture") ?: return
        if (!Regex("receipt-[a-f0-9]{32}").matches(name)) return
        val app = context.applicationContext as GatewayApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val file = File(context.cacheDir, name)
            try {
                val settings = app.settingsRepository.settings.value
                if (settings.backendBaseUrl != "http://10.0.2.2:8000/") {
                    pending.resultData = "Use the local emulator API URL"
                    return@launch
                }
                val fixture = JSONObject(file.readText())
                val sender = fixture.getString("sender")
                if (!TrustedSenderMatcher.isAllowed(sender, settings.trustedSenders)) {
                    pending.resultData = "Test sender missing from trusted senders"
                    return@launch
                }
                val subscription = receivingSubscriptionId(fixture.get("subscription_id"), null)
                    ?: return@launch
                app.queueRepository.persistIncoming(
                    sender, fixture.getString("body"), System.currentTimeMillis(), subscription,
                )
                pending.resultCode = Activity.RESULT_OK
            } catch (_: Exception) {
                pending.resultData = "Could not queue test receipt"
            } finally {
                file.delete()
                pending.finish()
            }
        }
    }
}
