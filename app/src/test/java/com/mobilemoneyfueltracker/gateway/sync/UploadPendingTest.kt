package com.mobilemoneyfueltracker.gateway.sync

import com.google.common.truth.Truth.assertThat
import com.mobilemoneyfueltracker.gateway.data.LocalSmsMessage
import com.mobilemoneyfueltracker.gateway.data.LocalSyncStatus
import com.mobilemoneyfueltracker.gateway.data.SmsMessageDao
import com.mobilemoneyfueltracker.gateway.network.GatewayApi
import com.mobilemoneyfueltracker.gateway.network.SmsUploadRequest
import com.mobilemoneyfueltracker.gateway.network.SmsUploadResponse
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Test

class UploadPendingTest {
    @Test
    fun unknownAndRepeatedMessagesDrainAcrossBatchesAndFailedRowsRetry() = runTest {
        val rows = (1L..55L).associateWith { id ->
            LocalSmsMessage(
                id = id,
                sender = "Test-Source",
                originalBody = "  future layout \r\n ✓ \t",
                receivedAtEpochMillis = 1234L,
                subscriptionId = 7,
            )
        }.toMutableMap()
        val dao = object : SmsMessageDao {
            override suspend fun pending(afterId: Long, limit: Int) = rows.values.filter {
                it.id > afterId && it.syncStatus != LocalSyncStatus.SYNCHRONISED
            }.take(limit)

            override suspend fun markSynchronised(id: Long, rawSmsId: String, transactionId: String?) {
                rows[id] = rows.getValue(id).copy(syncStatus = LocalSyncStatus.SYNCHRONISED)
            }

            override suspend fun markFailed(id: Long, safeError: String) {
                assertThat(safeError).isEqualTo("IOException")
                rows[id] = rows.getValue(id).copy(syncStatus = LocalSyncStatus.FAILED)
            }

            override suspend fun insert(message: LocalSmsMessage): Long = error("unused")
            override fun observeAll(): Nothing = error("unused")
            override fun observePendingCount(): Nothing = error("unused")
            override fun observeLastReceivedAt(): Nothing = error("unused")
        }
        var attempts = 0
        val api = object : GatewayApi {
            override suspend fun uploadSms(authorization: String, request: SmsUploadRequest): SmsUploadResponse {
                assertThat(authorization).isEqualTo("Bearer test")
                assertThat(request.deviceIdentifier).isEqualTo("demo")
                assertThat(request.subscriptionId).isEqualTo(7)
                assertThat(request.sender).isEqualTo("Test-Source")
                assertThat(request.body).isEqualTo("  future layout \r\n ✓ \t")
                assertThat(Instant.parse(request.receivedAt).toEpochMilli()).isEqualTo(1234L)
                if (++attempts == 1) throw IOException("private details")
                return SmsUploadResponse("REQUIRES_REVIEW", "ack", requiresReview = true)
            }
        }
        var delivered = 0
        assertThat(uploadPending(dao, api, "demo", "test") { delivered++ }).isFalse()
        assertThat(delivered).isEqualTo(54)
        assertThat(dao.pending().single().id).isEqualTo(1L)
        assertThat(uploadPending(dao, api, "demo", "test") { delivered++ }).isTrue()
        assertThat(delivered).isEqualTo(55)
        assertThat(attempts).isEqualTo(56)
        assertThat(dao.pending()).isEmpty()
    }
}
