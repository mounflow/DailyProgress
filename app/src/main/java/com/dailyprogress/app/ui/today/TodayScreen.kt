package com.dailyprogress.app.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.stats.ItemKind
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.stats.StageGoal
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppIcons
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.ProgressRing
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.RowTone
import com.dailyprogress.app.ui.components.RowValue
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.components.StackedValue
import com.dailyprogress.app.ui.components.StageGoalCard
import com.dailyprogress.app.ui.components.ValueSheet
import com.dailyprogress.app.ui.theme.Dimens
import java.time.LocalDate
import kotlin.math.roundToInt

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
    val onDailyReview: () -> Unit = {},        // 今日复盘：这一天应做是 0 时只是写一行提示，不去复盘
    val onAskCoach: () -> Unit = {},
    val onConfigureAi: () -> Unit = {},
)

@Composable
fun TodayScreen(
    viewModel: TodayViewModel,
    onOpenSettings: () -> Unit,
    onNewPlan: () -> Unit,
    onOpenGoal: (Long) -> Unit,
    onDailyReview: (LocalDate) -> Unit,
    onAskCoach: () -> Unit,
    onConfigureAi: () -> Unit,
) {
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
            onDailyReview = { viewModel.reviewToday()?.let(onDailyReview) },
            onAskCoach = onAskCoach,
            onConfigureAi = onConfigureAi,
        ),
    )
}

@Composable
fun TodayContent(state: TodayUiState, actions: TodayActions) {
    Scaffold(
        modifier = Modifier.testTag("page-today"),
        topBar = { TodayTopBar(state, actions) },
    ) { padding ->
        // 屏幕矮的时候（横屏，或可用高度不到 480dp）阶段目标卡片并进清单，跟着一起滚动，保证没有内容被底部标签栏挡住
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).testTag("today-body")) {
            val viewport = maxHeight
            val goalsScroll = viewport < 480.dp
            val goals = state.isToday && state.stageGoals.isNotEmpty()
            Column(Modifier.fillMaxSize()) {
                if (goals && !goalsScroll) StageGoalRow(state.stageGoals, actions.onOpenGoal, pagePadding = Dimens.pagePadding)
                TodayList(state, actions, withGoals = goals && goalsScroll, viewport = viewport, modifier = Modifier.weight(1f))
                if (state.undoTask != null) {
                    UndoBar(state.undoTask, onUndo = actions.onUndoDelete, onClose = actions.onClearUndo)
                }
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

/** 顶栏：左边两行（“今天”大字，下面“‹ 12月19日 周六 ›”），右边加号和设置两个圆按钮 */
@Composable
private fun TodayTopBar(state: TodayUiState, actions: TodayActions) {
    val (main, sub) = splitDayTitle(state.dayTitle)
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(Dimens.topBarHeight).padding(start = Dimens.pagePadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(main, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) {
                Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    // 后一天箭头的触摸区向右伸出 12dp；圆按钮的触摸区向左伸出 5dp，中间留 16dp，两个触摸区不重叠
                    DayArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前一天", actions.onPreviousDay)
                    Text(
                        sub,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W600),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    DayArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, "后一天", actions.onNextDay)
                    Spacer(Modifier.width(16.dp))
                }
            }
        }
        RoundIconButton(Icons.Filled.Add, "添加临时任务", actions.onAddTask)
        RoundIconButton(Icons.Filled.Settings, "设置", actions.onOpenSettings)
    }
}

/**
 * 日期前后的箭头：看上去是 24dp 里的一个 16dp 图标，离日期 4dp；触摸区 48dp 居中在图标上，向四周伸出去
 * （所以顶栏和它的祖先都不裁剪）。
 */
