package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.workspace.EntryMatcher
import com.dailyprogress.app.domain.workspace.RelatedEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** “找相关记录”的结果：当前这条记录，和本机匹配出来的候选（最多 8 条，分数高的在前） */
data class RelatedResult(val current: WorkspaceEntry, val candidates: List<RelatedEntry>)

/**
 * “找相关记录”：只做本机检索（PRD 6.6）。
 * [aiKeywords] 是 AI 从当前这条记录里提取出来的关键词（设计 6.7）：在别的记录里出现，每个加 2 分。
 */
class FindRelated(
    private val workspace: WorkspaceRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 记录不在了（删掉了、进了回收站）返回 null */
    suspend fun find(entryId: Long, aiKeywords: List<String> = emptyList()): RelatedResult? = withContext(computeDispatcher) {
        val current = live(entryId) ?: return@withContext null
        RelatedResult(current, EntryMatcher.related(current, workspace.observeEntries().first(), aiKeywords))
    }

    /** 候选跟着记录和 AI 关键词变：添了一条、改了一条都会重新给。当前这条进了回收站或删掉了是 null（observeEntry 只给没进回收站的） */
    fun observe(entryId: Long, aiKeywords: List<String> = emptyList()): Flow<RelatedResult?> = combine(workspace.observeEntry(entryId), workspace.observeEntries()) { current, entries ->
        current?.let { RelatedResult(it, EntryMatcher.related(it, entries, aiKeywords)) }
    }.flowOn(computeDispatcher)

    private suspend fun live(entryId: Long) = workspace.get(entryId)?.takeIf { it.deletedAt == null }
}
