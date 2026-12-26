package com.mobilemoneyfueltracker.gateway.data

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsMessageDaoTest {
    private lateinit var database: GatewayDatabase
    private lateinit var dao: SmsMessageDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GatewayDatabase::class.java).build()
        dao = database.smsMessageDao()
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun everyDeliveryIsStoredUnchanged() = runTest {
        val message = LocalSmsMessage(
            sender = "Test-Source",
            originalBody = "  Unrecognized\r\ncontent  ",
            receivedAtEpochMillis = 1234L,
        )
        val id = dao.insert(message)
        assertThat(dao.insert(message)).isGreaterThan(id)
        assertThat(dao.pending().map { it.copy(id = 0) }).containsExactly(message, message)
        assertThat(dao.observePendingCount().first()).isEqualTo(2)
    }

    @Test
    fun upgradesFromBothReleasedSchemasKeepQueueAndAcknowledgements() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        for (version in 1..2) {
            val name = "test-migration-$version.db"
            val path = "com.mobilemoneyfueltracker.gateway.data.GatewayDatabase/$version.json"
            val schema = assets.open(path).bufferedReader().use { JSONObject(it.readText()) }
                .getJSONObject("database").getJSONArray("entities").getJSONObject(0)
            context.deleteDatabase(name)
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                val sql = listOf(schema, schema.getJSONArray("indices").getJSONObject(0))
                sql.forEach {
                    db.execSQL(it.getString("createSql").replace("\u0024{TABLE_NAME}", "sms_messages"))
                }
                db.execSQL(
                    """INSERT INTO sms_messages
                        (id, sender, originalBody, receivedAtEpochMillis, bodyHash, syncStatus,
                         serverRawSmsId, serverTransactionId, lastUploadError, createdAtEpochMillis)
                        VALUES (7, 'Origin', '  exact  ', 1234, 'a', 'PENDING', NULL, NULL, NULL, 3000),
                               (9, 'Origin', 'failed', 2345, 'b', 'FAILED', NULL, NULL, 'offline', 4000),
                               (12, 'Origin', 'done', 3456, 'c', 'SYNCHRONISED', 'ack', 'tx', NULL, 5000)""",
                )
                db.version = version
            }
            val upgraded = Room.databaseBuilder(context, GatewayDatabase::class.java, name)
                .addMigrations(GatewayDatabase.MIGRATION_1_2, GatewayDatabase.MIGRATION_2_3, GatewayDatabase.MIGRATION_3_4)
                .build()
            try {
                val queue = upgraded.smsMessageDao()
                val pending = queue.pending()
                assertThat(pending.map { it.id }).containsExactly(7L, 9L).inOrder()
                assertThat(pending.first()).isEqualTo(
                    LocalSmsMessage(7L, "Origin", "  exact  ", 1234L, createdAtEpochMillis = 3000L),
                )
                assertThat(pending.last().lastUploadError).isEqualTo("offline")
                val ack = queue.observeAll().first().first()
                assertThat(ack.serverRawSmsId).isEqualTo("ack")
                assertThat(ack.serverTransactionId).isEqualTo("tx")
                assertThat(queue.insert(pending.first().copy(id = 0))).isGreaterThan(12L)
            } finally {
                upgraded.close()
                context.deleteDatabase(name)
            }
        }
    }
}