@Composable
private fun DayArrow(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, description, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

/** 清单那一块，整块能滚动：回到今天的胶囊、（矮屏时的）阶段目标卡片、空状态，或者当日清单卡片加本周目标 */
@Composable
private fun TodayList(state: TodayUiState, actions: TodayActions, withGoals: Boolean, viewport: Dp, modifier: Modifier = Modifier) {
    Column(
        modifier.verticalScroll(rememberScrollState()).testTag("today-list")
            .padding(horizontal = Dimens.pagePadding, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
    ) {
        if (!state.isToday) {
            PillButton("回到今天", actions.onGoToToday, Modifier.align(Alignment.End).testTag("back-to-today"))
        }
        if (withGoals) StageGoalRow(state.stageGoals, actions.onOpenGoal, pagePadding = 0.dp)
        if (state.items.isEmpty() && state.weeklyGoals.isEmpty()) {
            // 至少占满这一屏剩下的高度，说明和按钮才落在正中；看今天时底部给 AI 入口留出位置（卡片约 56dp 加 10dp 间隔），
            // 不然空状态顶满一屏，卡片落在屏幕外面
            val taken = 12.dp + if (state.isToday) 0.dp else Dimens.pillHeight + Dimens.cardGap
            val aiSpace = if (state.isToday) with(LocalDensity.current) { 66.sp.toDp() } else 0.dp   // 跟着字体大小走
            EmptyState("这一天没有要做的事。", "新建计划", actions.onNewPlan, Modifier.fillMaxWidth().heightIn(min = viewport - taken - aiSpace))
        } else {
            if (state.items.isNotEmpty()) DayListCard(state, actions)
            if (state.weeklyGoals.isNotEmpty()) {
                SectionTitle("本周目标")
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(4.dp)) {
                    state.weeklyGoals.forEachIndexed { index, goal ->
                        if (index > 0) Spacer(Modifier.height(3.dp))
                        WeeklyGoalRow(goal, state.isFuture, actions.onWeeklyClick)
                    }
                }
            }
        }
        if (state.isToday) TodayAi(state, actions)
    }
}

/** 今日页的 AI 入口（只在看今天时）：配置了 AI 是一排两张卡片“今日复盘”“问教练”，没配置是一张“配置 AI”；应做是 0 时复盘那张淡到四成 */
@Composable
private fun TodayAi(state: TodayUiState, actions: TodayActions) {
    Column {
        // 两张卡片一样宽、一样高：高度取两张里高的那张，文字只占一行
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Dimens.cardGap)) {
            if (state.aiConfigured) {
                AiEntryCard(
                    "今日复盘", "基于今天的完成情况", AppIcons.Sparkle, "today-review",
                    onClick = actions.onDailyReview, dimmed = state.due == 0, modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                AiEntryCard(
                    "问教练", "能查数据，随时提问", AppIcons.Chat, "today-coach",
                    onClick = actions.onAskCoach, modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            } else {
                AiEntryCard(
                    "配置 AI", "还没有配置 AI 服务", AppIcons.Sparkle, "today-configure-ai",
                    onClick = actions.onConfigureAi, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        state.aiNotice?.let {
            Text(
                it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp).testTag("today-ai-notice"),
            )
        }
    }
}

/** 一张 AI 入口卡片：左边图标，右边两行字。dimmed 时整张淡到四成（照样能点，点了由视图模型说为什么不行） */
@Composable
private fun AiEntryCard(title: String, subtitle: String, icon: ImageVector, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier, dimmed: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    AppCard(
        modifier.alpha(if (dimmed) 0.4f else 1f).clip(RoundedCornerShape(Dimens.cardRadius)).clickable(onClick = onClick).testTag(tag),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 当日清单的卡片：表头（“1/2 已完成”加进度环），下面一条一行 */
@Composable
private fun DayListCard(state: TodayUiState, actions: TodayActions) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(4.dp)) {
        if (state.summary.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.summary, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).testTag("today-summary"))
                if (state.due > 0) {
                    Spacer(Modifier.width(10.dp))
                    ProgressRing(percent = (state.done * 100.0 / state.due).roundToInt(), modifier = Modifier.testTag("today-ring"))
                }
            }
        }
        state.items.forEachIndexed { index, item ->
            if (index > 0) Spacer(Modifier.height(3.dp))
            val tone = when {
                item.state == ItemState.DONE -> RowTone.DONE              // 打勾并弱化（PRD 4.2）
                state.isToday -> RowTone.ATTENTION                         // 今天还没做完的，暖色底提醒
                else -> RowTone.NORMAL
            }
            // 临时任务可以长按编辑、删除（PRD 4.4）；计划只在今日页记录，详情从计划页或统计页进
            val isTask = item.kind == ItemKind.TASK
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                val key = "${item.kind.name.lowercase()}-${item.refId}"
                ListRow(
                    title = item.title,
                    modifier = Modifier.fillMaxWidth().testTag("item-$key"),
                    state = item.state,
                    circle = true,
                    tone = tone,
                    enabled = !state.isFuture,
                    onCircleClick = { actions.onItemClick(item) },
                    onClick = { actions.onItemClick(item) },
                    onLongClick = if (isTask) ({ menuOpen = true }) else null,
                    circleTag = "check-$key",
                    trailing = if (item.subtitle.isNotEmpty()) ({ RowValue(item.subtitle, warm = tone == RowTone.ATTENTION) }) else null,
                )
                if (isTask) {
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("编辑") },
                            onClick = {
                                menuOpen = false
                                actions.onEditTask(item)
                            },
                            modifier = Modifier.testTag("task-menu-edit"),
                        )
                        DropdownMenuItem(
                            text = { Text("删除") },
                            onClick = {
                                menuOpen = false
                                actions.onDeleteTask(item)
                            },
                            modifier = Modifier.testTag("task-menu-delete"),
                        )
                    }
                }
            }
        }
    }
}

