package com.dailyprogress.app.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.stats.ItemKind
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.ui.components.CircleCheck
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.StageGoalCard
import com.dailyprogress.app.ui.components.ValueSheet
import java.time.LocalDate

data class TodayActions(
    val onPreviousDay: () -> Unit = {},
    val onNextDay: () -> Unit = {},
    val onGoToToday: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onAddTask: () -> Unit = {},
    val onNewPlan: () -> Unit = {},
    val onOpenGoal: (Long) -> Unit = {},         // 点阶段目标卡片：进阶段目标页
    val onItemClick: (TodayItem) -> Unit = {},
    val onEditTask: (TodayItem) -> Unit = {},          // 长按任务
    val onWeeklyClick: (WeeklyItem) -> Unit = {},
    val onSheetInput: (String) -> Unit = {},
    val onSheetSave: () -> Unit = {},
    val onSheetQuick: (Double) -> Unit = {},
    val onSheetFillTarget: () -> Unit = {},
    val onSheetClear: () -> Unit = {},
    val onSheetDismiss: () -> Unit = {},
    val onTaskTitleChange: (String) -> Unit = {},
    val onTaskDateChange: (LocalDate) -> Unit = {},
    val onTaskSave: () -> Unit = {},
    val onTaskDismiss: () -> Unit = {},
    val onDeleteTask: (TodayItem) -> Unit = {},
    val onUndoDelete: () -> Unit = {},
    val onClearUndo: () -> Unit = {},
)

@Composable
fun TodayScreen(viewModel: TodayViewModel, onOpenSettings: () -> Unit, onNewPlan: () -> Unit, onOpenGoal: (Long) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    TodayContent(
        state = state,
        actions = TodayActions(
            onPreviousDay = viewModel::previousDay,
            onNextDay = viewModel::nextDay,
            onGoToToday = viewModel::goToToday,
            onOpenSettings = onOpenSettings,
            onAddTask = viewModel::openAddTask,
            onNewPlan = onNewPlan,
            onOpenGoal = onOpenGoal,
            onItemClick = viewModel::onItemClick,
            onEditTask = viewModel::openEditTask,
            onWeeklyClick = viewModel::onWeeklyClick,
            onSheetInput = viewModel::onSheetInput,
            onSheetSave = viewModel::onSheetSave,
            onSheetQuick = viewModel::onSheetQuick,
            onSheetFillTarget = viewModel::onSheetFillTarget,
            onSheetClear = viewModel::onSheetClear,
            onSheetDismiss = viewModel::onSheetDismiss,
            onTaskTitleChange = viewModel::onTaskTitleChange,
            onTaskDateChange = viewModel::onTaskDateChange,
            onTaskSave = viewModel::onTaskSave,
            onTaskDismiss = viewModel::dismissTaskForm,
            onDeleteTask = viewModel::deleteTask,
            onUndoDelete = viewModel::undoDelete,
            onClearUndo = viewModel::clearUndo,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayContent(state: TodayUiState, actions: TodayActions) {
    Scaffold(
        modifier = Modifier.testTag("page-today"),
        topBar = {
            TopAppBar(
                title = {
                    // “‹ 日期 ›”贴成一组、放在正中；标题最宽到两侧箭头以外，窄屏上字号逐步缩小，放不下才省略
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val titleMaxWidth = maxWidth - 96.dp          // 两侧箭头各 48dp
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = actions.onPreviousDay) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "前一天")
                            }
                            val titleStyle = MaterialTheme.typography.titleLarge
                            BasicText(
                                text = state.dayTitle,
                                style = titleStyle.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                                autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = titleStyle.fontSize),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = titleMaxWidth),
                            )
                            IconButton(onClick = actions.onNextDay) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "后一天")
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = actions.onAddTask) { Icon(Icons.Filled.Add, contentDescription = "添加临时任务") }
                    IconButton(onClick = actions.onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "设置") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).testTag("today-body")) {
            if (!state.isToday) {
                TextButton(onClick = actions.onGoToToday, modifier = Modifier.testTag("back-to-today")) { Text("回到今天") }
            }
            if (state.isToday && state.stageGoals.isNotEmpty()) StageGoalRow(state.stageGoals, actions.onOpenGoal)
            val empty = state.items.isEmpty() && state.weeklyGoals.isEmpty()
            if (empty) {
                EmptyState("这一天没有要做的事。", "新建计划", actions.onNewPlan, Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f).testTag("today-list")) {
                    if (state.summary.isNotEmpty()) {
                        item { Text(state.summary, modifier = Modifier.testTag("today-summary").padding(horizontal = 16.dp, vertical = 8.dp)) }
                    }
                    items(state.items, key = { "item-${it.kind.name.lowercase()}-${it.refId}" }) { item ->
                        TodayItemRow(
                            item = item,
                            enabled = !state.isFuture,
                            onClick = actions.onItemClick,
                            onEdit = actions.onEditTask,
                            onDelete = actions.onDeleteTask,
                        )
                    }
                    if (state.weeklyGoals.isNotEmpty()) {
                        item { Text("本周目标", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                        items(state.weeklyGoals, key = { "weekly-${it.planId}" }) { goal ->
                            WeeklyGoalRow(goal, enabled = !state.isFuture, onClick = actions.onWeeklyClick)
                        }
                    }
                }
            }
            if (state.undoTask != null) {
                UndoBar(state.undoTask, onUndo = actions.onUndoDelete, onClose = actions.onClearUndo)
            }
        }
    }
    if (state.sheet != null) {
        ValueSheet(
            state = state.sheet,
            onInput = actions.onSheetInput,
            onSave = actions.onSheetSave,
            onQuick = actions.onSheetQuick,
            onFillTarget = actions.onSheetFillTarget,
            onClear = actions.onSheetClear,
            onDismiss = actions.onSheetDismiss,
        )
    }
    if (state.taskForm != null) {
        TaskDialog(
            state = state.taskForm,
            onTitleChange = actions.onTaskTitleChange,
            onDateChange = actions.onTaskDateChange,
            onSave = actions.onTaskSave,
            onDismiss = actions.onTaskDismiss,
        )
    }
}

