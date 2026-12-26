package com.mobilemoneyfueltracker.gateway.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LocalSyncStatus { PENDING, SYNCHRONISED, FAILED }

@Entity(tableName = "sms_messages")
data class LocalSmsMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val originalBody: String,
    val receivedAtEpochMillis: Long,
    val syncStatus: LocalSyncStatus = LocalSyncStatus.PENDING,
    val serverRawSmsId: String? = null,
    val serverTransactionId: String? = null,
    val lastUploadError: String? = null,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val subscriptionId: Int? = null,
)
