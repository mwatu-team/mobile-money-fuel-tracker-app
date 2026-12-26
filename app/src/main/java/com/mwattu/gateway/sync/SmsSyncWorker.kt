package com.mwattu.gateway.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mwattu.gateway.GatewayApplication
import com.mwattu.gateway.network.GatewayApiFactory

class SmsSyncWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as GatewayApplication
        val dao = app.database.smsMessageDao()
        val settings = app.settingsRepository.settings.value
        if (settings.deviceToken.isBlank() || settings.deviceIdentifier.isBlank()) {
            return Result.failure()
        }
        val api = runCatching { GatewayApiFactory.create(settings.backendBaseUrl) }
            .getOrElse { return Result.failure() }
        val delivered = uploadPending(dao, api, settings.deviceIdentifier, settings.deviceToken) {
            app.settingsRepository.recordSuccessfulSync()
        }
        return if (delivered) Result.success() else Result.retry()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "mobile-money-fuel-tracker-sms-sync"
    }
}
