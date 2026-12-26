package com.mobilemoneyfueltracker.gateway.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mobilemoneyfueltracker.gateway.sync.SmsSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsQueueRepository(
    private val context: Context,
    private val dao: SmsMessageDao,
) {
    val messages = dao.observeAll()
    val pendingCount = dao.observePendingCount()
    val lastReceivedAt = dao.observeLastReceivedAt()

    suspend fun persistIncoming(sender: String, originalBody: String, receivedAtEpochMillis: Long, subscriptionId: Int?): Long =
        withContext(Dispatchers.IO) {
            val id = dao.insert(
                LocalSmsMessage(
                    sender = sender,
                    subscriptionId = subscriptionId,
                    originalBody = originalBody,
                    receivedAtEpochMillis = receivedAtEpochMillis,
                ),
            )
            enqueueSync()
            id
        }

    fun enqueueSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SmsSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            SmsSyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
