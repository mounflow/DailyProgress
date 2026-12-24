package com.dailyprogress.app.data.sync

import com.dailyprogress.app.data.export.BackupCodec
import com.dailyprogress.app.domain.repository.BackupStore
import com.dailyprogress.app.domain.sync.SyncOutcome
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupData
import com.dailyprogress.app.model.BackupEntry
import com.dailyprogress.app.model.BackupPlan
import com.dailyprogress.app.model.BackupPlanRevision
import com.dailyprogress.app.testutil.MutableClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket
import java.time.Instant

class LanSyncTest {
    private class MemoryStore(var data: BackupData) : BackupStore {
        override suspend fun readAll(): BackupData = data
        override suspend fun replaceAll(data: BackupData) { this.data = data }
    }

    private val clock = MutableClock(Instant.parse("2026-12-25T00:00:00Z"))
    private fun config() = BackupConfig("DAILY", 0, null, "COUNT", "个", 30.0, null, null, "ACTIVE")
    private fun data(planTitle: String?, entryTitle: String?, createdAt: Long = 100): BackupData {
        val plan = planTitle?.let {
            listOf(BackupPlan(1, it, 100, createdAt, createdAt, config())) to listOf(BackupPlanRevision(1, 1, 100, config()))
        }
        val entry = entryTitle?.let { listOf(BackupEntry(1, it, "正文", null, emptyList(), 500 + createdAt, 500 + createdAt, null)) }.orEmpty()
        return BackupData(BackupData.APP, BackupData.SCHEMA_VERSION, "2026-12-25T00:00:00+08:00", plans = plan?.first.orEmpty(), planRevisions = plan?.second.orEmpty(), entries = entry)
    }

    @Test fun `two phones swap data over loopback and end up with the same merged data`() = runBlocking {
        val a = MemoryStore(data("计划甲", "记录甲"))
        val b = MemoryStore(data("计划乙", null, createdAt = 150))
        val host = LanSync(a, BackupCodec, clock)
        val client = LanSync(b, BackupCodec, clock)
        val port = CompletableDeferred<Int>()
        val hostJob = async(Dispatchers.Default) { host.host("ABCD2345") { port.complete(it) } }
        val joined = client.join("127.0.0.1", port.await(), "abcd2345")      // 大小写不敏感
        val hosted = hostJob.await()
        assertTrue("host: $hosted", hosted is SyncOutcome.Done)
        assertTrue("join: $joined", joined is SyncOutcome.Done)
        assertEquals(listOf("计划甲", "计划乙"), a.readAll().plans.map { it.title })
        assertEquals(a.readAll(), b.readAll())
        assertEquals(1, a.readAll().entries.size)

        // 再同步一次：还是同一份数据，不会多出来
        val port2 = CompletableDeferred<Int>()
        val hostJob2 = async(Dispatchers.Default) { host.host("EFGH6789") { port2.complete(it) } }
        val joined2 = client.join("127.0.0.1", port2.await(), "EFGH6789")
        assertTrue(joined2 is SyncOutcome.Done && hostJob2.await() is SyncOutcome.Done)
        assertEquals(a.readAll(), b.readAll())
        assertEquals(2, a.readAll().plans.size)
        assertEquals(1, a.readAll().entries.size)
    }

    @Test fun `wrong pairing code is rejected, nothing changes, and the host keeps waiting`() = runBlocking {
        val a = MemoryStore(data("计划甲", null))
        val b = MemoryStore(data("计划乙", null, createdAt = 150))
        val host = LanSync(a, BackupCodec, clock)
        val client = LanSync(b, BackupCodec, clock)
        val port = CompletableDeferred<Int>()
        val hostJob = async(Dispatchers.Default) { host.host("ABCD2345") { port.complete(it) } }
        val wrong = client.join("127.0.0.1", port.await(), "WRONG999")
        assertEquals(SyncOutcome.Failed(SyncProblem.BAD_CODE), wrong)
        assertEquals(listOf("计划甲"), a.readAll().plans.map { it.title })
        assertEquals(listOf("计划乙"), b.readAll().plans.map { it.title })
        // 同一台还在等，换对的配对码再连一次就成了
        val right = client.join("127.0.0.1", port.await(), "ABCD2345")
        val hosted = hostJob.await()
        assertTrue("right: $right", right is SyncOutcome.Done)
        assertTrue("host: $hosted", hosted is SyncOutcome.Done)
        assertEquals(listOf("计划甲", "计划乙"), a.readAll().plans.map { it.title })
    }

    @Test fun `nothing listening on the port is unreachable`() = runBlocking {
        val free = ServerSocket(0).use { it.localPort }
        val outcome = LanSync(MemoryStore(data("甲", null)), BackupCodec, clock).join("127.0.0.1", free, "ABCD2345")
        assertEquals(SyncOutcome.Failed(SyncProblem.UNREACHABLE), outcome)
    }

    @Test fun `new code is eight uppercase letters or digits`() {
        val sync = LanSync(MemoryStore(data(null, null)), BackupCodec, clock)
        repeat(20) {
            val code = sync.newCode()
            assertEquals(8, code.length)
            assertTrue(code, code.all { it in 'A'..'Z' || it in '2'..'9' } && '0' !in code && '1' !in code && 'I' !in code && 'O' !in code)
        }
    }
}
