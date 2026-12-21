package com.dailyprogress.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress_log ORDER BY date") fun observeAll(): Flow<List<ProgressLogEntity>>
    @Query("SELECT * FROM progress_log WHERE plan_id = :planId AND date = :date") suspend fun get(planId: Long, date: Long): ProgressLogEntity?
    @Upsert suspend fun upsert(log: ProgressLogEntity)
    @Query("DELETE FROM progress_log WHERE plan_id = :planId AND date = :date") suspend fun delete(planId: Long, date: Long)
    @Query("SELECT COUNT(*) FROM progress_log WHERE plan_id = :planId") suspend fun count(planId: Long): Int
    @Query("SELECT * FROM progress_log WHERE plan_id = :planId ORDER BY date") suspend fun forPlan(planId: Long): List<ProgressLogEntity>

    // 备份用的：整表读、整表删、整表写
    @Query("SELECT * FROM progress_log ORDER BY plan_id, date") suspend fun all(): List<ProgressLogEntity>
    @Query("DELETE FROM progress_log") suspend fun deleteAll()
    @Insert suspend fun insertAll(logs: List<ProgressLogEntity>)
}
