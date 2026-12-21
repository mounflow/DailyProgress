package com.dailyprogress.app.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Insert suspend fun insert(plan: PlanEntity): Long
    @Update suspend fun update(plan: PlanEntity)
    @Query("SELECT * FROM plan WHERE id = :id") suspend fun get(id: Long): PlanEntity?
    @Query("DELETE FROM plan WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM plan ORDER BY id") fun observeAll(): Flow<List<PlanEntity>>
    @Query("SELECT * FROM plan_revision WHERE plan_id = :planId ORDER BY effective_from, id") suspend fun revisions(planId: Long): List<PlanRevisionEntity>
    @Query("SELECT * FROM plan_revision ORDER BY plan_id, effective_from, id") fun observeAllRevisions(): Flow<List<PlanRevisionEntity>>
    @Insert suspend fun insertRevision(revision: PlanRevisionEntity): Long

    // 备份用的：整表读、整表删、整表写
    @Query("SELECT * FROM plan ORDER BY id") suspend fun all(): List<PlanEntity>
    @Query("SELECT * FROM plan_revision ORDER BY id") suspend fun allRevisions(): List<PlanRevisionEntity>
    @Query("DELETE FROM plan") suspend fun deleteAll()
    @Query("DELETE FROM plan_revision") suspend fun deleteAllRevisions()
    @Insert suspend fun insertAll(plans: List<PlanEntity>)
    @Insert suspend fun insertRevisions(revisions: List<PlanRevisionEntity>)
}