/** 本周目标的一行：名字下面是今天记了多少，右边上下两行“本周 / 2/3” */
@Composable
private fun WeeklyGoalRow(goal: WeeklyItem, isFuture: Boolean, onClick: (WeeklyItem) -> Unit) {
    val achieved = goal.quota > 0 && goal.doneThisWeek >= goal.quota
    ListRow(
        title = goal.title,
        modifier = Modifier.fillMaxWidth().testTag("item-weekly-${goal.planId}"),
        state = goal.state,
        circle = true,
        subtitle = goal.todayText,
        subtitleAccent = true,
        enabled = !isFuture,
        onClick = { onClick(goal) },
        onCircleClick = { onClick(goal) },
        circleTag = "check-weekly-${goal.planId}",
        trailing = { StackedValue(if (achieved) "本周 · 已达成" else "本周", "${goal.doneThisWeek}/${goal.quota}", accent = achieved) },
    )
}

/** 一排横向滑动的阶段目标卡片。[pagePadding] 是卡片离页面两边的距离（固定在顶上时 16dp；在清单里时清单已经留了白，传 0） */
@Composable
private fun StageGoalRow(goals: List<StageGoal>, onOpenGoal: (Long) -> Unit, pagePadding: Dp) {
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("stage-goal-row")) {
        // 只有一张时占满宽度；多张时每张窄 56dp，下一张露出一角
        val cardWidth = maxWidth - pagePadding * 2 - if (goals.size > 1) 56.dp else 0.dp
        LazyRow(contentPadding = PaddingValues(horizontal = pagePadding, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(goals, key = { it.planId }) { goal -> StageGoalCard(goal, Modifier.width(cardWidth), onClick = { onOpenGoal(goal.planId) }) }
        }
    }
}

/** 撤销条：深色圆角条，在清单下面自己占一行 */
@Composable
private fun UndoBar(task: Task, onUndo: () -> Unit, onClose: () -> Unit) {
    Surface(
        modifier = Modifier.padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = 8.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.testTag("undo-bar").padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("已删除“${task.title}”", color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = onUndo, modifier = Modifier.testTag("undo-button"), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)) { Text("撤销") }
            TextButton(onClick = onClose, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inverseOnSurface)) { Text("关闭") }
        }
    }
}
