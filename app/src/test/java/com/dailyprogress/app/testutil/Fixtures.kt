package com.dailyprogress.app.testutil

import com.dailyprogress.app.domain.model.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

object Fixtures {
    val t0: Instant = Instant.parse("2026-12-01T08:00:00Z")
    fun d(iso: String): LocalDate = LocalDate.parse(iso)

    fun config(
        scheduleType: ScheduleType = ScheduleType.DAILY,
        weekDays: Set<DayOfWeek> = emptySet(),
        timesPerWeek: Int? = null,
        valueType: ValueType = ValueType.NONE,
        unit: String? = null,
        targetValue: Double? = null,
        endDate: LocalDate? = null,
        totalTarget: Double? = null,
        status: PlanStatus = PlanStatus.ACTIVE,
    ) = PlanConfig(scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget, status)

    /** 每一对是“生效日 到 当天的配置”。版本 id 从 1 开始递增。计划的当前配置取最后一条版本。 */
    fun history(
        vararg revisions: Pair<LocalDate, PlanConfig>,
        planId: Long = 1,
        title: String = "计划",
        startDate: LocalDate = d("2026-12-01"),
        logs: Map<LocalDate, ProgressLog> = emptyMap(),
    ): PlanHistory {
        val list = revisions.mapIndexed { i, (from, config) -> PlanRevision(id = i + 1L, planId = planId, effectiveFrom = from, config = config) }
        val plan = Plan(planId, title, startDate, revisions.last().second, t0, t0)
        return PlanHistory(plan, list, logs)
    }

    fun logs(planId: Long = 1, vararg entries: Pair<LocalDate, Double?>): Map<LocalDate, ProgressLog> =
        entries.associate { (date, value) -> date to ProgressLog(planId, date, value, t0) }

    fun task(id: Long, title: String, date: LocalDate, done: Boolean = false, position: Int = 0) =
        Task(id, title, date, if (done) t0 else null, t0, position)
}
