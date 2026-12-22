package com.dailyprogress.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.repository.AiAvailability
import com.dailyprogress.app.domain.stats.Periods
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.domain.usecase.stats.ObserveStats
import com.dailyprogress.app.domain.usecase.stats.StatsData
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

enum class StatsTab { DAY, WEEK, MONTH }

data class StatsUiState(
    val tab: StatsTab, val today: LocalDate, val anchor: LocalDate, val data: StatsData?,
    val aiConfigured: Boolean = false,     // 配置了 AI 服务没有：周视图的胶囊是“周复盘”还是“配置 AI”
    val aiNotice: String? = null,          // 这一周应做是 0 时点了“周复盘”：胶囊下面那行“还没有应做项”
)

/** 周视图 AI 入口的状态：配置了没有、以及“还没有应做项”那行提示 */
private data class AiState(val configured: Boolean = false, val notice: String? = null)

class StatsViewModel(
    observeStats: ObserveStats,
    private val clock: Clock,
    availability: AiAvailability = AiAvailability { flowOf(false) },
) : ViewModel() {
    private val _tab = MutableStateFlow(StatsTab.DAY)
    private val _today = MutableStateFlow(LocalDate.now(clock))
    private val _anchor = MutableStateFlow(_today.value)
    private val _ai = MutableStateFlow(AiState())
    private var noticeJob: Job? = null

    init {
        viewModelScope.launch {
            availability.configured().collect { ready -> _ai.update { it.copy(configured = ready) } }
        }
    }

    val uiState: StateFlow<StatsUiState> = combine(_tab, _today, _anchor, observeStats.observe(_anchor, _today), _ai) { tab, today, anchor, data, ai ->
        StatsUiState(tab, today, anchor, data, ai.configured, ai.notice)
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

    /** 点“周复盘”：这一周应做是 0 就不去，在胶囊下面写一行“还没有应做项”，三秒后收起；可以去的话返回这一周的周一 */
    fun weeklyReview(): LocalDate? {
        val state = uiState.value
        val monday = state.anchor.minusDays((state.anchor.dayOfWeek.value - 1).toLong())
        if ((state.data?.week?.stats?.due ?: 0) > 0) return monday
        noticeJob?.cancel()
        _ai.update { it.copy(notice = NO_DUE_ITEMS) }
        noticeJob = viewModelScope.launch {
            delay(NOTICE_FOR)
            _ai.update { it.copy(notice = null) }
        }
        return null
    }

    companion object {
        const val NOTICE_FOR = 3_000L
        const val NO_DUE_ITEMS = "还没有应做项"
    }
}
