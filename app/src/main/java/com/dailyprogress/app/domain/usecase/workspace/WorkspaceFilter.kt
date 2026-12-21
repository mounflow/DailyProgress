package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.workspace.EntryFilters
import com.dailyprogress.app.domain.workspace.EntryMatcher
import java.time.ZoneId

/** 工作区首页的搜索和筛选：在内存里对取出来的行做，不改顺序 */
object WorkspaceFilter {
    /** 每个关键词都要出现在标题、正文、标签、分类的任意一处，再按分类、标签、创建日期筛 */
    fun entries(rows: List<EntryRow>, query: String, filters: EntryFilters, zone: ZoneId = ZoneId.systemDefault()): List<EntryRow> {
        val rowOf = rows.associateBy { it.entry.id }
        return EntryMatcher.search(rows.map { it.entry }, query, filters, zone).map { rowOf.getValue(it.id) }
    }

    /** 每个关键词都要出现在标题或正文里（不分英文大小写）；type 不是 null 时只留这一种类型 */
    fun artifacts(rows: List<ArtifactRow>, query: String, type: ArtifactType?): List<ArtifactRow> {
        val words = EntryMatcher.splitQuery(query).map { it.lowercase() }
        return rows.filter { row ->
            (type == null || row.artifact.type == type) &&
                words.all { word -> row.artifact.title.lowercase().contains(word) || row.artifact.content.lowercase().contains(word) }
        }
    }
}
