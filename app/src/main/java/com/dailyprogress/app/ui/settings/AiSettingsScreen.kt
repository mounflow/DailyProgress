package com.dailyprogress.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

@Composable
fun AiSettingsScreen(viewModel: AiSettingsViewModel, onBack: () -> Unit, onOpenProvider: (Long?) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AiSettingsContent(
        state,
        AiSettingsActions(
            onBack = onBack,
            onOpenProvider = onOpenProvider,
            onToggleKeywords = { viewModel.setKeywordExtraction(!state.keywordExtraction) },
            onOpenModelSheet = viewModel::openModelSheet,
            onDismissModelSheet = viewModel::dismissModelSheet,
            onPickModel = viewModel::pickModel,
        ),
    )
}

/**
 * 设置 › AI 服务（设计 4.10）。从上到下：当前模型、服务商、关键词开关、“哪些功能会发送哪些数据”。
 * 还在读的时候先不出声，免得闪一下“还没有配置”。
 */
@Composable
fun AiSettingsContent(state: AiSettingsUiState, actions: AiSettingsActions) {
    Scaffold(
        modifier = Modifier.testTag("page-ai-settings"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("AI 服务", onBack = actions.onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.cardGap),
        ) {
            if (!state.loading) {
                state.currentModel?.let { model ->
                    val default = state.providers.firstOrNull { it.inUse }?.defaultModel
                    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                        CurrentModelRow(model, state.currentProviderName.orEmpty(), default, Modifier.padding(horizontal = 6.dp).testTag("ai-current-model"), actions.onOpenModelSheet)
                    }
                }
                SectionTitle("服务商")
                ProvidersCard(state.providers, actions)
                AppCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("找相关记录时用 AI 提取关键词", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(2.dp))
                            Text("只把当前记录的前 2000 字发给 AI", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = state.keywordExtraction, onCheckedChange = { actions.onToggleKeywords() }, modifier = Modifier.testTag("ai-keyword-toggle"))
                    }
                }
                SectionTitle("哪些功能会发送哪些数据")
                AppCard(Modifier.fillMaxWidth()) {
                    // 标签一列最窄 68sp（跟着字体大小走：1.0 倍时连间隔 76dp，和原来一样）：四行对齐；“讨论、整理”大字时也不折行
                    val labelMin = with(LocalDensity.current) { 68.sp.toDp() }
                    for ((what, data) in listOf(
                        "讨论、整理" to "你选中的那几条记录",
                        "复盘" to "那一天或那一周的完成情况",
                        "问教练" to "只有你点“附带”选中的内容",
                        "制定计划" to "你输入的目标描述",
                    )) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Text(
                                what, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700), color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.widthIn(min = labelMin).padding(end = 8.dp),
                            )
                            Text(
                                data, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W400), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
    if (state.modelSheet) {
        ModelSheet(state, actions)
    }
}

/** 当前模型：小字说明、大字是模型名、小字是哪一家（选的是这家的默认模型时写明） */
@Composable
private fun CurrentModelRow(model: String, provider: String, defaultModel: String?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.listRowRadius)).clickable(onClick = onClick)
            .heightIn(min = Dimens.listRowMinHeight).padding(horizontal = Dimens.listRowPaddingH, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("当前模型 · 全 APP 使用这一个", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                model, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 2.dp).testTag("ai-current-name"),
            )
            Text(
                "服务商 $provider" + if (model == defaultModel) " · 默认模型" else "",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

/** 一家一家各一行，最后一行是“新增服务商”；一家都没有时写明并给一个按钮 */
@Composable
private fun ProvidersCard(providers: List<ProviderRow>, actions: AiSettingsActions) {
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
        if (providers.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(Dimens.cardPadding)) {
                Text("还没有配置 AI 服务", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Dimens.cardGap))
                PillButton("新增服务商", { actions.onOpenProvider(null) }, Modifier.testTag("ai-add-provider"), PillKind.SOLID)
            }
        } else {
            providers.forEachIndexed { index, provider ->
                if (index > 0) Hairline()
                ListRow(
                    title = provider.name,
                    modifier = Modifier.padding(horizontal = 6.dp).testTag("ai-provider-${provider.id}"),
                    // 密钥解不开的那一家，模型那一行换成一句提醒
                    subtitle = if (provider.needsKey) "需要重新输入 API Key" else provider.models.joinToString(" · "),
                    subtitleError = provider.needsKey,
                    subtitleTag = if (provider.inUse) "使用中" else null,
                    onClick = { actions.onOpenProvider(provider.id) },
                    trailing = { Chevron() },
                )
            }
            Hairline()
            Row(
                Modifier.fillMaxWidth().heightIn(min = Dimens.listRowMinHeight).clickable { actions.onOpenProvider(null) }
                    .testTag("ai-add-provider").padding(horizontal = Dimens.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("新增服务商", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(Modifier.fillMaxWidth().padding(horizontal = Dimens.cardPadding), 1.dp, MaterialTheme.appColors.hairline)
}

/** “选择模型”：每家一行标题，下面是它的模型，正在用的带勾 */
@Composable
private fun ModelSheet(state: AiSettingsUiState, actions: AiSettingsActions) {
    AppBottomSheet("选择模型", actions.onDismissModelSheet, titleTag = "ai-model-sheet-title") {
        state.providers.forEachIndexed { index, provider ->
            if (index > 0) Spacer(Modifier.height(10.dp))
            Text(
                provider.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = Dimens.listRowPaddingH).testTag("ai-model-provider-${provider.id}"),
            )
            provider.models.forEach { model ->
                ModelOption(model, selected = provider.inUse && model == state.currentModel, tag = "ai-model-${provider.id}-$model") { actions.onPickModel(provider.id, model) }
            }
        }
    }
}

@Composable
private fun ModelOption(model: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.listRowMinHeight).clip(RoundedCornerShape(Dimens.listRowRadius))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick).testTag(tag)
            .padding(horizontal = Dimens.listRowPaddingH, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            model, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400), color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(18.dp))
        }
    }
}
