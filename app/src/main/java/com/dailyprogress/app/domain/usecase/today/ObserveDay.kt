package com.dailyprogress.app.domain.usecase.today

import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.domain.stats.DayStats
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.domain.stats.StatsCalculator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/**
 * [stageGoals]：截至今天（不是 [DayData] 对应的那一天）进行中、设了阶段总量的计划的目标，按创建顺序。
 * 目标只跟今天比，所以翻到别的日期时界面不显示它。
 */
data class DayData(
    val stats: DayStats, val histories: List<PlanHistory>, val tasks: List<Task>,
    val stageGoals: List<StageGoal>,
)

class ObserveDay(
    private val planRepository: PlanRepository,
    private val taskRepository: TaskRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 合表和统计都在 computeDispatcher 上算，不占调用方（主线程）的时间 */
    fun day(date: LocalDate, today: LocalDate): Flow<DayData> =
        combine(planRepository.observeHistories(), taskRepository.observeTasks()) { histories, tasks ->
            DayData(
                StatsCalculator.dayStats(date, today, histories, tasks), histories, tasks,
                histories.mapNotNull { StatsCalculator.stageGoal(it, today) }.filter { it.status == PlanStatus.ACTIVE },
            )
        }.flowOn(computeDispatcher)
}
