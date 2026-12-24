package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.JsonLists
import com.dailyprogress.app.data.db.dao.SyncDao
import com.dailyprogress.app.data.db.dao.WorkspaceDao
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.data.db.toEntity
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.sync.SyncKeys
import com.dailyprogress.app.domain.workspace.EntryMatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

class WorkspaceRepositoryImpl(private val dao: WorkspaceDao, private val syncDao: SyncDao, private val clock: Clock) : WorkspaceRepository {
    override fun observeEntries(): Flow<List<WorkspaceEntry>> = dao.observeActive().map { list -> list.map { it.toDomain() } }
    override fun observeTrash(): Flow<List<WorkspaceEntry>> = dao.observeTrash().map { list -> list.map { it.toDomain() } }
    override fun observeEntry(id: Long): Flow<WorkspaceEntry?> = dao.observe(id).map { it?.toDomain() }
    override fun observeCategories(): Flow<List<String>> = dao.observeCategories()
    override fun observeTags(): Flow<List<String>> = dao.observeActive().map { list -> list.flatMap { JsonLists.read(it.tags) }.distinct().sorted() }

    override suspend fun get(id: Long): WorkspaceEntry? = dao.get(id)?.toDomain()

    override suspend fun save(entry: WorkspaceEntry): Long {
        if (EntryRules.problem(entry.content) != null) throw IllegalArgumentException("写点内容再保存")
        val now = clock.millis()
        val cleaned = entry.copy(title = EntryRules.cleanLine(entry.title), category = EntryRules.cleanLine(entry.category), tags = EntryRules.cleanTags(entry.tags))
        return if (entry.id == 0L) {
            dao.insert(cleaned.copy(createdAt = Instant.ofEpochMilli(now), updatedAt = Instant.ofEpochMilli(now), deletedAt = null).toEntity())
        } else {
            val existing = dao.get(entry.id) ?: throw IllegalArgumentException("记录不存在")
            dao.update(existing.copy(title = cleaned.title, content = cleaned.content, category = cleaned.category, tags = JsonLists.write(cleaned.tags), updatedAt = now))
            entry.id
        }
    }

    /** SQLite LIKE 先按第一个关键词和日期筛，再用和界面一样的 EntryMatcher 核对全部关键词（不分大小写、任意字段） */
    override suspend fun search(query: String, from: LocalDate?, to: LocalDate?, limit: Int): List<WorkspaceEntry> {
        val zone = clock.zone
        val fromMs = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val toMs = to?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        val word = EntryMatcher.splitQuery(query).firstOrNull()
        val pattern = word?.let { "%" + escapeLike(it) + "%" }
        val rows = dao.search(pattern, fromMs, toMs, (limit * 4).coerceIn(limit, 200)).map { it.toDomain() }
        val matched = if (query.isBlank()) rows else EntryMatcher.search(rows, query, zone = zone)
        return matched.filter { entry ->
            val day = entry.createdAt.atZone(zone).toLocalDate()
            (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to))
        }.take(limit)
    }

    private fun escapeLike(word: String): String = buildString {
        for (c in word) {
            if (c == '\\' || c == '%' || c == '_') append('\\')
            append(c)
        }
    }

    override suspend fun moveToTrash(id: Long) = dao.moveToTrash(id, clock.millis())
    override suspend fun restore(id: Long) = dao.restore(id, clock.millis())

    override suspend fun destroy(id: Long) {
        val entry = dao.get(id)
        dao.delete(id)
        if (entry != null) tombstone(SyncKeys.entry(entry.createdAt), clock.millis())
    }

    override suspend fun destroyOlderThan(before: Instant): Int {
        val which = before.toEpochMilli()
        val now = clock.millis()
        dao.trashOlderThan(which).forEach { tombstone(SyncKeys.entry(it.createdAt), now) }
        return dao.deleteOlderThan(which)
    }

    override suspend fun destroyAllTrash(): Int {
        val now = clock.millis()
        dao.allTrash().forEach { tombstone(SyncKeys.entry(it.createdAt), now) }
        return dao.deleteAllTrash()
    }

    private suspend fun tombstone(key: String, at: Long) = syncDao.upsert(SyncTombstoneEntity(key, at))
}
