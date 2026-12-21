package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.Artifact
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface ArtifactRepository {
    fun observeArtifacts(): Flow<List<Artifact>>        // 不含回收站；创建时间新的在前
    fun observeTrash(): Flow<List<Artifact>>           // 删除时间新的在前
    fun observeArtifact(id: Long): Flow<Artifact?>     // 在回收站里的不算
    fun artifactsOf(entryId: Long): Flow<List<Artifact>>   // 来源里有这条记录的，不含回收站
    suspend fun get(id: Long): Artifact?
    /** id 为 0 是新建；否则只改标题、正文和更新时间。标题去掉首尾空白后必须有字 */
    suspend fun save(artifact: Artifact): Long
    suspend fun moveToTrash(id: Long)
    suspend fun restore(id: Long)
    suspend fun destroy(id: Long)                      // 物理删除
    suspend fun destroyOlderThan(before: Instant): Int // 物理删除 deletedAt 早于 before 的，返回删了几条
    suspend fun destroyAllTrash(): Int
}
