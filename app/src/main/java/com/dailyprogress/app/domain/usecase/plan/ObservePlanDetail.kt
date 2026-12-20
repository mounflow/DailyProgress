package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.domain.model.Plan
import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.statusOn
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.HistoryCellState
import com.dailyprogress.app.domain.stats.Periods
import com.dailyprogress.app.domain.stats.PlanHistoryCell
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.TrendPoint
import com.dailyprogress.app.domain.stats.TrendUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class PlanDetailData(
    val plan: Plan, val history: PlanHistory,
    val status: PlanStatus,                 // plan.statusOn(today)
    val scheduleSummary: String,            // Formatting.scheduleSummary(config)
    val targetSummary: String,              // Formatting.targetSummary(config)
    val weekProgress: String,               // 进行中：Formatting.weekProgress(w.done, w.due, true)；否则 WEEK_PROGRESS_INACTIVE
    val stage: StageGoal?,                  // 设了阶段总量和截止日期时的阶段目标；否则 null
    val cells: List<PlanHistoryCell>,       // historyCells(history, historyWindowStart(today), today, today)
    val trend: List<TrendPoint>,            // trend(TrendUnit.WEEK, 12, today, today, listOf(history), emptyList(), plan.id)
    val totalDone: Int, val totalValue: Double?,
)

class ObservePlanDetail(
    private val planRepository: PlanRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 计划不存在时发 null */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(planId: Long, today: Flow<LocalDate>): Flow<PlanDetailData?> =
        today.flatMapLatest { day ->
            planRepository.observeHistories().map { list ->
                list.firstOrNull { it.plan.id == planId }?.let { build(it, day) }
            }
        }.flowOn(computeDispatcher)

    fun build(history: PlanHistory, today: LocalDate): PlanDetailData {
        val plan = history.plan
        val status = plan.statusOn(today)
        val week = StatsCalculator.weekProgress(history, today)
        val totals = StatsCalculator.planTotals(history, today)
        return PlanDetailData(
            plan = plan,
            history = history,
            status = status,
            scheduleSummary = Formatting.scheduleSummary(plan.config),
            targetSummary = Formatting.targetSummary(plan.config),
            weekProgress = if (status == PlanStatus.ACTIVE) Formatting.weekProgress(week.done, week.due, active = true)
            else Formatting.WEEK_PROGRESS_INACTIVE,
            stage = StatsCalculator.stageGoal(history, today),
            cells = StatsCalculator.historyCells(history, Periods.historyWindowStart(today), today, today),
            trend = StatsCalculator.trend(TrendUnit.WEEK, 12, today, today, listOf(history), emptyList(), plan.id),
            totalDone = totals.doneCount,
            totalValue = totals.totalValue,
        )
    }
}
