package com.mobilemoneyfueltracker.gateway.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SmsMessageDao {
    @Insert
    suspend fun insert(message: LocalSmsMessage): Long

    @Query("SELECT * FROM sms_messages ORDER BY receivedAtEpochMillis DESC")
    fun observeAll(): Flow<List<LocalSmsMessage>>

    @Query("SELECT COUNT(*) FROM sms_messages WHERE syncStatus != 'SYNCHRONISED'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT MAX(receivedAtEpochMillis) FROM sms_messages")
    fun observeLastReceivedAt(): Flow<Long?>

    @Query(
        """SELECT * FROM sms_messages WHERE syncStatus != 'SYNCHRONISED' AND id > :afterId
            ORDER BY id LIMIT :limit""",
    )
    suspend fun pending(afterId: Long = 0, limit: Int = 25): List<LocalSmsMessage>

    @Query(
        """UPDATE sms_messages SET syncStatus = 'SYNCHRONISED', serverRawSmsId = :rawSmsId,
            serverTransactionId = :transactionId, lastUploadError = NULL WHERE id = :id""",
    )
    suspend fun markSynchronised(id: Long, rawSmsId: String, transactionId: String?)

    @Query("UPDATE sms_messages SET syncStatus = 'FAILED', lastUploadError = :safeError WHERE id = :id")
    suspend fun markFailed(id: Long, safeError: String)
}
