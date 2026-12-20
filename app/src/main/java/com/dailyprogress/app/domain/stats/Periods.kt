package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.DateRange
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

object Periods {
    /** 周一到周日 */
    fun weekOf(date: LocalDate): DateRange = DateRange(date.with(DayOfWeek.MONDAY), date.with(DayOfWeek.SUNDAY))

    /** 自然月 */
    fun monthOf(date: LocalDate): DateRange {
        val month = YearMonth.from(date)
        return DateRange(month.atDay(1), month.atEndOfMonth())
    }

    fun rangeOf(unit: TrendUnit, date: LocalDate): DateRange = when (unit) {
        TrendUnit.WEEK -> weekOf(date)
        TrendUnit.MONTH -> monthOf(date)
    }

    /** 周按 7 天平移；月平移后超出月末时取月末 */
    fun shift(date: LocalDate, unit: TrendUnit, amount: Long): LocalDate = when (unit) {
        TrendUnit.WEEK -> date.plusDays(7 * amount)
        TrendUnit.MONTH -> date.plusMonths(amount)
    }

    /** 近三个月：两个月前那个月的 1 号 */
    fun historyWindowStart(today: LocalDate): LocalDate = today.minusMonths(2).withDayOfMonth(1)
}
