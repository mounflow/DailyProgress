package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.usecase.plan.PlanRow
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.theme.Dimens

data class PlanListActions(
    val onNewPlan: () -> Unit = {},
    val onOpenPlan: (Long) -> Unit = {},
    val onToggleEnded: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
fun PlanListScreen(
    viewModel: PlanListViewModel,
    onOpenPlan: (Long) -> Unit,
    onNewPlan: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    PlanListContent(
        state = state,
        actions = PlanListActions(
            onNewPlan = onNewPlan,
            onOpenPlan = onOpenPlan,
            onToggleEnded = viewModel::toggleEnded,
            onOpenSettings = onOpenSettings,
        ),
    )
}

/** 计划列表：每一组是一行小标题加一张卡片，计划在卡片里一条一行；右下角一个绿色胶囊“新建” */
@Composable
fun PlanListContent(state: PlanListUiState, actions: PlanListActions) {
    Scaffold(
        modifier = Modifier.testTag("page-plans"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "计划",
                actions = { RoundIconButton(Icons.Filled.Settings, "设置", actions.onOpenSettings) },
            )
        },
        floatingActionButton = { NewPlanFab(actions.onNewPlan) },
    ) { padding ->
        val data = state.data
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (data != null) {
                if (data.active.isEmpty() && data.paused.isEmpty() && data.ended.isEmpty()) {
                    EmptyState("还没有计划。新建一个，从今天开始。", "新建计划", actions.onNewPlan)
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().testTag("plan-list"),
                        contentPadding = PaddingValues(start = Dimens.pagePadding, end = Dimens.pagePadding, top = 6.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
                    ) {
                        planGroup("active", "进行中", data.active, dimmed = false, onOpen = actions.onOpenPlan)
                        planGroup("paused", "已暂停", data.paused, dimmed = true, onOpen = actions.onOpenPlan)
                        if (data.ended.isNotEmpty()) {
                            item(key = "header-ended") {
                                // 已结束的那组可以收起来、展开，所以这一行能点
                                GroupHeader("已结束 (${data.ended.size})", expanded = state.endedExpanded, onToggle = actions.onToggleEnded)
                            }
                            if (state.endedExpanded) {
                                item(key = "card-ended") { PlanCard("ended", data.ended, dimmed = false, onOpen = actions.onOpenPlan) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一组计划：小标题，下面一张卡片 */
private fun LazyListScope.planGroup(key: String, title: String, rows: List<PlanRow>, dimmed: Boolean, onOpen: (Long) -> Unit) {
    if (rows.isEmpty()) return
    item(key = "header-$key") { SectionTitle(title, Modifier.padding(top = 2.dp)) }
    item(key = "card-$key") { PlanCard(key, rows, dimmed, onOpen) }
}

/** 能展开、收起的那一组的小标题：右边一个箭头；整行 48dp 高，好点 */
@Composable
private fun GroupHeader(title: String, expanded: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().minimumInteractiveComponentSize().clickable(onClick = onToggle).testTag("ended-header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionTitle(title, Modifier.weight(1f))
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) "收起已结束的计划" else "展开已结束的计划",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlanCard(key: String, rows: List<PlanRow>, dimmed: Boolean, onOpen: (Long) -> Unit) {
    AppCard(Modifier.fillMaxWidth().testTag("plan-card-$key"), contentPadding = PaddingValues(6.dp)) {
        rows.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(3.dp))
            PlanRowItem(row, dimmed, onOpen)
        }
    }
}

/** 一个计划一行：名字，下面是排期和（有阶段目标时的）浅绿小标签；右边是本周进度和一个箭头 */
@Composable
private fun PlanRowItem(row: PlanRow, dimmed: Boolean, onClick: (Long) -> Unit) {
    ListRow(
        title = row.title,
        modifier = Modifier.fillMaxWidth().alpha(if (dimmed) 0.6f else 1f).testTag("plan-row-${row.id}"),
        subtitle = row.scheduleSummary,
        subtitleTag = row.stage,
        onClick = { onClick(row.id) },
        trailing = { WeekProgress(row.weekProgress) },
    )
}

@Composable
private fun WeekProgress(text: String) {
    Column(horizontalAlignment = Alignment.End) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.height(16.dp))
    }
}

/** 右下角的“＋ 新建” */
@Composable
private fun NewPlanFab(onClick: () -> Unit) {
    Row(
        Modifier.shadow(6.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick).testTag("plan-new").height(56.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
        Spacer(Modifier.width(8.dp))
        Text("新建", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
    }
}
