package com.mobilemoneyfueltracker.gateway.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [LocalSmsMessage::class], version = 4, exportSchema = true)
abstract class GatewayDatabase : RoomDatabase() {
    abstract fun smsMessageDao(): SmsMessageDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sms_messages ADD COLUMN subscriptionId INTEGER")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE sms_messages ADD COLUMN customerName TEXT")
            }
        }

        // Keep every delivery, including failed uploads and acknowledgements. Rebuilding
        // the table also removes the old unique index on Android versions without DROP COLUMN.
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    """CREATE TABLE sms_messages_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sender TEXT NOT NULL,
                        originalBody TEXT NOT NULL,
                        receivedAtEpochMillis INTEGER NOT NULL,
                        syncStatus TEXT NOT NULL,
                        serverRawSmsId TEXT,
                        serverTransactionId TEXT,
                        lastUploadError TEXT,
                        createdAtEpochMillis INTEGER NOT NULL
                    )""",
                )
                val columns = """id, sender, originalBody, receivedAtEpochMillis, syncStatus,
                    serverRawSmsId, serverTransactionId, lastUploadError, createdAtEpochMillis"""
                database.execSQL("INSERT INTO sms_messages_new ($columns) SELECT $columns FROM sms_messages")
                database.execSQL("DROP TABLE sms_messages")
                database.execSQL("ALTER TABLE sms_messages_new RENAME TO sms_messages")
            }
        }
    }
}
