package com.dailyprogress.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import com.dailyprogress.app.ui.writeDocument
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DataActions(
    val onBack: () -> Unit = {},
    val onExportJson: () -> Unit = {},
    val onExportMarkdown: () -> Unit = {},
    val onImport: () -> Unit = {},               // 去选文件；选完了先问一句
    val onOpenTrash: () -> Unit = {},
    val onOpenSync: () -> Unit = {},
    val onCancelImport: () -> Unit = {},
    val onConfirmImport: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

private const val JSON = "application/json"
private const val ZIP = "application/zip"
private const val DISABLED = 0.4f

@Composable
fun DataScreen(viewModel: DataViewModel, onBack: () -> Unit, onOpenTrash: () -> Unit, onOpenSync: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 选好、还没确认导入的那个文件（转屏以后还在）
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }

    // 文件选择器只在这一个页面里出现；导出不申请存储权限，写不出去就什么都不做
    val createJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(JSON)) { uri ->
        if (uri != null) scope.launch { if (writeDocument(context, uri) { viewModel.exportJsonTo(it) }) viewModel.exported() }
    }
    val createZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZIP)) { uri ->
        if (uri != null) scope.launch { if (writeDocument(context, uri) { viewModel.exportMarkdownTo(it) }) viewModel.exported() }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            picked = uri
            viewModel.requestImport()
        }
    }

    DataContent(
        state,
        DataActions(
            onBack = onBack,
            onExportJson = { createJson.launch("日拱一足-备份-${LocalDate.now()}.json") },
            onExportMarkdown = { createZip.launch("日拱一足-工作区-${LocalDate.now()}.zip") },
            onImport = { openDocument.launch(arrayOf(JSON, "text/plain", "application/octet-stream", "text/*")) },
            onOpenTrash = onOpenTrash,
            onOpenSync = onOpenSync,
            onCancelImport = viewModel::cancelImport,
            onConfirmImport = {
                val file = picked
                picked = null
                if (file == null) viewModel.cancelImport() else viewModel.importFrom { context.contentResolver.openInputStream(file) }
            },
            onMessageShown = viewModel::messageShown,
        ),
    )
}

/**
 * 数据（设计文档 4.9）：一张卡片四行——导出全部数据、导出工作区 Markdown、导入数据、回收站。
 * 上一件事的结果写在页面顶上的一条提示里，点一下就收起来。
 */
@Composable
fun DataContent(state: DataUiState, actions: DataActions) {
    Scaffold(
        modifier = Modifier.testTag("page-data"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("数据", onBack = actions.onBack) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.pagePadding),
        ) {
            state.message?.let { message ->
                Notice(message, actions.onMessageShown)
                Spacer(Modifier.height(Dimens.cardGap))
            }
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                DataRow("导出全部数据", "计划、进度、记录、成果和对话", "data-export-json", !state.busy, actions.onExportJson)
                Hairline()
                DataRow("导出工作区 Markdown", "每条记录一个文件，打成一个压缩包", "data-export-markdown", !state.busy, actions.onExportMarkdown)
                Hairline()
                DataRow("导入数据", "用备份文件换掉现在的全部数据", "data-import", !state.busy, actions.onImport)
                Hairline()
                DataRow("手机间同步", "两台手机连同一个 Wi-Fi，直接覆盖，先确认", "data-sync", !state.busy, actions.onOpenSync)
                Hairline()
                DataRow("回收站", "删掉的记录和成果保留 30 天", "data-trash", !state.busy, actions.onOpenTrash)
            }
        }
    }
    if (state.confirmImport) {
        ConfirmDialog(
            title = "导入数据？", text = "将覆盖当前所有数据，建议先导出备份", confirmLabel = "导入",
            onConfirm = actions.onConfirmImport, onDismiss = actions.onCancelImport, destructive = true,
        )
    }
}

@Composable
private fun Hairline() = HorizontalDivider(Modifier.fillMaxWidth().padding(horizontal = Dimens.cardPadding), 1.dp, MaterialTheme.appColors.hairline)

@Composable
private fun DataRow(title: String, subtitle: String, tag: String, enabled: Boolean, onClick: () -> Unit) {
    ListRow(
        title = title,
        subtitle = subtitle,
        modifier = Modifier.padding(horizontal = 6.dp).testTag(tag).alpha(if (enabled) 1f else DISABLED),
        enabled = enabled,
        onClick = onClick,
        trailing = { Chevron() },
    )
}

/** 页面顶上的提示：办成了是浅绿底绿字，出了错是浅红底红字。点一下收起来 */
@Composable
private fun Notice(message: DataMessage, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.listRowRadius)).background(if (message.failed) app.notice else app.tint)
            .clickable(onClick = onDismiss).testTag("data-message").padding(horizontal = Dimens.cardPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message.text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W500),
            color = if (message.failed) scheme.error else app.onTint,
        )
    }
}
