package com.dailyprogress.app.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ChoiceChips
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.ControlledTextField
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class EntryEditorActions(
    val onBack: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onContentChange: (String) -> Unit = {},
    val onOpenPicker: (EntryPicker) -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onSetCategory: (String) -> Unit = {},
    val onClearCategory: () -> Unit = {},
    val onAddCategory: (String) -> Unit = {},
    val onToggleTag: (String) -> Unit = {},
    val onAddTag: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDiscardDraft: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onCancelConfirm: () -> Unit = {},
)

@Composable
fun EntryEditorScreen(viewModel: EntryEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done, state.notFound) {
        if (state.done || state.notFound) onDone()
    }
    EntryEditorContent(
        state = state,
        actions = EntryEditorActions(
            onBack = viewModel::requestLeave,
            onTitleChange = viewModel::onTitleChange,
            onContentChange = viewModel::onContentChange,
            onOpenPicker = viewModel::openPicker,
            onClosePicker = viewModel::closePicker,
            onSetCategory = viewModel::setCategory,
            onClearCategory = viewModel::clearCategory,
            onAddCategory = viewModel::addCategory,
            onToggleTag = viewModel::toggleTag,
            onAddTag = viewModel::addTag,
            onSave = viewModel::save,
            onDiscardDraft = viewModel::requestDiscard,
            onConfirm = viewModel::confirm,
            onCancelConfirm = viewModel::cancelConfirm,
        ),
    )
}

/** 正文写满这么多字起，下面显示“n / 20000” */
private const val COUNT_FROM = 18000

/**
 * 快速记录 / 编辑记录：顶栏（新建时有内容才出现“丢弃草稿”）；恢复草稿时一条提示；标题；正文（占满中间，打开时光标就在这里）；
 * 正文下面接近上限时的字数、保存不了的缘故；最下面一排（键盘弹出时在键盘上面）：分类、标签、绿色的保存。
 * 返回键和顶栏的返回都走 onBack：编辑时改过要先问。
 */
@Composable
fun EntryEditorContent(state: EntryEditorUiState, actions: EntryEditorActions) {
    BackHandler { actions.onBack() }
    Scaffold(
        modifier = Modifier.testTag("page-entry-editor"),
        topBar = {
            if (state.isNew && state.hasContent) {
                AppTopBar("记录", onBack = actions.onBack, actions = {
                    RoundIconButton(Icons.Filled.Delete, "丢弃草稿", actions.onDiscardDraft, Modifier.testTag("entry-discard"))
                })
            } else {
                AppTopBar(if (state.isNew) "记录" else "编辑记录", onBack = actions.onBack)
            }
        },
    ) { padding ->
        Column(
            // Android 15 起内容铺到系统栏下面：键盘弹出时把底下一排顶到键盘上面
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = 12.dp),
        ) {
            if (state.draftRestored) {
                Text(
                    "已恢复上次没写完的记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth()
                        .background(MaterialTheme.appColors.notice, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("entry-draft-notice"),
                )
                Spacer(Modifier.height(10.dp))
            }
            FormTextField(state.title, actions.onTitleChange, Modifier.fillMaxWidth().testTag("entry-title"), placeholder = "标题（可选）")
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f)) {
                EntryBody(state.content, actions.onContentChange, Modifier.weight(1f))
                val count = state.content.codePointCount(0, state.content.length)
                if (count >= COUNT_FROM) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "$count / ${EntryRules.MAX_CONTENT}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = Dimens.listRowPaddingH).testTag("entry-count"),
                    )
                }
                state.problem?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = Dimens.listRowPaddingH).testTag("entry-problem"),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // 分类名有长有短：它让出地方，用省略号收尾；另外两个不能被挤
                PillButton(
                    state.category ?: "分类",
                    { actions.onOpenPicker(EntryPicker.CATEGORY) },
                    Modifier.weight(1f, fill = false).testTag("entry-category"),
                )
                PillButton(
                    if (state.tags.isEmpty()) "标签" else "标签 · ${state.tags.size}",
                    { actions.onOpenPicker(EntryPicker.TAGS) },
                    Modifier.testTag("entry-tags"),
                )
                PillButton("保存", actions.onSave, Modifier.testTag("entry-save"), PillKind.SOLID)
            }
        }
    }
    when (state.picker) {
        EntryPicker.CATEGORY -> CategorySheet(state, actions)
        EntryPicker.TAGS -> TagSheet(state, actions)
        null -> Unit
    }
    when (state.confirm) {
        EntryEditorConfirm.DISCARD_DRAFT -> ConfirmDialog(
            title = "丢弃草稿？", text = "这次写的内容不会保留。", confirmLabel = "丢弃",
            onConfirm = actions.onConfirm, onDismiss = actions.onCancelConfirm, destructive = true,
        )
        EntryEditorConfirm.LEAVE_EDITED -> ConfirmDialog(
            title = "放弃这次修改？", text = "这次改的内容不会保留。", confirmLabel = "放弃",
            onConfirm = actions.onConfirm, onDismiss = actions.onCancelConfirm, destructive = true, dismissLabel = "继续编辑",
        )
        null -> Unit
    }
}

