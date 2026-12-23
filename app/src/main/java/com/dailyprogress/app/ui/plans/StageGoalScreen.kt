package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.MonthGrid
import com.dailyprogress.app.ui.components.StampLegend
import com.dailyprogress.app.ui.components.StageGoalCard
import com.dailyprogress.app.ui.theme.Dimens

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
@Composable
fun StageGoalContent(state: StageGoalUiState, actions: StageGoalActions) {
    Scaffold(
        modifier = Modifier.testTag("page-stage-goal"),
        topBar = { AppTopBar(state.data?.title ?: "阶段目标", onBack = actions.onBack) },
    ) { padding ->
        val data = state.data
        val scheme = MaterialTheme.colorScheme
        if (data == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (state.loaded) Text("计划不存在", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        } else {
            val goal = data.goal
            if (goal == null) {
                // 打开着的时候计划被改掉了
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text("这个计划没有阶段目标", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            } else {
                Column(
                    Modifier.padding(padding).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
                    verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
                ) {
                    // 这里的卡片不带着箭头：已经在目标页里了
                    StageGoalCard(goal, heading = null)
                    // 上下各留 12dp（别的卡片是 14dp）：一年的格子墙要在这台手机上一屏放得下
                    AppCard(Modifier.fillMaxWidth().testTag("goal-card"), contentPadding = PaddingValues(horizontal = Dimens.cardPadding, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text("整个目标期的记录", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                            Spacer(Modifier.weight(1f))
                            StampLegend(compact = true)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(Formatting.goalRange(goal), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        MonthGrid(data.months, data.today, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
