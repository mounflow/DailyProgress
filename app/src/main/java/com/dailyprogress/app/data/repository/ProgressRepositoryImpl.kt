package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.dao.PlanDao
import com.dailyprogress.app.data.db.dao.ProgressDao
import com.dailyprogress.app.data.db.dao.SyncDao
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity
import com.dailyprogress.app.domain.sync.SyncKeys
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.domain.model.ProgressLog
import com.dailyprogress.app.domain.repository.ProgressRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate

class ProgressRepositoryImpl(
    private val dao: ProgressDao,
    private val planDao: PlanDao,
    private val syncDao: SyncDao,
    private val clock: Clock,
) : ProgressRepository {
    override fun observeLogs(): Flow<List<ProgressLog>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun save(planId: Long, date: LocalDate, value: Double?) {
        if (value != null) {
            if (value <= 0) throw IllegalArgumentException("数值要大于 0")
            if (value > 100_000) throw IllegalArgumentException("数值不能超过 100000")
        }
        dao.upsert(ProgressLogEntity(planId, date.toEpochDay(), value, clock.millis()))
    }

    override suspend fun get(planId: Long, date: LocalDate): ProgressLog? =
        dao.get(planId, date.toEpochDay())?.toDomain()

    override suspend fun delete(planId: Long, date: LocalDate) {
        val day = date.toEpochDay()
        dao.delete(planId, day)
        // 留个删除标记，另一台手机同步时才知道这一天被清掉了
        planDao.get(planId)?.let { plan ->
            syncDao.upsert(SyncTombstoneEntity(SyncKeys.progress(plan.createdAt, day), clock.millis()))
        }
    }
}