/** “阶段目标”和一排横向滑动的目标卡片。放在清单外面，清单滚动时它不动 */
@Composable
private fun StageGoalRow(goals: List<StageGoal>, onOpenGoal: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().testTag("stage-goal-row")) {
        Text("阶段目标", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 只有一张时占满宽度（左右各留 16dp）；多张时每张窄 56dp，下一张露出一角
            val cardWidth = maxWidth - 32.dp - if (goals.size > 1) 56.dp else 0.dp
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(goals, key = { it.planId }) { goal -> StageGoalCard(goal, Modifier.width(cardWidth), onClick = { onOpenGoal(goal.planId) }) }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    enabled: Boolean,
    onClick: (TodayItem) -> Unit,
    onEdit: (TodayItem) -> Unit,
    onDelete: (TodayItem) -> Unit,
) {
    // 临时任务可以长按编辑、删除（PRD 4.4）；计划只在今日页记录，详情从计划页或统计页进
    val isTask = item.kind == ItemKind.TASK
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier.fillMaxWidth()
                .combinedClickable(
                    enabled = enabled,
                    onClick = { onClick(item) },
                    onLongClick = if (isTask) ({ menuOpen = true }) else null,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleCheck(
                state = item.state,
                enabled = enabled,
                onClick = { onClick(item) },
                modifier = Modifier.testTag("check-${item.kind.name.lowercase()}-${item.refId}"),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (item.state == ItemState.DONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                if (item.subtitle.isNotEmpty()) {
                    Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (isTask) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("编辑") },
                    onClick = {
                        menuOpen = false
                        onEdit(item)
                    },
                    modifier = Modifier.testTag("task-menu-edit"),
                )
                DropdownMenuItem(
                    text = { Text("删除") },
                    onClick = {
                        menuOpen = false
                        onDelete(item)
                    },
                    modifier = Modifier.testTag("task-menu-delete"),
                )
            }
        }
    }
}

@Composable
private fun WeeklyGoalRow(goal: WeeklyItem, enabled: Boolean, onClick: (WeeklyItem) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { onClick(goal) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleCheck(
            state = goal.state,
            enabled = enabled,
            onClick = { onClick(goal) },
            modifier = Modifier.testTag("check-weekly-${goal.planId}"),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(goal.title, style = MaterialTheme.typography.bodyLarge)
            Text(goal.progressText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (goal.todayText != null) {
                Text(goal.todayText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun UndoBar(task: Task, onUndo: () -> Unit, onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("undo-bar").padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("已删除“${task.title}”", modifier = Modifier.weight(1f))
        TextButton(onClick = onUndo, modifier = Modifier.testTag("undo-button")) { Text("撤销") }
        TextButton(onClick = onClose) { Text("关闭") }
    }
}
