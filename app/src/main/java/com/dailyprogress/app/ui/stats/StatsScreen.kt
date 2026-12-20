package com.dailyprogress.app.ui.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.stats.DayItem
import com.dailyprogress.app.domain.stats.PlanStats
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.TrendPoint
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.domain.stats.UnitTotal
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.ItemKind
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.Bar
import com.dailyprogress.app.ui.components.BarChart
import com.dailyprogress.app.ui.components.HeatmapCalendar
import java.time.LocalDate
import java.time.YearMonth

data class StatsActions(
    val onSelectTab: (StatsTab) -> Unit = {},
    val onSelectDate: (LocalDate) -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onBackToToday: () -> Unit = {},
    val onOpenPlan: (Long) -> Unit = {},
    val onNewPlan: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onOpenPlan: (Long) -> Unit,
    onNewPlan: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    StatsContent(
        state = state,
        actions = StatsActions(
            onSelectTab = viewModel::selectTab,
            onSelectDate = viewModel::selectDate,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onBackToToday = viewModel::backToToday,
            onOpenPlan = onOpenPlan,
            onNewPlan = onNewPlan,
            onOpenSettings = onOpenSettings,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsContent(state: StatsUiState, actions: StatsActions) {
    Scaffold(
        modifier = Modifier.testTag("page-stats"),
        topBar = {
            TopAppBar(
                title = { Text("统计") },
                actions = {
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "设置")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
                listOf(StatsTab.DAY to "日", StatsTab.WEEK to "周", StatsTab.MONTH to "月").forEach { (tab, label) ->
                    Tab(
                        selected = state.tab == tab,
                        onClick = { actions.onSelectTab(tab) },
                        text = { Text(label) },
                        modifier = Modifier.testTag("stats-tab-${tab.name.lowercase()}"),
                    )
                }
            }
            val data = state.data ?: return@Column
            if (data.isEmpty) {
                EmptyState("还没有计划，先去新建一个吧。", "新建计划", actions.onNewPlan, Modifier.weight(1f))
            } else {
                when (state.tab) {
                    StatsTab.DAY -> DayView(data.day, state.today, state.anchor, actions)
                    StatsTab.WEEK -> PeriodView(TrendUnit.WEEK, data.week, state.today, state.anchor, actions)
                    StatsTab.MONTH -> PeriodView(TrendUnit.MONTH, data.month, state.today, state.anchor, actions)
                }
            }
        }
    }
}

/** 分项列表的三列：名称 | 完成情况 | 本期累计。后两列定宽、右对齐，各行才对得齐 */
private val RateColumn = 92.dp
private val TotalColumn = 80.dp
private val ColumnGap = 16.dp

@Composable
private fun DayView(data: DayViewData, today: LocalDate, anchor: LocalDate, actions: StatsActions) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PeriodArrows(Formatting.monthLabel(data.month), "上一个月", "下一个月", actions)
        if (anchor != today) {
            TextButton(
                onClick = actions.onBackToToday,
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("stats-back-to-today"),
            ) { Text("回到今天") }
        }
        HeatmapCalendar(data.month, data.heatmap, data.selected.date, actions.onSelectDate, Modifier.padding(horizontal = 8.dp))
        val selected = data.selected
        OverviewCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(Formatting.dayTitle(selected.date, today), style = MaterialTheme.typography.titleMedium)
            if (selected.due == 0) {
                Text("这天没有应做项", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("stats-no-due"))
            } else {
                Caption("完成率", Modifier.padding(top = 8.dp))
                Text(Formatting.rate(selected.due, selected.done), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("stats-rate"))
            }
            if (selected.totals.isNotEmpty()) {
                Caption("累计", Modifier.padding(top = 8.dp))
                Text(TotalsLine(selected.totals), style = MaterialTheme.typography.bodyLarge)
            }
        }
        for (item in selected.items) {
            StatsItemRow(item, actions.onOpenPlan)
        }
    }
}

