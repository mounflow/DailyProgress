package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.workspace.EntryMatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface WorkspaceRepository {
    fun observeEntries(): Flow<List<WorkspaceEntry>>        // 不含回收站；创建时间新的在前，同时间 id 大的在前
    fun observeTrash(): Flow<List<WorkspaceEntry>>          // 删除时间新的在前
    fun observeEntry(id: Long): Flow<WorkspaceEntry?>           // 在回收站里的不算
    fun observeCategories(): Flow<List<String>>             // 不在回收站里的记录的分类，去重
    fun observeTags(): Flow<List<String>>
    suspend fun get(id: Long): WorkspaceEntry?
    /** id 为 0 是新建；否则只改标题、正文、分类、标签和更新时间。正文为空抛 IllegalArgumentException */
    suspend fun save(entry: WorkspaceEntry): Long
    suspend fun moveToTrash(id: Long)
    suspend fun restore(id: Long)
    suspend fun destroy(id: Long)                           // 物理删除
    suspend fun destroyOlderThan(before: Instant): Int      // 物理删除 deletedAt 早于 before 的，返回删了几条
    suspend fun destroyAllTrash(): Int
    /**
     * 在全部记录里搜索：标题、正文、分类、标签都要含每个关键词（不分大小写），可按创建日期筛，不含回收站，新的在前。
     * 实现里走 SQLite 的 LIKE 先筛一遍；这里给不接 SQL 的假实现一个同样的兜底。
     */
    suspend fun search(query: String, from: LocalDate? = null, to: LocalDate? = null, limit: Int = 20): List<WorkspaceEntry> {
        val zone = ZoneId.systemDefault()
        return EntryMatcher.search(observeEntries().first(), query, zone = zone)
            .filter { entry ->
                val day = entry.createdAt.atZone(zone).toLocalDate()
                (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
            }
            .take(limit)
    }
}
