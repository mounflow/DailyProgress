package com.dailyprogress.app.di

import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.DailyProgressApp
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class AppStartUpTest {
    /** 等这个作用域里已经开始的任务跑完 */
    private suspend fun CoroutineScope.joinStarted() { coroutineContext.job.children.toList().joinAll() }

    private val day = Duration.ofDays(1).toMillis()

    @Test fun `trash is purged when the app starts`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<DailyProgressApp>()
        val container = app.container
        val db = container.database
        val now = System.currentTimeMillis()
        val expired = db.workspaceDao().insert(WorkspaceEntryEntity(title = "删了很久", content = "正文", category = null, tags = "[]", createdAt = now, updatedAt = now, deletedAt = now - 31 * day))
        val edge = db.workspaceDao().insert(WorkspaceEntryEntity(title = "差一分钟满三十天", content = "正文", category = null, tags = "[]", createdAt = now, updatedAt = now, deletedAt = now - 30 * day + 60_000))
        val recent = db.workspaceDao().insert(WorkspaceEntryEntity(title = "前几天删的", content = "正文", category = null, tags = "[]", createdAt = now, updatedAt = now, deletedAt = now - 5 * day))
        val alive = db.workspaceDao().insert(WorkspaceEntryEntity(title = "没删的", content = "正文", category = null, tags = "[]", createdAt = now, updatedAt = now, deletedAt = null))
        val oldArtifact = db.aiDao().insertArtifact(AiArtifactEntity(title = "删了很久的成果", content = "正文", artifactType = "TECH_NOTE", sourceEntryIds = null, sourceStart = null, sourceEnd = null, conversationId = null, createdAt = now, updatedAt = now, deletedAt = now - 40 * day))

        app.onCreate()                                      // 应用启动时做的事

        container.appScope.joinStarted()
        assertNull(db.workspaceDao().get(expired))
        assertNull(db.aiDao().getArtifact(oldArtifact))
        assertNotNull(db.workspaceDao().get(edge))
        assertNotNull(db.workspaceDao().get(recent))
        assertNotNull(db.workspaceDao().get(alive))
    }

    @Test fun `a failing purge does not break start-up`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
        val container = createTestContainer(clock)
        val now = clock.instant()
        val id = container.workspaceRepository.save(WorkspaceEntry(title = "删掉的", content = "正文", createdAt = now, updatedAt = now))
        container.workspaceRepository.moveToTrash(id)
        clock.advance(Duration.ofDays(31))
        // 数据库坏了（表没了）：清理会抛异常
        container.database.openHelper.writableDatabase.execSQL("DROP TABLE workspace_entry")
        // 启动作用域里的任务没接住的异常会走到线程的默认处理器；这里把它记下来，不能有
        val escaped = mutableListOf<Throwable>()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, error -> escaped += error }
        try {
            container.purgeTrashOnStart()                   // 不往上抛
            container.appScope.joinStarted()                // 那个任务照常结束
            var ran = false
            container.appScope.launch { ran = true }.join()     // 作用域还活着
            assertTrue(ran)
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
        assertTrue("有异常漏出去了：$escaped", escaped.isEmpty())
    }

    @Test fun `the purge really runs when nothing is broken`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))
        val container = createTestContainer(clock)
        val now = clock.instant()
        val id = container.workspaceRepository.save(WorkspaceEntry(title = "删掉的", content = "正文", createdAt = now, updatedAt = now))
        container.workspaceRepository.moveToTrash(id)
        clock.advance(Duration.ofDays(31))
        container.purgeTrashOnStart()
        container.appScope.joinStarted()
        assertNull(container.workspaceRepository.get(id))
    }
}
