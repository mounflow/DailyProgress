package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** 工作区里的一行记录：显示用的名字（没标题时是正文第一行）、摘要（正文前两行）、它有几条成果 */
data class EntryRow(val entry: WorkspaceEntry, val name: String, val excerpt: String, val artifactCount: Int)

/** 工作区里的一行成果：来源记录数 */
data class ArtifactRow(val artifact: Artifact, val sourceCount: Int)

/** 筛选弹层里可选的分类和标签 */
data class WorkspacePickers(val categories: List<String>, val tags: List<String>)

/** 工作区首页的数据：记录行、成果行、筛选用得上的分类和标签。都不含回收站里的 */
class ObserveWorkspace(
    private val workspace: WorkspaceRepository,
    private val artifacts: ArtifactRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 创建时间新的在前；成果数是来源里有这条记录的成果条数 */
    fun entries(): Flow<List<EntryRow>> = combine(workspace.observeEntries(), artifacts.observeArtifacts()) { entries, all ->
        val counts = HashMap<Long, Int>()
        all.forEach { artifact -> artifact.sourceEntryIds.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        entries.map { EntryRow(it, EntryRules.displayName(it.title, it.content), EntryRules.excerpt(it.content), counts[it.id] ?: 0) }
    }.flowOn(computeDispatcher)

    /** 创建时间新的在前 */
    fun artifacts(): Flow<List<ArtifactRow>> = artifacts.observeArtifacts().map { list -> list.map { ArtifactRow(it, it.sourceEntryIds.size) } }.flowOn(computeDispatcher)

    fun pickers(): Flow<WorkspacePickers> = combine(workspace.observeCategories(), workspace.observeTags()) { categories, tags ->
        WorkspacePickers(categories, tags)
    }.flowOn(computeDispatcher)
}