/** 周视图、月视图：概览、分项列表、趋势柱状图 */
@Composable
private fun PeriodView(unit: TrendUnit, view: PeriodViewData, today: LocalDate, anchor: LocalDate, actions: StatsActions) {
    val isWeek = unit == TrendUnit.WEEK
    val title = if (isWeek) Formatting.rangeLabel(view.range) else Formatting.monthLabel(YearMonth.from(view.range.from))
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PeriodArrows(title, if (isWeek) "上一周" else "上一个月", if (isWeek) "下一周" else "下一个月", actions)
        if (anchor != today) {
            TextButton(
                onClick = actions.onBackToToday,
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("stats-back-to-today"),
            ) { Text(if (isWeek) "回到本周" else "回到本月") }
        }
        OverviewCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (view.stats.due == 0) {
                Text("本期没有应做项", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("stats-no-due"))
            } else {
                Caption("完成率")
                Text(Formatting.rate(view.stats.due, view.stats.done), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("stats-rate"))
                if (view.stats.totals.isNotEmpty()) {
                    Caption("累计", Modifier.padding(top = 8.dp))
                    Text(TotalsLine(view.stats.totals), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (view.stats.due > 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)) {
                Spacer(Modifier.weight(1f))
                Caption("完成情况", Modifier.width(RateColumn).padding(end = 0.dp))
                Spacer(Modifier.width(ColumnGap))
                Caption("本期累计", Modifier.width(TotalColumn))
            }
            for (plan in view.stats.plans) {
                PlanStatRow(plan, actions.onOpenPlan)
            }
            if (view.stats.tasksDue > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .testTag("stats-tasks")
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("临时任务", modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(ColumnGap))
                    Text("${view.stats.tasksDone}/${view.stats.tasksDue}", textAlign = TextAlign.End, modifier = Modifier.width(RateColumn))
                    Spacer(Modifier.width(ColumnGap))
                    Spacer(Modifier.width(TotalColumn))
                }
            }
        }
        Text(
            if (isWeek) "最近 8 周" else "最近 6 个月",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        BarChart(
            view.trend.mapIndexed { i, p ->
                Bar(Formatting.trendLabel(p, unit), StatsCalculator.completionRate(p.due, p.done), "stats-bar-$i")
            },
            Modifier.padding(horizontal = 8.dp),
        )
    }
}

/** 前后切换一行：两边是箭头，中间是标题。用尖括号而不是返回箭头，免得读成“返回” */
@Composable
private fun PeriodArrows(title: String, previous: String, next: String, actions: StatsActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onPrevious) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = previous)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).testTag("stats-title"),
        )
        IconButton(onClick = actions.onNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = next)
        }
    }
}

/** 几种单位的累计量写在一行：“20 个 · 15 分钟” */
private fun TotalsLine(totals: List<UnitTotal>): String = totals.joinToString(" · ") { Formatting.value(it.value, it.unit) }

/** 概览卡片：完成率放大，累计量跟在后面 */
@Composable
private fun OverviewCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = modifier)
}

@Composable
private fun PlanStatRow(plan: PlanStats, onOpenPlan: (Long) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable { onOpenPlan(plan.planId) }
            .testTag("stats-plan-${plan.planId}")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(plan.title, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(ColumnGap))
        Text(Formatting.rate(plan.due, plan.done), textAlign = TextAlign.End, modifier = Modifier.width(RateColumn))
        Spacer(Modifier.width(ColumnGap))
        Box(Modifier.width(TotalColumn)) {
            plan.totalValue?.let { total ->
                Text(Formatting.value(total, plan.valueType.displayUnit(plan.unit)), textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun StatsItemRow(item: DayItem, onOpenPlan: (Long) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (item.kind == ItemKind.PLAN) Modifier.clickable { onOpenPlan(item.refId) } else Modifier)
            .testTag("stats-item-${item.refId}")
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(item.title, modifier = Modifier.weight(1f))
        val unit = item.valueType.displayUnit(item.unit)
        val text = when {
            item.value != null && item.targetValue != null -> Formatting.progress(item.value, item.targetValue, unit)
            item.value != null -> "已记 " + Formatting.value(item.value, unit)
            else -> ""
        }
        // 状态一列、数值一列，各自右对齐，各行才对得齐
        Text(
            when (item.state) {
                ItemState.DONE -> "完成"
                ItemState.PARTIAL -> "部分完成"
                ItemState.MISSED -> "未完成"
                null -> ""
            },
            textAlign = TextAlign.End,
            modifier = Modifier.width(76.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 96.dp))
    }
}
