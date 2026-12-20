package com.dailyprogress.app.domain.usecase.plan

import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.statusOn
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.StatsCalculator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

data class PlanRow(val id: Long, val title: String, val scheduleSummary: String, val weekProgress: String, val stage: String?)
data class PlanListData(val active: List<PlanRow>, val paused: List<PlanRow>, val ended: List<PlanRow>)

class ObservePlanList(
    private val planRepository: PlanRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    fun observe(today: Flow<LocalDate>): Flow<PlanListData> =
        combine(planRepository.observeHistories(), today) { histories, day -> build(histories, day) }
            .flowOn(computeDispatcher)

    fun build(histories: List<PlanHistory>, today: LocalDate): PlanListData {
        val active = mutableListOf<PlanRow>()
        val paused = mutableListOf<PlanRow>()
        val ended = mutableListOf<PlanRow>()
        for (history in histories.sortedBy { it.plan.id }) {
            val status = history.plan.statusOn(today)
            val week = StatsCalculator.weekProgress(history, today)
            val row = PlanRow(
                id = history.plan.id,
                title = history.plan.title,
                scheduleSummary = Formatting.scheduleSummary(history.plan.config),
                weekProgress = if (status == PlanStatus.ACTIVE) Formatting.weekProgress(week.done, week.due, active = true)
                else Formatting.WEEK_PROGRESS_INACTIVE,
                stage = StatsCalculator.stageProgress(history, today)?.let { Formatting.stage(it) },
            )
            when (status) {
                PlanStatus.ACTIVE -> active += row
                PlanStatus.PAUSED -> paused += row
                PlanStatus.ENDED -> ended += row
            }
        }
        return PlanListData(active, paused, ended)
    }
}
