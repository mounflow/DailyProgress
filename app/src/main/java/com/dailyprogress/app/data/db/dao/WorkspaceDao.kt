package com.dailyprogress.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {
    @Insert suspend fun insert(entry: WorkspaceEntryEntity): Long
    @Update suspend fun update(entry: WorkspaceEntryEntity)
    @Query("SELECT * FROM workspace_entry WHERE id = :id") suspend fun get(id: Long): WorkspaceEntryEntity?
    @Query("SELECT * FROM workspace_entry WHERE id = :id AND deleted_at IS NULL") fun observe(id: Long): Flow<WorkspaceEntryEntity?>
    @Query("SELECT * FROM workspace_entry WHERE deleted_at IS NULL ORDER BY created_at DESC, id DESC") fun observeActive(): Flow<List<WorkspaceEntryEntity>>
    @Query("SELECT * FROM workspace_entry WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC") fun observeTrash(): Flow<List<WorkspaceEntryEntity>>
    @Query("UPDATE workspace_entry SET deleted_at = :at, updated_at = :at WHERE id = :id AND deleted_at IS NULL") suspend fun moveToTrash(id: Long, at: Long)
    @Query("UPDATE workspace_entry SET deleted_at = NULL, updated_at = :at WHERE id = :id") suspend fun restore(id: Long, at: Long)
    @Query("DELETE FROM workspace_entry WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM workspace_entry WHERE deleted_at IS NOT NULL AND deleted_at < :before") suspend fun deleteOlderThan(before: Long): Int
    @Query("DELETE FROM workspace_entry WHERE deleted_at IS NOT NULL") suspend fun deleteAllTrash(): Int
    @Query("SELECT * FROM workspace_entry WHERE deleted_at IS NOT NULL AND deleted_at < :before") suspend fun trashOlderThan(before: Long): List<WorkspaceEntryEntity>
    @Query("SELECT * FROM workspace_entry WHERE deleted_at IS NOT NULL") suspend fun allTrash(): List<WorkspaceEntryEntity>
    @Query("SELECT DISTINCT category FROM workspace_entry WHERE deleted_at IS NULL AND category IS NOT NULL ORDER BY category") fun observeCategories(): Flow<List<String>>
    /** 搜索（SQLite LIKE）：标题、正文、分类、标签任意一处含关键词；可按创建时间筛。不含回收站里的 */
    @Query(
        "SELECT * FROM workspace_entry WHERE deleted_at IS NULL" +
            " AND (:from IS NULL OR created_at >= :from) AND (:to IS NULL OR created_at < :to)" +
            " AND (:pattern IS NULL OR IFNULL(title, '') LIKE :pattern ESCAPE '\\' OR content LIKE :pattern ESCAPE '\\'" +
            " OR IFNULL(category, '') LIKE :pattern ESCAPE '\\' OR tags LIKE :pattern ESCAPE '\\')" +
            " ORDER BY created_at DESC, id DESC LIMIT :limit",
    )
    suspend fun search(pattern: String?, from: Long?, to: Long?, limit: Int): List<WorkspaceEntryEntity>

    // 备份用的：整表读（含回收站里的）、整表删、整表写
    @Query("SELECT * FROM workspace_entry ORDER BY id") suspend fun all(): List<WorkspaceEntryEntity>
    @Query("DELETE FROM workspace_entry") suspend fun deleteAll()
    @Insert suspend fun insertAll(entries: List<WorkspaceEntryEntity>)
}
