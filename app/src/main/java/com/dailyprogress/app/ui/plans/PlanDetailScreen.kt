package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.stats.TrendUnit
import com.dailyprogress.app.domain.usecase.plan.PlanDetailData
import com.dailyprogress.app.ui.components.Bar
import com.dailyprogress.app.ui.components.BarChart
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.HistoryHeatmap
import com.dailyprogress.app.ui.components.StageGoalCard
import com.dailyprogress.app.ui.components.ValueSheet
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailContent(state: PlanDetailUiState, actions: PlanDetailActions) {
    Scaffold(
        modifier = Modifier.testTag("page-plan-detail"),
        topBar = {
            TopAppBar(
                title = { Text(state.data?.plan?.title ?: "计划详情") },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        val data = state.data
        Column(Modifier.padding(padding).fillMaxWidth()) {
            if (data == null) {
                if (state.loaded) {
                    Text("计划不存在", modifier = Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 有阶段目标时卡片放在最上面，先看离截止日期还有多远
                    data.stage?.let { StageGoalCard(it, heading = "阶段目标", onClick = actions.onOpenGoal) }
                    Text(data.scheduleSummary)
                    Text(data.targetSummary)
                    Text(data.weekProgress)

                    Text("最近三个月的记录", style = MaterialTheme.typography.titleSmall)
                    HistoryHeatmap(data.cells, onCellClick = actions.onDayClick)

                    Text("最近 12 周", style = MaterialTheme.typography.titleSmall)
                    BarChart(
                        data.trend.mapIndexed { i, p ->
                            Bar(Formatting.trendLabel(p, TrendUnit.WEEK), StatsCalculator.completionRate(p.due, p.done), "trend-bar-$i")
                        },
                    )

                    Text("累计完成 ${data.totalDone} 次")
                    data.totalValue?.let { value ->
                        // displayUnit 对时长给出“分钟”，Formatting.value 会把它写成“1 小时 30 分钟”
                        val unit = data.plan.config.valueType.displayUnit(data.plan.config.unit)
                        Text("累计 " + Formatting.value(value, unit))
                    }

                    if (state.message != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                state.message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f).testTag("detail-message"),
                            )
                            TextButton(onClick = actions.onMessageShown) { Text("知道了") }
                        }
                    }

                    // 操作排成一行、等宽；已结束的计划只剩编辑和删除
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionButton("编辑", "detail-edit", actions.onEdit, Modifier.weight(1f))
                        when (data.status) {
                            PlanStatus.ACTIVE -> {
                                ActionButton("暂停", "detail-pause", actions.onPause, Modifier.weight(1f))
                                ActionButton("结束", "detail-end", actions.onEnd, Modifier.weight(1f))
                            }
                            PlanStatus.PAUSED -> {
                                ActionButton("恢复", "detail-resume", actions.onResume, Modifier.weight(1f))
                                ActionButton("结束", "detail-end", actions.onEnd, Modifier.weight(1f))
                            }
                            PlanStatus.ENDED -> Unit
                        }
                        ActionButton("删除", "detail-delete", actions.onDelete, Modifier.weight(1f))
                    }
                }
            }
        }
    }
    state.confirm?.let { confirm ->
        ConfirmDialog(confirm.title, confirm.text, confirm.confirmLabel, actions.onConfirm, actions.onDismissConfirm)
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

@Composable
private fun ActionButton(label: String, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.testTag(tag)) { Text(label, maxLines = 1) }
}
