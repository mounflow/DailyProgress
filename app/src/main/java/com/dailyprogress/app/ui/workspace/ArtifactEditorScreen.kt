package com.dailyprogress.app.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.ControlledTextField
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

@Composable
fun ArtifactEditorScreen(viewModel: ArtifactEditorViewModel, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    ArtifactEditorContent(
        state,
        ArtifactEditorActions(
            onBack = viewModel::onBack,
            onTitleChange = viewModel::onTitleChange,
            onContentChange = viewModel::onContentChange,
            onSave = viewModel::save,
            onCancelLeave = viewModel::cancelLeave,
            onConfirmLeave = viewModel::confirmLeave,
        ),
    )
}

/**
 * 编辑成果（设计 4.7）：顶栏“编辑成果”；标题（最多 100 个字）；正文（多行，占满中间）；最下面绿色的“保存”，标题空白不能点。
 * 返回键和顶栏的返回都走 onBack：改过要先问一句
 */
@Composable
fun ArtifactEditorContent(state: ArtifactEditorUiState, actions: ArtifactEditorActions) {
    BackHandler { actions.onBack() }
    Scaffold(
        modifier = Modifier.testTag("page-artifact-editor"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("编辑成果", onBack = actions.onBack) },
    ) { padding ->
        if (state.loading || state.notFound) return@Scaffold
        Column(
            // Android 15 起内容铺到系统栏下面：键盘弹出时把“保存”顶到键盘上面
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = 12.dp),
        ) {
            FormTextField(state.title, actions.onTitleChange, Modifier.fillMaxWidth().testTag("artifact-editor-title"), placeholder = "标题")
            Spacer(Modifier.height(10.dp))
            ArtifactBody(state.content, actions.onContentChange, Modifier.weight(1f))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PillButton("保存", actions.onSave, Modifier.testTag("artifact-editor-save"), PillKind.SOLID, enabled = state.title.isNotBlank())
            }
        }
    }
    if (state.confirmLeave) {
        ConfirmDialog(
            title = "放弃这次修改？", text = "", confirmLabel = "放弃",
            onConfirm = actions.onConfirmLeave, onDismiss = actions.onCancelLeave, destructive = true, dismissLabel = "继续编辑",
        )
    }
}

/** 正文：多行，占满给它的地方。左右缩进 12dp，和上面的标题字对得齐 */
@Composable
private fun ArtifactBody(content: String, onContentChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400, color = MaterialTheme.colorScheme.onSurface)
    ControlledTextField(
        content,
        onContentChange,
        modifier.fillMaxWidth().testTag("artifact-editor-content").padding(horizontal = Dimens.listRowPaddingH),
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
