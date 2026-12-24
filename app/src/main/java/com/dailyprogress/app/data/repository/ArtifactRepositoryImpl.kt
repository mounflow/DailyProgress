package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.JsonLists
import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.dao.SyncDao
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.data.db.toEntity
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.sync.SyncKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant

class ArtifactRepositoryImpl(private val dao: AiDao, private val syncDao: SyncDao, private val clock: Clock) : ArtifactRepository {
    override fun observeArtifacts(): Flow<List<Artifact>> = dao.observeArtifacts().map { list -> list.map { it.toDomain() } }
    override fun observeTrash(): Flow<List<Artifact>> = dao.observeArtifactTrash().map { list -> list.map { it.toDomain() } }
    override fun observeArtifact(id: Long): Flow<Artifact?> = dao.observeArtifact(id).map { it?.toDomain() }
    override fun artifactsOf(entryId: Long): Flow<List<Artifact>> = observeArtifacts().map { list -> list.filter { entryId in it.sourceEntryIds } }

    override suspend fun get(id: Long): Artifact? = dao.getArtifact(id)?.toDomain()

    override suspend fun save(artifact: Artifact): Long {
        val title = artifact.title.trimWhitespace()
        if (title.isEmpty()) throw IllegalArgumentException("成果要有个标题")
        val now = clock.millis()
        return if (artifact.id == 0L) {
            dao.insertArtifact(artifact.copy(title = title, createdAt = Instant.ofEpochMilli(now), updatedAt = Instant.ofEpochMilli(now), deletedAt = null).toEntity())
        } else {
            val existing = dao.getArtifact(artifact.id) ?: throw IllegalArgumentException("成果不存在")
            dao.updateArtifact(existing.copy(title = title, content = artifact.content, updatedAt = now))
            artifact.id
        }
    }

    override suspend fun moveToTrash(id: Long) = dao.moveToTrash(id, clock.millis())
    override suspend fun restore(id: Long) = dao.restoreArtifact(id, clock.millis())

    override suspend fun destroy(id: Long) {
        val artifact = dao.getArtifact(id)
        dao.deleteArtifact(id)
        if (artifact != null) tombstone(SyncKeys.artifact(artifact.createdAt), clock.millis())
    }

    override suspend fun destroyOlderThan(before: Instant): Int {
        val which = before.toEpochMilli()
        val now = clock.millis()
        dao.artifactTrashOlderThan(which).forEach { tombstone(SyncKeys.artifact(it.createdAt), now) }
        return dao.deleteArtifactsOlderThan(which)
    }

    override suspend fun destroyAllTrash(): Int {
        val now = clock.millis()
        dao.allArtifactTrash().forEach { tombstone(SyncKeys.artifact(it.createdAt), now) }
        return dao.deleteAllArtifactTrash()
    }

    private suspend fun tombstone(key: String, at: Long) = syncDao.upsert(SyncTombstoneEntity(key, at))
}

private fun String.trimWhitespace(): String = trim { it.isWhitespace() }
