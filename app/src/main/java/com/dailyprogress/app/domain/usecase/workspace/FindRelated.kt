package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.workspace.EntryMatcher
import com.dailyprogress.app.domain.workspace.RelatedEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** “找相关记录”的结果：当前这条记录，和本机匹配出来的候选（最多 8 条，分数高的在前） */
data class RelatedResult(val current: WorkspaceEntry, val candidates: List<RelatedEntry>)

/** “找相关记录”：只做本机检索（PRD 6.6）。用 AI 提取关键词那一步在计划（三）接进来 */
class FindRelated(
    private val workspace: WorkspaceRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 记录不在了（删掉了、进了回收站）返回 null */
    suspend fun find(entryId: Long): RelatedResult? = withContext(computeDispatcher) {
        val current = workspace.get(entryId)?.takeIf { it.deletedAt == null } ?: return@withContext null
        RelatedResult(current, EntryMatcher.related(current, workspace.observeEntries().first()))
    }
}
