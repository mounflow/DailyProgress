package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.PlanRevision
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ScheduleType
import java.time.LocalDate

object ScheduleRules {
    /** 生效日不晚于 date 的最后一条；同一天多条取 id 最大的 */
    fun effective(history: PlanHistory, date: LocalDate): PlanRevision? =
        history.revisions
            .filter { !it.effectiveFrom.isAfter(date) }
            .maxWithOrNull(compareBy<PlanRevision> { it.effectiveFrom }.thenBy { it.id })

    /** 有生效版本，状态 ACTIVE，不早于开始日期，不晚于截止日期 */
    fun isActive(history: PlanHistory, date: LocalDate): Boolean {
        val config = effective(history, date)?.config ?: return false
        if (config.status != PlanStatus.ACTIVE) return false
        if (date.isBefore(history.plan.startDate)) return false
        if (config.endDate != null && date.isAfter(config.endDate)) return false
        return true
    }

    /** DAILY 恒为 true；WEEKLY_DAYS 看星期；WEEKLY_TIMES 恒为 false */
    fun dueOn(config: PlanConfig, date: LocalDate): Boolean = when (config.scheduleType) {
        ScheduleType.DAILY -> true
        ScheduleType.WEEKLY_DAYS -> date.dayOfWeek in config.weekDays
        ScheduleType.WEEKLY_TIMES -> false
    }

    fun activeDays(history: PlanHistory, from: LocalDate, to: LocalDate): Int {
        if (from.isAfter(to)) return 0
        var count = 0
        var day = from
        while (!day.isAfter(to)) {
            if (isActive(history, day)) count++
            day = day.plusDays(1)
        }
        return count
    }

    /**
     * 每周 N 次的应做数：floor(N × 进行中的天数 ÷ 7)（PRD 5.2）。
     * N 在中途变过才分段、分别取整再相加。只改名称或目标、暂停再恢复，N 没变，不拆开：
     * 暂停的日子本来就不算进行中，再按版本取整会把应做数算少。
     */
    fun weeklyTimesQuota(history: PlanHistory, from: LocalDate, to: LocalDate): Int {
        if (from.isAfter(to)) return 0
        var total = 0
        var segmentN = 0
        var segmentActive = 0
        var day = from
        while (!day.isAfter(to)) {
            val config = effective(history, day)?.config
            val n = if (config?.scheduleType == ScheduleType.WEEKLY_TIMES) config.timesPerWeek ?: 0 else 0
            if (n != segmentN) {
                total += segmentN * segmentActive / 7
                segmentN = n
                segmentActive = 0
            }
            if (isActive(history, day)) segmentActive++
            day = day.plusDays(1)
        }
        total += segmentN * segmentActive / 7
        return total
    }
}
