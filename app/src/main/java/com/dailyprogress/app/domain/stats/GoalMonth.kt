package com.dailyprogress.app.domain.stats

import java.time.LocalDate
import java.time.YearMonth

/** 目标期里的一个月：这个月里属于目标期的日子，按日期先后 */
data class GoalMonth(val month: YearMonth, val days: List<GoalDay>)

/** 目标期里的一天。state 是 null 表示还没到（今天之后） */
data class GoalDay(val date: LocalDate, val state: HistoryCellState?)
