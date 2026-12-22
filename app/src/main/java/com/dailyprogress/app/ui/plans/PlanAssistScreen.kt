package com.dailyprogress.app.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.displayUnit
import com.dailyprogress.app.domain.usecase.ai.PlanAdvice
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.TextAction
import com.dailyprogress.app.ui.theme.Dimens

data class PlanAssistActions(
    val onBack: () -> Unit = {},
    val onConfigureAi: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onDescriptionChange: (String) -> Unit = {},
    val onGenerate: () -> Unit = {},
    val onUse: () -> Unit = {},
)

@Composable
fun PlanAssistScreen(
    viewModel: PlanAssistViewModel,
    onBack: () -> Unit,
    onUsed: () -> Unit,
    onConfigureAi: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.used) { if (state.used) onUsed() }
    PlanAssistContent(
        state,
        PlanAssistActions(
            onBack = onBack,
            onConfigureAi = onConfigureAi,
            onOpenSettings = onOpenSettings,
            onDescriptionChange = viewModel::onDescriptionChange,
            onGenerate = viewModel::generate,
            onUse = viewModel::use,
        ),
    )
}

/**
 * AI 帮我制定（设计 4.11）：上面一张卡片“描述你的目标”（示例、输入框、圆形发送键；没配置 AI 时输入框不能点，下面一个“配置 AI”）；
 * 有了建议是第二张卡片“计划建议”（名称、排期、记录方式、截止日期、阶段总量、理由），下面“重新生成”“使用这个计划”；
 * 正在生成有一行小字；出错一行红字（要改设置的旁边有“去设置”）；最下面一句提醒。
 */
@Composable
fun PlanAssistContent(state: PlanAssistUiState, actions: PlanAssistActions) {
    val scheme = MaterialTheme.colorScheme
    val canSend = state.aiConfigured && !state.generating && state.description.isNotBlank()
    Scaffold(
        modifier = Modifier.testTag("page-plan-assist"),
        containerColor = scheme.background,
        topBar = { AppTopBar("AI 帮我制定", onBack = actions.onBack) },
    ) { padding ->
        Column(
            Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Text("描述你的目标", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text("一年内做完 10000 个俯卧撑。平时晚上有空，周末不太想动。", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FormTextField(
                        state.description, actions.onDescriptionChange, Modifier.weight(1f).testTag("assist-input"),
                        placeholder = if (state.advice != null) "改一改，再生成一次" else "描述你想养成的一个习惯",
                        enabled = state.aiConfigured,
                    )
                    Spacer(Modifier.width(8.dp))
                    RoundIconButton(
                        Icons.AutoMirrored.Filled.Send, "生成计划建议", actions.onGenerate,
                        modifier = Modifier.testTag("assist-send"), background = false, enabled = canSend,
                    )
                }
                if (state.generating) {
                    Spacer(Modifier.height(8.dp))
                    Text("正在生成…", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.testTag("assist-generating"))
                }
                if (!state.aiConfigured) {
                    Spacer(Modifier.height(6.dp))
                    PillButton("配置 AI", actions.onConfigureAi, Modifier.fillMaxWidth().testTag("assist-configure-ai"))
                }
            }
            state.advice?.let { advice ->
                AdviceCard(advice, Modifier.fillMaxWidth().testTag("assist-advice"))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("重新生成", actions.onGenerate, Modifier.weight(1f).testTag("assist-regenerate"))
                    PillButton("使用这个计划", actions.onUse, Modifier.weight(1f).testTag("assist-use"), PillKind.SOLID)
                }
            }
            state.problem?.let { problem ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(problem, style = MaterialTheme.typography.bodyMedium, color = scheme.error, modifier = Modifier.weight(1f).testTag("assist-problem"))
                    if (state.settingsNeeded) TextAction("去设置", actions.onOpenSettings, Modifier.testTag("assist-settings"))
                }
            }
            Text("还要在计划编辑页确认、保存，计划才会生效。", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
    }
}

/** 计划建议卡片：名称、排期、记录方式、截止日期、阶段总量，最后是理由 */
@Composable
private fun AdviceCard(advice: PlanAdvice, modifier: Modifier = Modifier) {
    val input = advice.input
    val config = PlanConfig.of(input, PlanStatus.ACTIVE)
    val scheme = MaterialTheme.colorScheme
    AppCard(modifier) {
        Text("计划建议", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Spacer(Modifier.height(8.dp))
        Text(input.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.testTag("assist-title"))
        Spacer(Modifier.height(8.dp))
        AdviceRow("排期", Formatting.scheduleSummary(config))
        AdviceRow("记录方式", Formatting.targetSummary(config))
        AdviceRow("截止日期", input.endDate?.let(Formatting::fullDate) ?: "—")
        AdviceRow("阶段总量", totalText(input))
        Spacer(Modifier.height(8.dp))
        Text("理由：${advice.rationale}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.testTag("assist-rationale"))
    }
}

/** “10000 个”“30 分钟”；仅打卡或者没填总量是“—” */
private fun totalText(input: PlanInput): String {
    if (input.valueType == ValueType.NONE) return "—"
    val total = input.totalTarget ?: return "—"
    return Formatting.value(total, input.valueType.displayUnit(input.unit))
}

@Composable
private fun AdviceRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.width(76.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(1f))
    }
}
