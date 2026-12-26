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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ServerSocket

class LanSyncTest {
    private class MemoryStore(var data: BackupData) : BackupStore {
        override suspend fun readAll(): BackupData = data
        override suspend fun replaceAll(data: BackupData) { this.data = data }
    }

    private fun config() = BackupConfig("DAILY", 0, null, "COUNT", "个", 30.0, null, null, "ACTIVE")
    private fun data(planTitle: String, entryTitle: String, createdAt: Long): BackupData = BackupData(
        BackupData.APP, BackupData.SCHEMA_VERSION, "2026-12-25T00:00:00+08:00",
        plans = listOf(BackupPlan(1, planTitle, 100, createdAt, createdAt, config())),
        planRevisions = listOf(BackupPlanRevision(1, 1, 100, config())),
        entries = listOf(BackupEntry(1, entryTitle, "正文", null, emptyList(), createdAt + 10, createdAt + 10, null)),
    )

    @Test fun `join replaces the joiner's data with the host's data`() = runBlocking {
        val hostStore = MemoryStore(data("计划甲", "记录甲", 100))
        val clientStore = MemoryStore(data("计划乙", "记录乙", 150))
        val host = LanSync(hostStore, BackupCodec)
        val client = LanSync(clientStore, BackupCodec)
        val port = CompletableDeferred<Int>()
        val hostJob = async(Dispatchers.Default) { host.host("ABCD2345") { port.complete(it) } }
        val joined = client.join("127.0.0.1", port.await(), "abcd2345")      // 大小写不敏感
        val hosted = hostJob.await()
        assertTrue("host: $hosted", hosted is SyncOutcome.Done)
        assertTrue("join: $joined", joined is SyncOutcome.Done)
        // 连上来的一方被对方的全部数据替换
        assertEquals(listOf("计划甲"), clientStore.readAll().plans.map { it.title })
        assertEquals(listOf("记录甲"), clientStore.readAll().entries.map { it.title })
        // 作为来源的这一台不变
        assertEquals(listOf("计划甲"), hostStore.readAll().plans.map { it.title })
        assertEquals(listOf("记录甲"), hostStore.readAll().entries.map { it.title })
    }

    @Test fun `wrong pairing code is rejected, nothing changes, and the host keeps waiting`() = runBlocking {
        val hostStore = MemoryStore(data("计划甲", "记录甲", 100))
        val clientStore = MemoryStore(data("计划乙", "记录乙", 150))
        val host = LanSync(hostStore, BackupCodec)
        val client = LanSync(clientStore, BackupCodec)
        val port = CompletableDeferred<Int>()
        val hostJob = async(Dispatchers.Default) { host.host("ABCD2345") { port.complete(it) } }
        val wrong = client.join("127.0.0.1", port.await(), "WRONG999")
        assertEquals(SyncOutcome.Failed(SyncProblem.BAD_CODE), wrong)
        assertEquals(listOf("计划乙"), clientStore.readAll().plans.map { it.title })
        assertEquals(listOf("计划甲"), hostStore.readAll().plans.map { it.title })
        // 同一台还在等，换对的配对码再连一次就成了
        val right = client.join("127.0.0.1", port.await(), "ABCD2345")
        val hosted = hostJob.await()
        assertTrue("right: $right", right is SyncOutcome.Done)
        assertTrue("host: $hosted", hosted is SyncOutcome.Done)
        assertEquals(listOf("计划甲"), clientStore.readAll().plans.map { it.title })
        assertEquals(listOf("记录甲"), clientStore.readAll().entries.map { it.title })
    }

    @Test fun `nothing listening on the port is unreachable and leaves data alone`() = runBlocking {
        val free = ServerSocket(0).use { it.localPort }
        val clientStore = MemoryStore(data("计划乙", "记录乙", 150))
        val outcome = LanSync(clientStore, BackupCodec).join("127.0.0.1", free, "ABCD2345")
        assertEquals(SyncOutcome.Failed(SyncProblem.UNREACHABLE), outcome)
        assertEquals(listOf("计划乙"), clientStore.readAll().plans.map { it.title })
    }

    @Test fun `new code is eight uppercase letters or digits`() {
        val sync = LanSync(MemoryStore(data("计划甲", "记录甲", 100)), BackupCodec)
        repeat(20) {
            val code = sync.newCode()
            assertEquals(8, code.length)
            assertTrue(code, code.all { it in 'A'..'Z' || it in '2'..'9' } && '0' !in code && '1' !in code && 'I' !in code && 'O' !in code)
        }
    }
}
