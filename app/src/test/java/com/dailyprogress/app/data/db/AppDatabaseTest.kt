package com.dailyprogress.app.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private lateinit var db: AppDatabase
    private val day = LocalDate.of(2026, 12, 19).toEpochDay()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    }
    @After fun tearDown() { db.close() }

    private val sqlite get() = db.openHelper.writableDatabase

    private fun plan(id: Long) = ContentValues().apply {
        put("id", id); put("title", "计划 $id"); put("start_date", day)
        put("schedule_type", "DAILY"); put("week_days", 0); put("value_type", "NONE"); put("status", "ACTIVE")
        put("created_at", 1L); put("updated_at", 1L)
    }
    private fun revision(id: Long, planId: Long) = ContentValues().apply {
        put("id", id); put("plan_id", planId); put("effective_from", day)
        put("schedule_type", "DAILY"); put("week_days", 0); put("value_type", "NONE"); put("status", "ACTIVE")
    }
    private fun log(planId: Long, date: Long, value: Double? = null) = ContentValues().apply {
        put("plan_id", planId); put("date", date); put("updated_at", 1L)
        if (value == null) putNull("value") else put("value", value)
    }
    private fun conversation(id: Long) = ContentValues().apply {
        put("id", id); put("kind", "COACH"); put("title", "教练"); put("created_at", 1L); put("updated_at", 1L)
    }
    private fun message(id: Long, conversationId: Long) = ContentValues().apply {
        put("id", id); put("conversation_id", conversationId); put("role", "USER"); put("content", "你好"); put("status", "OK"); put("created_at", 1L)
    }
    private fun artifact(id: Long, conversationId: Long) = ContentValues().apply {
        put("id", id); put("title", "笔记"); put("content", "正文"); put("artifact_type", "TECH_NOTE")
        put("conversation_id", conversationId); put("created_at", 1L); put("updated_at", 1L)
    }
    private fun count(table: String) = sqlite.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }

    private fun provider(name: String, key: String?) = AiProviderEntity(
        name = name, protocol = "openai_compat", baseUrl = "https://$name.example/v1", encryptedApiKey = key, models = """["m1","m2"]""", defaultModel = "m1", createdAt = 1L,
    )

    @Test fun `providers are kept oldest first and can be changed and removed`() = runBlocking {
        val dao = db.aiDao()
        val first = dao.insertProvider(provider("甲", "e1"))
        val second = dao.insertProvider(provider("乙", null))
        assertEquals(listOf("甲", "乙"), dao.observeProviders().first().map { it.name })
        dao.updateProvider(dao.provider(first)!!.copy(name = "丙", encryptedApiKey = "e9"))
        assertEquals("丙", dao.provider(first)!!.name)
        assertEquals("e9", dao.provider(first)!!.encryptedApiKey)
        assertEquals(null, dao.provider(second)!!.encryptedApiKey)
        assertEquals(null, dao.provider(99))
        dao.deleteProvider(first)
        assertEquals(listOf("乙"), dao.observeProviders().first().map { it.name })
    }

    @Test fun `the database has the ten tables`() {
        val tables = mutableListOf<String>()
        sqlite.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor -> while (cursor.moveToNext()) tables += cursor.getString(0) }
        assertEquals(
            setOf("plan", "plan_revision", "progress_log", "task", "workspace_entry", "ai_conversation", "ai_message", "ai_artifact", "ai_provider", "sync_tombstone", "android_metadata", "room_master_table"),
            tables.filter { it != "sqlite_sequence" }.toSet(), // sqlite_sequence 是 AUTOINCREMENT 的内部表
        )
    }

    @Test fun `deleting a plan removes its revisions and records`() {
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(1))
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(2))
        sqlite.insert("plan_revision", SQLiteDatabase.CONFLICT_ABORT, revision(1, 1))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(2, day))
        sqlite.execSQL("DELETE FROM plan WHERE id = 1")
        assertEquals(1, count("plan"))
        assertEquals(0, count("plan_revision"))
        assertEquals(1, count("progress_log"))
    }

    @Test fun `deleting a conversation removes its messages and detaches its artifacts`() {
        sqlite.insert("ai_conversation", SQLiteDatabase.CONFLICT_ABORT, conversation(1))
        sqlite.insert("ai_message", SQLiteDatabase.CONFLICT_ABORT, message(1, 1))
        sqlite.insert("ai_artifact", SQLiteDatabase.CONFLICT_ABORT, artifact(1, 1))
        sqlite.execSQL("DELETE FROM ai_conversation WHERE id = 1")
        assertEquals(0, count("ai_message"))
        assertEquals(1, count("ai_artifact"))
        sqlite.query("SELECT conversation_id FROM ai_artifact").use { assertTrue(it.moveToFirst()); assertTrue(it.isNull(0)) }
    }

    @Test fun `a plan has at most one record per day`() {
        sqlite.insert("plan", SQLiteDatabase.CONFLICT_ABORT, plan(1))
        sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
            sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(1, day))
        }
    }

    @Test fun `a record cannot point to a missing plan`() {
        assertThrows(android.database.sqlite.SQLiteConstraintException::class.java) {
            sqlite.insert("progress_log", SQLiteDatabase.CONFLICT_ABORT, log(99, day))
        }
    }
}
