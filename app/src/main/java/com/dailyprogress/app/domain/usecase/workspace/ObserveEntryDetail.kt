package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.workspace.EntryMatcher
import com.dailyprogress.app.domain.workspace.RelatedEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** 记录详情页要的东西：这条记录、本机匹配出来的“可能相关”、它的成果、它的对话 */
data class EntryDetailData(
    val entry: WorkspaceEntry,
    val related: List<RelatedEntry>,
    val artifacts: List<Artifact>,
    val conversations: List<ConversationSummary>,
)

class ObserveEntryDetail(
    private val workspace: WorkspaceRepository,
    private val artifacts: ArtifactRepository,
    private val conversations: ConversationRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 记录不在了（删掉了、进了回收站）以后是 null。任何一样变了都会重新发一遍 */
    fun observe(entryId: Long): Flow<EntryDetailData?> = combine(
        workspace.observeEntry(entryId),
        workspace.observeEntries(),
        artifacts.artifactsOf(entryId),
        conversations.conversationsOf(entryId),
    ) { entry, all, own, talks ->
        if (entry == null) null
        else EntryDetailData(entry, EntryMatcher.possiblyRelated(entry, all), own, talks)
    }.flowOn(computeDispatcher)
}
