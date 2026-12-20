package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.ui.components.MonthGrid
import com.dailyprogress.app.ui.components.StageGoalCard

data class StageGoalActions(val onBack: () -> Unit = {})

@Composable
fun StageGoalScreen(viewModel: StageGoalViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    StageGoalContent(state, StageGoalActions(onBack = onBack))
}

/**
 * 阶段目标页：从阶段目标卡片点进来，看整个目标期每一天的格子。只看不记——
 * 改记录在今日页和计划详情页，编辑、暂停这些在计划详情页。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageGoalContent(state: StageGoalUiState, actions: StageGoalActions) {
    Scaffold(
        modifier = Modifier.testTag("page-stage-goal"),
        topBar = {
            TopAppBar(
                title = { Text(state.data?.title ?: "阶段目标") },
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
                val goal = data.goal
                if (goal == null) {
                    // 打开着的时候计划被改掉了
                    Text("这个计划没有阶段目标", modifier = Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
                } else {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        StageGoalCard(goal, heading = "阶段目标")
                        Spacer(Modifier.height(16.dp))
                        Text("整个目标期的记录", style = MaterialTheme.typography.titleSmall)
                        Text(Formatting.goalRange(goal), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        MonthGrid(data.months, data.today, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
