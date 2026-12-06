package com.mwattu.gateway

import android.app.Application
import androidx.room.Room
import com.mwattu.gateway.data.GatewayDatabase
import com.mwattu.gateway.data.GatewaySettingsRepository
import com.mwattu.gateway.data.SmsQueueRepository
import com.mwattu.gateway.parser.FictionalSmsParser

class GatewayApplication : Application() {
    lateinit var database: GatewayDatabase
        private set
    lateinit var settingsRepository: GatewaySettingsRepository
        private set
    lateinit var queueRepository: SmsQueueRepository
        private set
    val smsParser = FictionalSmsParser()

    override fun onCreate() {
        super.onCreate()
        database = Room.databaseBuilder(
            applicationContext,
            GatewayDatabase::class.java,
            "mobile_money_fuel_tracker_gateway.db",
        ).addMigrations(GatewayDatabase.MIGRATION_1_2).build()
        settingsRepository = GatewaySettingsRepository(applicationContext)
        queueRepository = SmsQueueRepository(applicationContext, database.smsMessageDao())
        queueRepository.enqueueSync()
    }
}
