package com.dailyprogress.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.usecase.workspace.TrashUseCases
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.components.TextAction
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class TrashActions(
    val onBack: () -> Unit = {},
    val onRestoreEntry: (Long) -> Unit = {},
    val onRestoreArtifact: (Long) -> Unit = {},
    val onDestroyEntry: (Long) -> Unit = {},       // 先问一句
    val onDestroyArtifact: (Long) -> Unit = {},
    val onClear: () -> Unit = {},                  // 先问一句
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
)

@Composable
fun TrashScreen(viewModel: TrashViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TrashContent(
        state,
        TrashActions(
            onBack = onBack,
            onRestoreEntry = viewModel::restoreEntry,
            onRestoreArtifact = viewModel::restoreArtifact,
            onDestroyEntry = { viewModel.requestDestroy(TrashTarget.Entry(it)) },
            onDestroyArtifact = { viewModel.requestDestroy(TrashTarget.Artifact(it)) },
            onClear = viewModel::requestClear,
            onConfirm = viewModel::confirm,
            onCancel = viewModel::cancel,
        ),
    )
}

/**
 * 回收站（设计文档 4.8）：顶栏右边是“清空”（红字）。两组：记录、成果，每组一张卡片，一行一样——
 * 标题、“还有 n 天清除”、右边的“恢复”和“彻底删除”。彻底删除和清空都要先问一句。空的：中间一句“回收站是空的”。
 */
@Composable
fun TrashContent(state: TrashUiState, actions: TrashActions) {
    val entries = state.state?.entries.orEmpty()
    val artifacts = state.state?.artifacts.orEmpty()
    val empty = state.loaded && entries.isEmpty() && artifacts.isEmpty()
    Scaffold(
        modifier = Modifier.testTag("page-trash"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar("回收站", onBack = actions.onBack) {
                if (state.loaded && !empty) {
                    // 顶栏右边留 8dp，这里再留 8dp，“清空”的右边和下面卡片的右边对齐
                    PillButton("清空", actions.onClear, Modifier.padding(end = 8.dp).testTag("trash-clear"), PillKind.DANGER)
                }
            }
        },
    ) { padding ->
        if (empty) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                Text(
                    "回收站是空的", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(Dimens.pagePadding),
                )
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = Dimens.pagePadding),
        ) {
            val now = state.state?.now
            if (entries.isNotEmpty()) {
                SectionTitle("记录 ${entries.size}", Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(Dimens.cardGap))
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                        TrashRow(
                            "trash-entry-${entry.id}", EntryRules.displayName(entry.title, entry.content), entry.deletedAt, now,
                            onRestore = { actions.onRestoreEntry(entry.id) }, onDestroy = { actions.onDestroyEntry(entry.id) },
                            restoreTag = "trash-entry-restore-${entry.id}", destroyTag = "trash-entry-destroy-${entry.id}",
                        )
                    }
                }
            }
            if (artifacts.isNotEmpty()) {
                SectionTitle("成果 ${artifacts.size}", Modifier.padding(top = if (entries.isEmpty()) 4.dp else 18.dp))
                Spacer(Modifier.height(Dimens.cardGap))
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    artifacts.forEachIndexed { index, artifact ->
                        if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                        TrashRow(
                            "trash-artifact-${artifact.id}", artifact.title, artifact.deletedAt, now,
                            onRestore = { actions.onRestoreArtifact(artifact.id) }, onDestroy = { actions.onDestroyArtifact(artifact.id) },
                            restoreTag = "trash-artifact-restore-${artifact.id}", destroyTag = "trash-artifact-destroy-${artifact.id}",
                        )
                    }
                }
            }
        }
    }
    when (val target = state.confirm) {
        is TrashTarget.Entry, is TrashTarget.Artifact -> ConfirmDialog(
            title = "彻底删除？", text = "删除后不能恢复。", confirmLabel = "删除",
            onConfirm = actions.onConfirm, onDismiss = actions.onCancel, destructive = true,
        )
        TrashTarget.Clear -> ConfirmDialog(
            title = "清空回收站？", text = "清空后不能恢复。", confirmLabel = "清空",
            onConfirm = actions.onConfirm, onDismiss = actions.onCancel, destructive = true,
        )
        null -> Unit
    }
}

/** 回收站里的一行：左边标题（一行，放不下省略）和“还有 n 天清除”，右边“恢复”“彻底删除” */
@Composable
private fun TrashRow(
    tag: String, title: String, deletedAt: java.time.Instant?, now: java.time.Instant?,
    onRestore: () -> Unit, onDestroy: () -> Unit, restoreTag: String, destroyTag: String,
) {
    Row(
        Modifier.fillMaxWidth().testTag(tag).heightIn(min = 64.dp).padding(start = Dimens.cardPadding, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(daysLeftText(deletedAt, now), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextAction("恢复", onRestore, Modifier.testTag(restoreTag))
        TextAction("彻底删除", onDestroy, Modifier.testTag(destroyTag), danger = true)
    }
}

/** “还有 n 天清除”；已经过了 30 天（下次启动时清除）就不写天数 */
internal fun daysLeftText(deletedAt: java.time.Instant?, now: java.time.Instant?): String {
    if (deletedAt == null || now == null) return ""
    val left = TrashUseCases.daysLeft(deletedAt, now)
    return if (left == 0) "下次启动时清除" else "还有 $left 天清除"
}
