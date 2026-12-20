package com.dailyprogress.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** 周一 = 1，周二 = 2 … 周日 = 64 */
object WeekDayBits {
    fun encode(days: Set<DayOfWeek>): Int = days.sumOf { 1 shl (it.value - 1) }

    fun decode(bits: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filter { bits and (1 shl (it.value - 1)) != 0 }.toSet()
}

data class Plan(
    val id: Long,
    val title: String,
    val startDate: LocalDate,
    val config: PlanConfig,
    val createdAt: Instant,
    val updatedAt: Instant,
)

/** 进行中但已过截止日期 → ENDED，其余原样 */
fun Plan.statusOn(today: LocalDate): PlanStatus {
    val end = config.endDate
    return if (config.status == PlanStatus.ACTIVE && end != null && end.isBefore(today)) PlanStatus.ENDED else config.status
}

data class PlanRevision(
    val id: Long,
    val planId: Long,
    val effectiveFrom: LocalDate,
    val config: PlanConfig,
)

data class PlanHistory(
    val plan: Plan,
    val revisions: List<PlanRevision>,
    val logs: Map<LocalDate, ProgressLog>,
)
