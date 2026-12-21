package com.dailyprogress.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.dailyprogress.app.data.db.entity.TaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Insert suspend fun insert(task: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(task: TaskEntity): Long
    @Update suspend fun update(task: TaskEntity)
    @Query("SELECT * FROM task WHERE id = :id") suspend fun get(id: Long): TaskEntity?
    @Query("DELETE FROM task WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM task ORDER BY date, position, id") fun observeAll(): Flow<List<TaskEntity>>
    @Query("SELECT COALESCE(MAX(position), -1) FROM task WHERE date = :date") suspend fun maxPosition(date: Long): Int

    // 备份用的：整表读、整表删、整表写
    @Query("SELECT * FROM task ORDER BY id") suspend fun all(): List<TaskEntity>
    @Query("DELETE FROM task") suspend fun deleteAll()
    @Insert suspend fun insertAll(tasks: List<TaskEntity>)
}
