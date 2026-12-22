package com.dailyprogress.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.stats.*
import com.dailyprogress.app.domain.usecase.stats.DayViewData
import com.dailyprogress.app.domain.usecase.stats.PeriodViewData
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Bar
import com.dailyprogress.app.ui.components.BarChart
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.HeatmapCalendar
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.components.SegmentOption
import com.dailyprogress.app.ui.components.SegmentedControl
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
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
    val onWeeklyReview: (LocalDate) -> Unit = {},    // 周视图的“周复盘”：参数是这一周的周一
    val onConfigureAi: () -> Unit = {},
)

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onOpenPlan: (Long) -> Unit,
    onNewPlan: () -> Unit,
    onOpenSettings: () -> Unit,
    onWeeklyReview: (LocalDate) -> Unit,
    onConfigureAi: () -> Unit,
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
            onWeeklyReview = { viewModel.weeklyReview()?.let(onWeeklyReview) },
            onConfigureAi = onConfigureAi,
        ),
    )
}

@Composable
fun StatsContent(state: StatsUiState, actions: StatsActions) {
    Scaffold(
        modifier = Modifier.testTag("page-stats"),
        topBar = { AppTopBar("统计", actions = { RoundIconButton(Icons.Filled.Settings, "设置", actions.onOpenSettings) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SegmentedControl(
                options = listOf(SegmentOption("日", "stats-tab-day"), SegmentOption("周", "stats-tab-week"), SegmentOption("月", "stats-tab-month")),
                selected = state.tab.ordinal,
                onSelect = { actions.onSelectTab(StatsTab.entries[it]) },
                modifier = Modifier.padding(horizontal = Dimens.pagePadding, vertical = 6.dp).fillMaxWidth(),
            )
            val data = state.data ?: return@Column
            if (data.isEmpty) {
                EmptyState("还没有计划，先去新建一个吧。", "新建计划", actions.onNewPlan, Modifier.weight(1f))
            } else {
                when (state.tab) {
                    StatsTab.DAY -> DayView(data.day, state.today, state.anchor, actions)
                    StatsTab.WEEK -> PeriodView(TrendUnit.WEEK, data.week, state.today, state.anchor, actions, state.aiConfigured, state.aiNotice)
                    StatsTab.MONTH -> PeriodView(TrendUnit.MONTH, data.month, state.today, state.anchor, actions, state.aiConfigured, state.aiNotice)
                }
            }
        }
    }
}

/** 页面里卡片与卡片之间的距离 */
private val BlockGap = 10.dp

/** 分项列表的三列：名称 | 完成情况 | 本期累计。后两列定宽、右对齐，各行才对得齐 */
private val RateColumn = 92.dp
private val TotalColumn = 80.dp
private val ColumnGap = 16.dp

@Composable
private fun DayView(data: DayViewData, today: LocalDate, anchor: LocalDate, actions: StatsActions) {
    val selected = data.selected
    val totals = selected.totals.takeIf { it.isNotEmpty() }?.let(::TotalsLine)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PeriodArrows(Formatting.monthLabel(data.month), "上一个月", "下一个月", actions)
        if (anchor != today) BackPill("回到今天", actions.onBackToToday)
        AppCard(Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().testTag("stats-calendar")) {
            HeatmapCalendar(data.month, data.heatmap, selected.date, actions.onSelectDate, Modifier.fillMaxWidth(), today = today)
        }
        AppCard(Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().padding(top = BlockGap)) {
            Text(Formatting.dayTitle(selected.date, today), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            if (selected.due == 0) {
                Text(
                    "这天没有应做项",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("stats-no-due"),
                )
                // 没有应做项但有记录值时，累计照常显示，接在后面留一点空
                if (totals != null) Spacer(Modifier.height(10.dp))
            }
            OverviewColumns(rate = Formatting.rate(selected.due, selected.done).takeIf { selected.due > 0 }, totals = totals)
        }
        if (selected.items.isNotEmpty()) {
            AppCard(
                Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().padding(top = BlockGap),
                contentPadding = PaddingValues(4.dp),
            ) {
                selected.items.forEachIndexed { index, item ->
                    if (index > 0) Spacer(Modifier.height(3.dp))
                    StatsItemRow(item, actions.onOpenPlan)
                }
            }
        }
    }
}

/** 周视图、月视图：概览、分项列表、趋势柱状图 */
@Composable
private fun PeriodView(
    unit: TrendUnit, view: PeriodViewData, today: LocalDate, anchor: LocalDate, actions: StatsActions,
    aiConfigured: Boolean, aiNotice: String?,
) {
    val isWeek = unit == TrendUnit.WEEK
    val title = if (isWeek) Formatting.rangeLabel(view.range) else Formatting.monthLabel(YearMonth.from(view.range.from))
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        PeriodArrows(title, if (isWeek) "上一周" else "上一个月", if (isWeek) "下一周" else "下一个月", actions)
        if (anchor != today) BackPill(if (isWeek) "回到本周" else "回到本月", actions.onBackToToday)
        AppCard(Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth()) {
            if (view.stats.due == 0) {
                Text(
                    "本期没有应做项",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("stats-no-due"),
                )
            } else {
                OverviewColumns(
                    rate = Formatting.rate(view.stats.due, view.stats.done),
                    totals = view.stats.totals.takeIf { it.isNotEmpty() }?.let(::TotalsLine),
                )
            }
        }
        if (isWeek) {
            // 周视图概览卡片下面的 AI 入口：配置了是“周复盘”（这一周应做是 0 时淡到四成，点了由视图模型说为什么不行），没配置是“配置 AI”
            Column(Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().padding(top = BlockGap)) {
                if (aiConfigured) {
                    PillButton(
                        "周复盘", { actions.onWeeklyReview(view.range.from) },
                        Modifier.fillMaxWidth().alpha(if (view.stats.due > 0) 1f else 0.4f).testTag("stats-week-review"), PillKind.SOLID,
                    )
                } else {
                    PillButton("配置 AI", actions.onConfigureAi, Modifier.fillMaxWidth().testTag("stats-configure-ai"), PillKind.SOLID)
                }
                if (aiNotice != null) {
                    Text(
                        aiNotice, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp).testTag("stats-ai-notice"),
                    )
                }
            }
        }
        if (view.stats.due > 0) {
            AppCard(
                Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().padding(top = BlockGap),
                contentPadding = PaddingValues(vertical = 6.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.listRowPaddingH), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    Caption("完成情况", Modifier.width(RateColumn))
                    Spacer(Modifier.width(ColumnGap))
                    Caption("本期累计", Modifier.width(TotalColumn))
                }
                for (plan in view.stats.plans) {
                    PlanStatRow(plan, actions.onOpenPlan)
                }
                if (view.stats.tasksDue > 0) {
                    ListRow(
                        title = "临时任务",
                        modifier = Modifier.testTag("stats-tasks"),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${view.stats.tasksDone}/${view.stats.tasksDue}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(RateColumn),
                                )
                                Spacer(Modifier.width(ColumnGap))
                                Spacer(Modifier.width(TotalColumn))
                            }
                        },
                    )
                }
            }
        }
        AppCard(Modifier.padding(horizontal = Dimens.pagePadding).fillMaxWidth().padding(top = BlockGap)) {
            SectionTitle(if (isWeek) "最近 8 周" else "最近 6 个月")
            Spacer(Modifier.height(8.dp))
            BarChart(
                view.trend.mapIndexed { i, p ->
                    Bar(Formatting.trendLabel(p, unit), StatsCalculator.completionRate(p.due, p.done), "stats-bar-$i")
                },
                Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 前后切换一行：两边是圆形按钮，中间是标题。用尖括号而不是返回箭头，免得读成“返回” */
@Composable
private fun PeriodArrows(title: String, previous: String, next: String, actions: StatsActions) {
    // 左右各留 8dp：圆按钮的触摸区有 48dp，这样两个圆和顶栏右边的圆按钮离屏幕边缘一样远
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, previous, actions.onPrevious, background = false)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).testTag("stats-title"),
        )
        RoundIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, next, actions.onNext, background = false)
    }
}

