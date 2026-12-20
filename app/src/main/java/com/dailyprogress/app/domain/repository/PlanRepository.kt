package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.Plan
import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.PlanStatus
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface PlanRepository {
    fun observePlans(): Flow<List<Plan>>                       // 按 id 升序
    fun observeHistories(): Flow<List<PlanHistory>>            // 全部计划，连同全部版本和全部执行记录
    suspend fun get(planId: Long): Plan?                       // 没有这个计划时是 null
    suspend fun getHistory(planId: Long): PlanHistory?
    suspend fun create(input: PlanInput, today: LocalDate): Long
    suspend fun update(planId: Long, input: PlanInput, today: LocalDate, reactivate: Boolean)
    suspend fun setStatus(planId: Long, status: PlanStatus, today: LocalDate)
    suspend fun countLogs(planId: Long): Int
    suspend fun delete(planId: Long)
}
