package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.usecase.plan.PlanRow
import com.dailyprogress.app.ui.components.EmptyState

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanListContent(state: PlanListUiState, actions: PlanListActions) {
    Scaffold(
        modifier = Modifier.testTag("page-plans"),
        topBar = {
            TopAppBar(
                title = { Text("计划") },
                actions = {
                    IconButton(onClick = actions.onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions.onNewPlan,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("新建") },
                modifier = Modifier.testTag("plan-new"),
            )
        },
    ) { padding ->
        val data = state.data
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (data != null) {
                if (data.active.isEmpty() && data.paused.isEmpty() && data.ended.isEmpty()) {
                    EmptyState("还没有计划。新建一个，从今天开始。", "新建计划", actions.onNewPlan)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (data.active.isNotEmpty()) {
                            item { SectionHeader("进行中") }
                            items(data.active, key = { "active-${it.id}" }) { row ->
                                PlanRowItem(row, dimmed = false, onClick = { actions.onOpenPlan(row.id) })
                            }
                        }
                        if (data.paused.isNotEmpty()) {
                            item { SectionHeader("已暂停") }
                            items(data.paused, key = { "paused-${it.id}" }) { row ->
                                PlanRowItem(row, dimmed = true, onClick = { actions.onOpenPlan(row.id) })
                            }
                        }
                        if (data.ended.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable(onClick = actions.onToggleEnded)
                                        .testTag("ended-header").padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("已结束 (${data.ended.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Icon(
                                        if (state.endedExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                    )
                                }
                            }
                            if (state.endedExpanded) {
                                items(data.ended, key = { "ended-${it.id}" }) { row ->
                                    PlanRowItem(row, dimmed = false, onClick = { actions.onOpenPlan(row.id) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PlanRowItem(row: PlanRow, dimmed: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .then(if (dimmed) Modifier.alpha(0.6f) else Modifier)
            .clickable(onClick = onClick)
            .testTag("plan-row-${row.id}")
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(row.title, style = MaterialTheme.typography.titleMedium)
        Text(row.scheduleSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(row.weekProgress, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (row.stage != null) {
            Text(row.stage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}
