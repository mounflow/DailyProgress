package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.dailyprogress.app.domain.workspace.WorkspaceMarkdown

/** 成果详情页要的东西：这个成果，和它的每条来源记录——id 和现在的名字（记录删掉了、进了回收站，名字是 null） */
data class ArtifactDetail(val artifact: Artifact, val sources: List<Pair<Long, String?>>)

class ObserveArtifactDetail(private val artifacts: ArtifactRepository, private val workspace: WorkspaceRepository) {
    /** 成果不在了（删掉了、进了回收站）以后是 null。来源记录改了名字也会重新发一遍 */
    fun observe(id: Long): Flow<ArtifactDetail?> = combine(artifacts.observeArtifact(id), workspace.observeEntries()) { artifact, entries ->
        if (artifact == null) null
        else {
            val names = entries.associate { it.id to EntryRules.displayName(it.title, it.content) }
            ArtifactDetail(artifact, artifact.sourceEntryIds.distinct().map { it to names[it] })
        }
    }
}

/** 把整个工作区导成一个 ZIP：不在回收站里的记录各一个文件，带着它们的成果 */
class ExportWorkspace(private val workspace: WorkspaceRepository, private val artifacts: ArtifactRepository) {
    suspend fun writeZip(out: OutputStream) {
        val files = WorkspaceMarkdown.files(workspace.observeEntries().first(), artifacts.observeArtifacts().first())
        withContext(Dispatchers.IO) { WorkspaceMarkdown.writeZip(files, out) }
    }
}