/** 离开当前时段后，回到今天、本周、本月的按钮：居中，上下各留一点空 */
@Composable
private fun BackPill(label: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PillButton(
            label,
            onBack,
            Modifier.padding(vertical = 4.dp).testTag("stats-back-to-today"),
            kind = PillKind.OUTLINE,
        )
    }
}

/** 概览里的几栏并排：小标签在上、值在下。完成率是大数（带 testTag stats-rate）；累计有才画 */
@Composable
private fun OverviewColumns(rate: String?, totals: String?) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
        if (rate != null) {
            Column(Modifier.weight(1f)) {
                Text("完成率", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(rate, style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.testTag("stats-rate"))
            }
        }
        if (totals != null) {
            Column(Modifier.weight(1f)) {
                Text("累计", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(totals, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
            }
        }
    }
}

/** 几种单位的累计量写在一行：“20 个 · 15 分钟” */
private fun TotalsLine(totals: List<UnitTotal>): String = totals.joinToString(" · ") { Formatting.value(it.value, it.unit) }

/** 分项列表的列标题 */
@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = modifier)
}

/** 分项列表里一个计划那一行：完成情况、本期累计两列右对齐，和上面的列标题对齐 */
@Composable
private fun PlanStatRow(plan: PlanStats, onOpenPlan: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    ListRow(
        title = plan.title,
        modifier = Modifier.fillMaxWidth().testTag("stats-plan-${plan.planId}"),
        onClick = { onOpenPlan(plan.planId) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Formatting.rate(plan.due, plan.done),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(RateColumn),
                )
                Spacer(Modifier.width(ColumnGap))
                Box(Modifier.width(TotalColumn)) {
                    plan.totalValue?.let { total ->
                        Text(
                            Formatting.value(total, plan.valueType.displayUnit(plan.unit)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        },
    )
}

/** 日视图里的一条：名称 | 状态 | 数值。状态按完成情况着色，数值靠右 */
@Composable
private fun StatsItemRow(item: DayItem, onOpenPlan: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val unit = item.valueType.displayUnit(item.unit)
    val value = when {
        item.value != null && item.targetValue != null -> Formatting.progress(item.value, item.targetValue, unit)
        item.value != null -> "已记 " + Formatting.value(item.value, unit)
        else -> ""
    }
    val (state, stateColour) = when (item.state) {
        ItemState.DONE -> "完成" to app.onTint
        ItemState.PARTIAL -> "部分完成" to app.onAttention
        ItemState.MISSED -> "未完成" to scheme.onSurfaceVariant
        null -> "" to scheme.onSurfaceVariant
    }
    ListRow(
        title = item.title,
        modifier = Modifier.fillMaxWidth().testTag("stats-item-${item.refId}"),
        onClick = if (item.kind == ItemKind.PLAN) ({ onOpenPlan(item.refId) }) else null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state, style = MaterialTheme.typography.bodyMedium, color = stateColour, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
                Spacer(Modifier.width(12.dp))
                Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 96.dp))
            }
        },
    )
}
