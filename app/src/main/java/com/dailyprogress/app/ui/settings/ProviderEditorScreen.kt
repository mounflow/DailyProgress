package com.dailyprogress.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.ProviderPreset
import com.dailyprogress.app.domain.usecase.settings.ProviderField
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ChipButton
import com.dailyprogress.app.ui.components.ChipText
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.FormRow
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.TextAction
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class ProviderEditorActions(
    val onBack: () -> Unit = {},
    val onPreset: (ProviderPreset) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onBaseUrlChange: (String) -> Unit = {},
    val onKeyChange: (String) -> Unit = {},
    val onToggleKey: () -> Unit = {},
    val onNewModelChange: (String) -> Unit = {},
    val onStartAddingModel: () -> Unit = {},
    val onAddModel: () -> Unit = {},
    val onRemoveModel: (String) -> Unit = {},
    val onSelectDefaultModel: (String) -> Unit = {},
    val onFetchModels: () -> Unit = {},
    val onAddFetchedModel: (String) -> Unit = {},
    val onCloseModels: () -> Unit = {},
    val onTest: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onRequestDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun ProviderEditorScreen(viewModel: ProviderEditorViewModel, onBack: () -> Unit, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done, state.notFound) {
        if (state.done || state.notFound) onDone()
    }
    ProviderEditorContent(
        state,
        ProviderEditorActions(
            onBack = onBack,
            onPreset = viewModel::onPreset,
            onNameChange = viewModel::onNameChange,
            onBaseUrlChange = viewModel::onBaseUrlChange,
            onKeyChange = viewModel::onKeyChange,
            onToggleKey = viewModel::toggleKey,
            onNewModelChange = viewModel::onNewModelChange,
            onStartAddingModel = viewModel::startAddingModel,
            onAddModel = viewModel::addModel,
            onRemoveModel = viewModel::removeModel,
            onSelectDefaultModel = viewModel::selectDefaultModel,
            onFetchModels = viewModel::fetchModels,
            onAddFetchedModel = viewModel::addFetchedModel,
            onCloseModels = viewModel::closeFetchedModels,
            onTest = viewModel::test,
            onSave = viewModel::save,
            onRequestDelete = viewModel::requestDelete,
            onCancelDelete = viewModel::cancelDelete,
            onDelete = viewModel::delete,
        ),
    )
}

private const val DEFAULT = "默认模型"

