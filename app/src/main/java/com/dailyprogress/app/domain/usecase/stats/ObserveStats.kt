package com.dailyprogress.app.domain.usecase.stats

import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.domain.stats.DayStats
import com.dailyprogress.app.domain.stats.HeatmapCell
import com.dailyprogress.app.domain.stats.PeriodStats
import com.dailyprogress.app.domain.stats.Periods
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.TrendPoint
import com.dailyprogress.app.domain.stats.TrendUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

data class DayViewData(val month: YearMonth, val heatmap: List<HeatmapCell>, val selected: DayStats)

data class PeriodViewData(val unit: TrendUnit, val range: DateRange, val stats: PeriodStats, val trend: List<TrendPoint>)

data class StatsData(
    val isEmpty: Boolean,
    val today: LocalDate,
    val anchor: LocalDate,
    val day: DayViewData,
    val week: PeriodViewData,
    val month: PeriodViewData,
)

class ObserveStats(
    private val planRepository: PlanRepository,
    private val taskRepository: TaskRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 这是四个观察用例里最重的一个（日、周、月和两条趋势），必须在 computeDispatcher 上算 */
    fun observe(anchor: Flow<LocalDate>, today: Flow<LocalDate>): Flow<StatsData> =
        combine(planRepository.observeHistories(), taskRepository.observeTasks(), anchor, today) { histories, tasks, a, td ->
            build(histories, tasks, a, td)
        }.flowOn(computeDispatcher)

    companion object {
        fun build(histories: List<PlanHistory>, tasks: List<Task>, anchor: LocalDate, today: LocalDate): StatsData {
            val month = YearMonth.from(anchor)
            val week = Periods.weekOf(anchor)
            val monthRange = Periods.monthOf(anchor)
            return StatsData(
                isEmpty = histories.isEmpty() && tasks.isEmpty(),
                today = today,
                anchor = anchor,
                day = DayViewData(
                    month = month,
                    heatmap = StatsCalculator.monthHeatmap(month, today, histories, tasks),
                    selected = StatsCalculator.dayStats(anchor, today, histories, tasks),
                ),
                week = PeriodViewData(
                    unit = TrendUnit.WEEK,
                    range = week,
                    stats = StatsCalculator.periodStats(week.from, week.to, today, histories, tasks),
                    trend = StatsCalculator.trend(TrendUnit.WEEK, 8, anchor, today, histories, tasks),
                ),
                month = PeriodViewData(
                    unit = TrendUnit.MONTH,
                    range = monthRange,
                    stats = StatsCalculator.periodStats(monthRange.from, monthRange.to, today, histories, tasks),
                    trend = StatsCalculator.trend(TrendUnit.MONTH, 6, anchor, today, histories, tasks),
                ),
            )
        }
    }
}
