package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.GoalMonth
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.StatsCalculator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class StageGoalData(
    val title: String,                  // 计划名，标题栏用
    val goal: StageGoal?,               // 计划现在没有阶段目标（比如这一页开着的时候被改掉了）时是 null
    val months: List<GoalMonth>,        // 没有目标时是空表
    val today: LocalDate,
)

class ObserveStageGoal(
    private val planRepository: PlanRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 计划不存在时发 null */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(planId: Long, today: Flow<LocalDate>): Flow<StageGoalData?> =
        today.flatMapLatest { day ->
            planRepository.observeHistories().map { list ->
                list.firstOrNull { it.plan.id == planId }?.let { build(it, day) }
            }
        }.flowOn(computeDispatcher)

    fun build(history: PlanHistory, today: LocalDate): StageGoalData {
        val goal = StatsCalculator.stageGoal(history, today)
        return StageGoalData(
            title = history.plan.title,
            goal = goal,
            // 今天及之前的日子有格子，之后的日子没有：月历里记成“还没到”
            months = goal?.let { StatsCalculator.goalMonths(it, StatsCalculator.historyCells(history, it.startDate, it.endDate, today)) } ?: emptyList(),
            today = today,
        )
    }
}
