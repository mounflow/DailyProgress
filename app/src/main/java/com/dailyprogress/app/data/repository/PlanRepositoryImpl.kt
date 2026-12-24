package com.dailyprogress.app.data.repository

import androidx.room.withTransaction
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity
import com.dailyprogress.app.data.db.toColumns
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.domain.model.Plan
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.PlanValidation
import com.dailyprogress.app.domain.sync.SyncKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate

class PlanRepositoryImpl(private val db: AppDatabase, private val clock: Clock) : PlanRepository {
    private val planDao = db.planDao()
    private val progressDao = db.progressDao()

    override fun observePlans(): Flow<List<Plan>> = planDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeHistories(): Flow<List<PlanHistory>> =
        combine(planDao.observeAll(), planDao.observeAllRevisions(), progressDao.observeAll()) { plans, revisions, logs ->
            val revisionsByPlan = revisions.groupBy { it.planId }
            val logsByPlan = logs.groupBy { it.planId }
            plans.map { plan ->
                PlanHistory(
                    plan = plan.toDomain(),
                    revisions = revisionsByPlan[plan.id].orEmpty().map { it.toDomain() },
                    logs = logsByPlan[plan.id].orEmpty().associate { it.date.let(LocalDate::ofEpochDay) to it.toDomain() },
                )
            }
        }

    override suspend fun get(planId: Long): Plan? = planDao.get(planId)?.toDomain()

    override suspend fun getHistory(planId: Long): PlanHistory? {
        val plan = planDao.get(planId)?.toDomain() ?: return null
        val revisions = planDao.revisions(planId).map { it.toDomain() }
        val logs = progressDao.forPlan(planId).map { it.toDomain() }.associateBy { it.date }
        return PlanHistory(plan, revisions, logs)
    }

    override suspend fun create(input: PlanInput, today: LocalDate): Long {
        validate(input, today)
        val normalized = input.normalized()
        val config = PlanConfig.of(normalized, PlanStatus.ACTIVE)
        val now = clock.millis()
        return db.withTransaction {
            val id = planDao.insert(
                PlanEntity(
                    title = normalized.title,
                    startDate = today.toEpochDay(),
                    config = config.toColumns(),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            planDao.insertRevision(PlanRevisionEntity(planId = id, effectiveFrom = today.toEpochDay(), config = config.toColumns()))
            id
        }
    }

    override suspend fun update(planId: Long, input: PlanInput, today: LocalDate, reactivate: Boolean) {
        validate(input, today)
        val normalized = input.normalized()
        db.withTransaction {
            val existing = existing(planId)
            val status = if (reactivate) PlanStatus.ACTIVE else existing.config.toDomain().status
            val config = PlanConfig.of(normalized, status)
            planDao.update(
                existing.copy(
                    title = normalized.title,
                    config = config.toColumns(),
                    updatedAt = clock.millis(),
                ),
            )
            planDao.insertRevision(PlanRevisionEntity(planId = planId, effectiveFrom = today.toEpochDay(), config = config.toColumns()))
        }
    }

    override suspend fun setStatus(planId: Long, status: PlanStatus, today: LocalDate) {
        db.withTransaction {
            val existing = existing(planId)
            val current = existing.config.toDomain()
            if (current.status == status) return@withTransaction
            if (status == PlanStatus.ACTIVE && current.endDate != null && current.endDate.isBefore(today)) {
                throw IllegalArgumentException("截止日期已过，请先修改截止日期或去掉截止日期")
            }
            val config = current.copy(status = status)
            planDao.update(existing.copy(config = config.toColumns(), updatedAt = clock.millis()))
            planDao.insertRevision(PlanRevisionEntity(planId = planId, effectiveFrom = today.toEpochDay(), config = config.toColumns()))
        }
    }

    override suspend fun countLogs(planId: Long): Int = progressDao.count(planId)

    override suspend fun delete(planId: Long) {
        val existing = planDao.get(planId)
        db.withTransaction {
            planDao.delete(planId)
            if (existing != null) db.syncDao().upsert(SyncTombstoneEntity(SyncKeys.plan(existing.createdAt), clock.millis()))
        }
    }

    private suspend fun existing(planId: Long): PlanEntity =
        planDao.get(planId) ?: throw IllegalArgumentException("计划不存在")

    private fun validate(input: PlanInput, today: LocalDate) {
        val errors = PlanValidation.validate(input, today)
        if (errors.isNotEmpty()) throw IllegalArgumentException(errors.joinToString("；") { it.message })
    }
}
