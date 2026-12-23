package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dailyprogress.app.ui.components.AppTopBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.plan.PlanDetailData
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.Bar
import com.dailyprogress.app.ui.components.BarChart
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.HistoryHeatmap
import com.dailyprogress.app.ui.components.StampLegend
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.StageGoalCard
import com.dailyprogress.app.ui.components.StatTile
import com.dailyprogress.app.ui.components.ValueSheet
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate

data class PlanDetailActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onEnd: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onOpenGoal: () -> Unit = {},          // 点阶段目标卡片：进阶段目标页
    val onConfirm: () -> Unit = {},
    val onDismissConfirm: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onDayClick: (LocalDate) -> Unit = {},
    val onSheetInput: (String) -> Unit = {},
    val onSheetSave: () -> Unit = {},
    val onSheetQuick: (Double) -> Unit = {},
    val onSheetFillTarget: () -> Unit = {},
    val onSheetClear: () -> Unit = {},
    val onSheetDismiss: () -> Unit = {},
)

@Composable
fun PlanDetailScreen(
    viewModel: PlanDetailViewModel,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    onOpenGoal: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    LaunchedEffect(state.deleted) {
        if (state.deleted) onDeleted()
    }
    PlanDetailContent(
        state = state,
        actions = PlanDetailActions(
            onBack = onBack,
            onEdit = onEdit,
            onPause = viewModel::requestPause,
            onResume = viewModel::resume,
            onEnd = viewModel::requestEnd,
            onDelete = viewModel::requestDelete,
            onOpenGoal = onOpenGoal,
            onConfirm = viewModel::confirm,
            onDismissConfirm = viewModel::dismissConfirm,
            onMessageShown = viewModel::messageShown,
            onDayClick = viewModel::openDay,
            onSheetInput = viewModel::onSheetInput,
            onSheetSave = viewModel::onSheetSave,
            onSheetQuick = viewModel::onSheetQuick,
            onSheetFillTarget = viewModel::onSheetFillTarget,
            onSheetClear = viewModel::onSheetClear,
            onSheetDismiss = viewModel::onSheetDismiss,
        ),
    )
}

/** 计划详情：从上到下是阶段目标卡片、信息卡片、最近三个月的记录、最近 12 周、累计、失败提示、操作 */
@Composable
fun PlanDetailContent(state: PlanDetailUiState, actions: PlanDetailActions) {
    Scaffold(
        modifier = Modifier.testTag("page-plan-detail"),
        topBar = { AppTopBar(state.data?.plan?.title ?: "计划详情", onBack = actions.onBack) },
    ) { padding ->
        val data = state.data
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (state.loaded) {
                    Text("计划不存在", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Column(
                Modifier.padding(padding).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
                verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
            ) {
                // 有阶段目标时卡片放在最上面，先看离截止日期还有多远
                data.stage?.let { StageGoalCard(it, heading = null, onClick = actions.onOpenGoal) }

                AppCard(Modifier.fillMaxWidth().testTag("detail-info"), contentPadding = PaddingValues(horizontal = Dimens.cardPadding, vertical = 4.dp)) {
                    InfoRow("排期", data.scheduleSummary)
                    HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                    InfoRow("记录方式", data.targetSummary)
                    HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                    // “本周 已记 1/6”不拆，单独一行，靠右
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.End) {
                        Text(data.weekProgress, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W700), color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                AppCard(Modifier.fillMaxWidth().testTag("detail-history")) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("最近三个月的记录", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.weight(1f))
                        StampLegend(compact = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    HistoryHeatmap(data.cells, actions.onDayClick, Modifier.fillMaxWidth(), today = state.today)
                }

                AppCard(Modifier.fillMaxWidth().testTag("detail-trend")) {
                    Text("最近 12 周", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    BarChart(
                        data.trend.mapIndexed { i, p ->
                            Bar(Formatting.trendLabel(p, TrendUnit.WEEK), StatsCalculator.completionRate(p.due, p.done), "trend-bar-$i")
                        },
                    )
                }

                // 两张小卡片一样高：累计折成两行时，“累计完成”那张跟着变高
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
                    StatTile("累计完成", "${data.totalDone} 次", Modifier.weight(1f).fillMaxHeight().testTag("detail-total-done"))
                    data.totalValue?.let { value ->
                        // displayUnit 对时长给出“分钟”，Formatting.value 会把它写成“1 小时 30 分钟”
                        val unit = data.plan.config.valueType.displayUnit(data.plan.config.unit)
                        StatTile("累计", Formatting.value(value, unit), Modifier.weight(1f).fillMaxHeight().testTag("detail-total-value"))
                    }
                }

                state.message?.let { message ->
                    // 一次性的失败提示：红字浅红底的圆角条，右边“知道了”
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.listRowRadius))
                            .background(MaterialTheme.appColors.notice)
                            .testTag("detail-notice").padding(start = Dimens.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f).testTag("detail-message"))
                        TextButton(onClick = actions.onMessageShown) { Text("知道了") }
                    }
                }

                DetailActions(data.status, actions)
            }
        }
    }
    state.confirm?.let { confirm ->
        ConfirmDialog(confirm.title, confirm.text, confirm.confirmLabel, actions.onConfirm, actions.onDismissConfirm, destructive = confirm.kind == ConfirmKind.DELETE)
    }
    state.sheet?.let { sheet ->
        ValueSheet(
            state = sheet,
            onInput = actions.onSheetInput,
            onSave = actions.onSheetSave,
            onQuick = actions.onSheetQuick,
            onFillTarget = actions.onSheetFillTarget,
            onClear = actions.onSheetClear,
            onDismiss = actions.onSheetDismiss,
        )
    }
}

/** 信息卡片里的一行：左边小标签，右边内容，两行文字的基线对齐（竖直居中） */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 64.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}

/** 一个操作按钮：字、点了做什么、哪种样子 */
private class DetailAction(val label: String, val tag: String, val kind: PillKind, val onClick: () -> Unit)

/** 操作按钮：一行放得下四个就一行，屏幕窄或字体大时排成两行，不把字挤掉。已结束的计划只剩编辑和删除 */
@Composable
private fun DetailActions(status: PlanStatus, actions: PlanDetailActions) {
    val list = mutableListOf(DetailAction("编辑", "detail-edit", PillKind.SOLID, actions.onEdit))
    when (status) {
        PlanStatus.ACTIVE -> {
            list += DetailAction("暂停", "detail-pause", PillKind.OUTLINE, actions.onPause)
            list += DetailAction("结束", "detail-end", PillKind.OUTLINE, actions.onEnd)
        }
        PlanStatus.PAUSED -> {
            list += DetailAction("恢复", "detail-resume", PillKind.OUTLINE, actions.onResume)
            list += DetailAction("结束", "detail-end", PillKind.OUTLINE, actions.onEnd)
        }
        PlanStatus.ENDED -> Unit
    }
    list += DetailAction("删除", "detail-delete", PillKind.DANGER, actions.onDelete)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val columns = if (maxWidth >= 76.dp * fontScale * 4) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { PillButton(it.label, it.onClick, Modifier.weight(1f).testTag(it.tag), it.kind) }
                }
            }
        }
    }
}