/**
 * 编辑服务商（设计 4.10）。一张卡片：预设、名称、Base URL、API Key（遮盖显示）、模型；卡片可以滚动（键盘弹出来时也够用）。
 * 卡片下面是“测试连接”和它的结果，最下面是“删除”（已有的才有）和“保存”。
 * 哪一项有问题，那一项的标签变红、输入框加红边、下面一句红字。保存和测试都要表单填全了才能点。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderEditorContent(state: ProviderEditorUiState, actions: ProviderEditorActions) {
    val form = state.form
    val problems = form.problems().toMap()
    val wrong = { field: ProviderField -> problems.containsKey(field) }
    val ready = form.valid && !state.testing && !state.loading
    Scaffold(
        modifier = Modifier.testTag("page-provider-editor"),
        topBar = { AppTopBar("编辑服务商", onBack = actions.onBack) },
    ) { padding ->
        Column(
            // Android 15 起内容铺到系统栏下面：键盘弹出时把底下的按钮顶到键盘上面
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = 12.dp),
        ) {
            AppCard(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                FormRow("预设") {
                    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProviderPreset.entries.forEach { preset ->
                            ChipButton(
                                selected = preset == form.preset,
                                onClick = { actions.onPreset(preset) },
                                modifier = Modifier.testTag("provider-preset-${preset.name}"),
                            ) { ChipText(preset.label, on = false) }
                        }
                    }
                }
                FormRow("名称", error = wrong(ProviderField.NAME)) {
                    FormTextField(form.name, actions.onNameChange, Modifier.fillMaxWidth().testTag("provider-name"), error = wrong(ProviderField.NAME))
                    ProblemLine(ProviderField.NAME, problems)
                }
                FormRow("Base URL", error = wrong(ProviderField.BASE_URL)) {
                    FormTextField(
                        form.baseUrl, actions.onBaseUrlChange, Modifier.fillMaxWidth().testTag("provider-base-url"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrect = false),
                        error = wrong(ProviderField.BASE_URL),
                    )
                    ProblemLine(ProviderField.BASE_URL, problems)
                }
                FormRow("API Key · 加密保存", error = wrong(ProviderField.API_KEY)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FormTextField(
                            form.apiKey, actions.onKeyChange, Modifier.weight(1f).testTag("provider-key"),
                            // 新建的什么都没有；已有的不动就是不改；原来的密钥读不出来了，请重新输入
                            placeholder = when {
                                form.isNew -> ""
                                form.storedKeyUsable -> "已保存，不改动就留空"
                                else -> "密钥读不出来，请重新输入"
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
                            visualTransformation = if (state.showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            error = wrong(ProviderField.API_KEY),
                        )
                        TextAction(if (state.showKey) "隐藏" else "显示", actions.onToggleKey, Modifier.testTag("provider-key-eye"))
                    }
                    ProblemLine(ProviderField.API_KEY, problems)
                    if (form.isNew) Note("只会保存在这台手机上")
                }
                FormRow("模型 · 星号是默认模型", error = wrong(ProviderField.MODELS), last = true) {
                    // 这一行里有高 36dp 的模型标签和占 48dp 高的“添加模型”，竖着居中对齐
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        form.models.forEach { model ->
                            ModelChip(
                                model, isDefault = model == form.defaultModel,
                                onRemove = { actions.onRemoveModel(model) }, onSelect = { actions.onSelectDefaultModel(model) },
                            )
                        }
                        ChipButton(selected = false, onClick = actions.onStartAddingModel, modifier = Modifier.testTag("provider-add-model")) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("添加模型", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.W700), color = MaterialTheme.colorScheme.primary)
                        }
                        if (state.fetchingModels) {
                            Box(Modifier.height(48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text("正在获取…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            ChipButton(selected = false, onClick = actions.onFetchModels, modifier = Modifier.testTag("provider-fetch-models")) {
                                Text("获取模型列表", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.W700), color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (state.addingModel) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            FormTextField(state.newModel, actions.onNewModelChange, Modifier.weight(1f).testTag("provider-model-input"), placeholder = "模型名")
                            PillButton("添加", actions.onAddModel, Modifier.testTag("provider-model-add"), enabled = state.newModel.isNotBlank())
                        }
                    }
                    state.modelsProblem?.let { text ->
                        Spacer(Modifier.height(6.dp))
                        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("provider-models-problem"))
                    }
                    ProblemLine(ProviderField.MODELS, problems)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PillButton("测试连接", actions.onTest, Modifier.testTag("provider-test"), PillKind.TONAL, enabled = ready)
                Spacer(Modifier.width(10.dp))
                when {
                    // 测试的时候按钮变灰，这里说一声在干什么
                    state.testing -> Text("正在测试…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    state.testResult != null -> Text(
                        state.testResult, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700),
                        color = if (state.testFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("provider-test-result"),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!form.isNew) PillButton("删除", actions.onRequestDelete, Modifier.width(96.dp).testTag("provider-delete"), PillKind.DANGER)
                PillButton("保存", actions.onSave, Modifier.weight(1f).testTag("provider-save"), PillKind.SOLID, enabled = ready)
            }
        }
    }
    if (state.confirmDelete) {
        ConfirmDialog(
            title = "删除这个服务商？", text = "删除后不能恢复。", confirmLabel = "删除",
            onConfirm = actions.onDelete, onDismiss = actions.onCancelDelete, destructive = true,
        )
    }
    state.fetchedModels?.let { list ->
        AppBottomSheet("服务商的模型", actions.onCloseModels, titleTag = "provider-models-sheet-title") {
            list.forEach { model ->
                val added = model in form.models
                ListRow(
                    title = model,
                    modifier = Modifier.testTag("provider-fetched-$model"),
                    enabled = !added,
                    onClick = { actions.onAddFetchedModel(model) },
                    trailing = if (added) ({ Text("已添加", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }) else null,
                )
            }
        }
    }
}

private fun presetOf(label: String) = ProviderPreset.entries.first { it.label == label }

/** 输入框下面的一句红字；这一项没问题就不出来 */
@Composable
private fun ProblemLine(field: ProviderField, problems: Map<ProviderField, String>) {
    problems[field]?.let { text ->
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("provider-error-${field.name}"))
    }
}

@Composable
private fun Note(text: String) {
    Spacer(Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * 一个模型的小标签：默认模型是浅绿底、前面一颗星（读屏读作“默认模型”）；点一下不是默认的标签把它设为默认模型；
 * 右边的叉移除它。标签画出来 36dp 高，能点的地方上下各伸出 6dp（48dp 高）。
 */
@Composable
private fun ModelChip(model: String, isDefault: Boolean, onRemove: () -> Unit, onSelect: () -> Unit) {
    val app = MaterialTheme.appColors
    val content = if (isDefault) app.onTint else MaterialTheme.colorScheme.onSurface
    val hit = remember { MutableInteractionSource() }
    // 底色按圆形裁，标签里的东西不裁：叉的触摸区要伸出标签上下各 6dp
    Row(
        Modifier.height(48.dp)
            .drawBehind {
                val h = 36.dp.toPx()
                drawRoundRect(
                    color = if (isDefault) app.tint else app.track,
                    topLeft = Offset(0f, (size.height - h) / 2), size = Size(size.width, h), cornerRadius = CornerRadius(h / 2),
                )
            }
            .clickable(interactionSource = hit, indication = null, enabled = !isDefault, onClickLabel = "设为默认模型", onClick = onSelect)
            .semantics(mergeDescendants = true) { if (isDefault) stateDescription = DEFAULT }
            .testTag("provider-model-$model"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        if (isDefault) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(2.dp))
        }
        Text(model, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // 叉在标签里只占 32dp 宽，能点的地方是当中 48dp 见方的一块（上下各伸出标签 6dp）
        Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.requiredSize(48.dp).clip(CircleShape).clickable(onClick = onRemove)
                    .testTag("provider-model-remove-$model").semantics { contentDescription = "移除$model" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
            }
        }
    }
}
