package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** 回收站里现在有什么，和“现在”是几点（算“还有几天清除”用） */
data class TrashState(val entries: List<WorkspaceEntry>, val artifacts: List<Artifact>, val now: Instant)

/** 回收站（PRD 6.10）：恢复、彻底删除、清空，和启动时清掉过期的东西 */
class TrashUseCases(
    private val workspace: WorkspaceRepository,
    private val artifacts: ArtifactRepository,
    private val clock: Clock,
) {
    fun observe(): Flow<TrashState> = combine(workspace.observeTrash(), artifacts.observeTrash()) { entries, trashed ->
        TrashState(entries, trashed, clock.instant())
    }

    suspend fun restoreEntry(id: Long) = workspace.restore(id)
    suspend fun restoreArtifact(id: Long) = artifacts.restore(id)
    suspend fun destroyEntry(id: Long) = workspace.destroy(id)
    suspend fun destroyArtifact(id: Long) = artifacts.destroy(id)

    /** 清空回收站：只动回收站里的，不在回收站里的不碰 */
    suspend fun clear() {
        workspace.destroyAllTrash()
        artifacts.destroyAllTrash()
    }

    /** 物理删除删了超过 30 天的记录和成果，返回删了几样 */
    suspend fun purgeExpired(): Int {
        val before = clock.instant().minus(Duration.ofDays(KEEP_DAYS.toLong()))
        return workspace.destroyOlderThan(before) + artifacts.destroyOlderThan(before)
    }

    companion object {
        /** 回收站里留多少天 */
        const val KEEP_DAYS = 30

        /** “还有 n 天清除”：还剩的时间不满一天也算一天；已经超过 30 天的是 0（下次启动时清除） */
        fun daysLeft(deletedAt: Instant, now: Instant): Int =
            (KEEP_DAYS - Duration.between(deletedAt, now).toDays()).toInt().coerceIn(0, KEEP_DAYS)
    }
}