/** 正文：多行，占满给它的地方；打开时光标在这里、键盘弹出来。左右缩进 12dp：标题的字在输入框里也是缩进这么多，两列字对得齐 */
@Composable
private fun EntryBody(content: String, onContentChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400, color = MaterialTheme.colorScheme.onSurface)
    ControlledTextField(
        content,
        onContentChange,
        modifier.fillMaxWidth().focusRequester(focus).testTag("entry-content").padding(horizontal = Dimens.listRowPaddingH),
        textStyle = style,
        singleLine = false,
        decorationBox = { innerTextField ->
            Box {
                if (content.isEmpty()) {
                    Text("写点什么……", style = style.copy(color = MaterialTheme.appColors.muted))
                }
                innerTextField()
            }
        },
    )
}

/** 分类弹层、标签弹层共用的外壳：从下面弹出，和记录面板一个样子 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerSheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = Dimens.sheetTopRadius, topEnd = Dimens.sheetTopRadius),
        containerColor = MaterialTheme.appColors.card,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, top = 4.dp, bottom = 16.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.testTag("picker-title"))
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

/** 弹层里“新分类”“新标签”的输入框和“添加”：没写字、或者到了上限时“添加”是灰的 */
@Composable
private fun AddRow(placeholder: String, inputTag: String, buttonTag: String, allowed: Boolean, onAdd: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FormTextField(
            typed, { typed = it }, Modifier.weight(1f).testTag(inputTag), placeholder = placeholder,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        PillButton("添加", { onAdd(typed); typed = ""; keyboard?.hide() }, Modifier.testTag(buttonTag), enabled = allowed && typed.isNotBlank())
    }
}

/** 分类弹层：已有的分类一行一行（选中的带勾）；下面是“新分类”加“添加”；已经选了分类时最下面一个红色的“清除分类” */
@Composable
private fun CategorySheet(state: EntryEditorUiState, actions: EntryEditorActions) {
    PickerSheet(actions.onClosePicker, "分类") {
        state.categories.forEach { name ->
            val chosen = name == state.category
            ListRow(
                title = name,
                // 行自己说明选没选中：勾只是画给人看的（图标没有说明文字，读屏读不到它）
                modifier = Modifier.testTag("category-$name").semantics { selected = chosen },
                onClick = {
                    actions.onSetCategory(name)
                    actions.onClosePicker()
                },
                trailing = if (chosen) ({
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }) else null,
            )
        }
        Spacer(Modifier.height(10.dp))
        AddRow("新分类", "category-input", "category-add", allowed = true, onAdd = actions.onAddCategory)
        if (state.category != null) {
            Spacer(Modifier.height(8.dp))
            PillButton("清除分类", { actions.onClearCategory(); actions.onClosePicker() }, Modifier.fillMaxWidth().testTag("category-clear"), PillKind.DANGER)
        }
    }
}

/** 标签弹层：已有的标签是一排可以多选的小标签；下面是“新标签”加“添加”；满 10 个以后“添加”是灰的，并写明上限 */
@Composable
private fun TagSheet(state: EntryEditorUiState, actions: EntryEditorActions) {
    val full = state.tags.size >= EntryRules.MAX_TAGS
    PickerSheet(actions.onClosePicker, "标签") {
        if (state.allTags.isNotEmpty()) {
            ChoiceChips(state.allTags, state.tags.toSet(), actions.onToggleTag)
            Spacer(Modifier.height(12.dp))
        }
        AddRow("新标签", "tag-input", "tag-add", allowed = !full, onAdd = actions.onAddTag)
        if (full) {
            Spacer(Modifier.height(6.dp))
            Text("最多 ${EntryRules.MAX_TAGS} 个标签", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
