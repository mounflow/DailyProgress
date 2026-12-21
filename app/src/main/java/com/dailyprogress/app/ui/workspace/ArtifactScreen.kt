package com.dailyprogress.app.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.workspace.WorkspaceMarkdown
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.writeDocument
import kotlinx.coroutines.launch
import java.time.ZoneId

data class ArtifactActions(
    val onBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onDelete: () -> Unit = {},            // 先问一句
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onOpenEntry: (Long) -> Unit = {},     // 点一条来源记录
)

private const val MARKDOWN = "text/markdown"

@Composable
fun ArtifactScreen(viewModel: ArtifactViewModel, onBack: () -> Unit, onOpenEntry: (Long) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MARKDOWN)) { uri ->
        if (uri != null) scope.launch { writeDocument(context, uri) { viewModel.exportTo(it) } }
    }

    ArtifactContent(
        state,
        ArtifactActions(
            onBack = onBack,
            onExport = { state.detail?.let { launcher.launch(WorkspaceMarkdown.artifactFileName(it.artifact)) } },
            onDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::delete,
            onCancelDelete = viewModel::cancelDelete,
            onOpenEntry = onOpenEntry,
        ),
    )
}

/**
 * 成果详情（设计文档 4.7）：一张卡片——标题、“类型 · 保存日期”、“来源：n 条记录”每条一行（点回原记录，记录删了就不能力）、正文。
 * 正文现在按纯文本显示；Markdown 排版和“编辑”在计划（三）。最下面一排导出、删除。
 */
@Composable
fun ArtifactContent(state: ArtifactDetailUiState, actions: ArtifactActions) {
    Scaffold(
        modifier = Modifier.testTag("page-artifact"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("成果", onBack = actions.onBack) },
    ) { padding ->
        val detail = state.detail
        if (detail == null) {
            if (!state.loading) {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    Text(
                        "这个成果不在了", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(Dimens.pagePadding),
                    )
                }
            }
            return@Scaffold
        }
        val artifact = detail.artifact
        val zone = ZoneId.systemDefault()
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = Dimens.pagePadding),
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                val scheme = MaterialTheme.colorScheme
                Text(artifact.title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, modifier = Modifier.testTag("artifact-name"))
                Spacer(Modifier.height(6.dp))
                Text(
                    // 保存日期 = 最后一次改的时间
                    "${artifact.type.label} · ${Formatting.entryDate(artifact.updatedAt.atZone(zone).toLocalDate(), state.today)}",
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.testTag("artifact-meta"),
                )
                if (detail.sources.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "来源：${detail.sources.size} 条记录", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp).testTag("artifact-sources-title"),
                    )
                    Spacer(Modifier.height(2.dp))
                    detail.sources.forEach { (id, name) ->
                        val open = name != null
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).testTag("artifact-source-$id").clickable(enabled = open) { actions.onOpenEntry(id) }
                                .heightIn(min = 36.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name ?: "来源记录已删除", style = MaterialTheme.typography.bodyMedium,
                                color = if (open) scheme.onSurface else scheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                            )
                            if (open) Chevron()
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                // 纯文本，原样；可以长按选中复制
                SelectionContainer {
                    Text(
                        artifact.content, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400), color = scheme.onSurface,
                        modifier = Modifier.fillMaxWidth().testTag("artifact-body"),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("导出", actions.onExport, Modifier.weight(1f).testTag("artifact-export"))
                PillButton("删除", actions.onDelete, Modifier.weight(1f).testTag("artifact-delete"), PillKind.DANGER)
            }
        }
    }
    if (state.confirmDelete) {
        ConfirmDialog(
            title = "删除这个成果？", text = "30 天内可以在回收站恢复。", confirmLabel = "删除",
            onConfirm = actions.onConfirmDelete, onDismiss = actions.onCancelDelete, destructive = true,
        )
    }
}
