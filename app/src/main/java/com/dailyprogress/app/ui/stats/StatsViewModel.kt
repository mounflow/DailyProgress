package com.dailyprogress.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.stats.Periods
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.domain.usecase.stats.StatsData
import com.dailyprogress.app.domain.usecase.stats.ObserveStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.Clock
import java.time.LocalDate

enum class StatsTab { DAY, WEEK, MONTH }

data class StatsUiState(val tab: StatsTab, val today: LocalDate, val anchor: LocalDate, val data: StatsData?)

class StatsViewModel(observeStats: ObserveStats, private val clock: Clock) : ViewModel() {
    private val _tab = MutableStateFlow(StatsTab.DAY)
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _anchor = MutableStateFlow(_today.value)

    val uiState: StateFlow<StatsUiState> = combine(_tab, _today, _anchor, observeStats.observe(_anchor, _today)) { tab, today, anchor, data ->
        StatsUiState(tab, today, anchor, data)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StatsUiState(StatsTab.DAY, _today.value, _anchor.value, null))

    fun selectTab(tab: StatsTab) { _tab.value = tab }

    /** 日视图点日历的某一天：anchor 就是这个日期 */
    fun selectDate(date: LocalDate) { _anchor.value = date }

    /**
     * 按当前 tab 移动：日视图 ±1 个月，周视图 ±7 天，月视图 ±1 月。
     * 日视图的日历一次只显示一个月，具体哪一天靠点日历；箭头只负责翻月，否则翻到上个月要点二十多下。
     */
    fun previous() = shift(-1)
    fun next() = shift(1)

    private fun shift(amount: Long) {
        _anchor.update { anchor ->
            when (_tab.value) {
                StatsTab.DAY, StatsTab.MONTH -> Periods.shift(anchor, TrendUnit.MONTH, amount)
                StatsTab.WEEK -> anchor.plusDays(7 * amount)
            }
        }
    }

    /** anchor = today（周视图是本周，月视图是本月） */
    fun backToToday() { _anchor.value = _today.value }

    /** 重读时钟；anchor 原来是旧“今天”时跟到新“今天” */
    fun refreshToday() {
        val newToday = LocalDate.now(clock)
        if (newToday == _today.value) return
        if (_anchor.value == _today.value) _anchor.value = newToday
        _today.value = newToday
    }
}
