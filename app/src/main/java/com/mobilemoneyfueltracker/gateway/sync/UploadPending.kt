package com.mobilemoneyfueltracker.gateway.sync

import com.mobilemoneyfueltracker.gateway.data.isValidDeviceToken
import com.mobilemoneyfueltracker.gateway.data.SmsMessageDao
import com.mobilemoneyfueltracker.gateway.network.GatewayApi
import com.mobilemoneyfueltracker.gateway.network.SmsUploadRequest
import java.time.Instant
import kotlinx.coroutines.CancellationException

internal suspend fun uploadPending(
    dao: SmsMessageDao,
    api: GatewayApi,
    deviceIdentifier: String,
    token: String,
    onDelivered: () -> Unit,
): Boolean {
    var afterId = 0L
    var allDelivered = true
    while (true) {
        // A failed row stays eligible for the next run without blocking later batches.
        val batch = dao.pending(afterId = afterId)
        if (batch.isEmpty()) return allDelivered
        for (message in batch) {
            afterId = message.id
            if (!token.isValidDeviceToken()) {
                dao.markFailed(message.id, "Invalid device token. Paste the original token in Settings.")
                allDelivered = false
                continue
            }
            val response = try {
                api.uploadSms(
                    authorization = "Bearer $token",
                    request = SmsUploadRequest(
                        deviceIdentifier = deviceIdentifier,
                        sender = message.sender,
                        subscriptionId = message.subscriptionId,
                        body = message.originalBody,
                        receivedAt = Instant.ofEpochMilli(message.receivedAtEpochMillis).toString(),
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // Only the error class is safe for local status reporting.
                dao.markFailed(message.id, error::class.simpleName ?: "Upload failed")
                allDelivered = false
                continue
            }
            dao.markSynchronised(message.id, response.rawSmsMessageId, response.transactionId)
            onDelivered()
        }
    }
}
