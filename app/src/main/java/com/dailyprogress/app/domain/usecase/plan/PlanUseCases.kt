package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.domain.model.Plan
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.repository.PlanRepository
import java.time.LocalDate

class PlanUseCases(private val planRepository: PlanRepository) {
    suspend fun get(planId: Long): Plan? = planRepository.get(planId)

    suspend fun create(input: PlanInput, today: LocalDate): Result<Long> =
        runCatching { planRepository.create(input, today) }

    suspend fun update(planId: Long, input: PlanInput, today: LocalDate, reactivate: Boolean): Result<Unit> =
        runCatching { planRepository.update(planId, input, today, reactivate) }

    suspend fun setStatus(planId: Long, status: PlanStatus, today: LocalDate): Result<Unit> =
        runCatching { planRepository.setStatus(planId, status, today) }

    suspend fun countLogs(planId: Long): Int = planRepository.countLogs(planId)

    suspend fun delete(planId: Long): Result<Unit> = runCatching { planRepository.delete(planId) }
}
