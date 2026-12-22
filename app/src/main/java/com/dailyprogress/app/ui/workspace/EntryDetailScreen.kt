package com.dailyprogress.app.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.usecase.workspace.EntryDetailData
import com.dailyprogress.app.domain.workspace.EntryMarkdown
import com.dailyprogress.app.domain.workspace.EntryHits
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.ChipButton
import com.dailyprogress.app.ui.components.ChipText
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.GreyTag
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.MiniTag
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.SectionTitle
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import com.dailyprogress.app.ui.writeDocument
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class EntryDetailActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onDelete: () -> Unit = {},             // 底部的“删除”：先问一句
    val onConfirmDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onOpenEntry: (Long) -> Unit = {},      // “可能相关”里的一条
    val onOpenArtifact: (Long) -> Unit = {},
    val onOpenConversation: (Long) -> Unit = {},
    val onFindRelated: () -> Unit = {},
    val onDiscuss: () -> Unit = {},            // 配置了 AI 才有
    val onConfigureAi: () -> Unit = {},
    val onOpenOrganize: () -> Unit = {},       // “整理”：先弹“整理成”
    val onPickType: (ArtifactType) -> Unit = {},
    val onTogglePick: (Long) -> Unit = {},
    val onStartOrganize: () -> Unit = {},
    val onCloseOrganize: () -> Unit = {},
)

@Composable
fun EntryDetailScreen(
    viewModel: EntryDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenArtifact: (Long) -> Unit,
    onOpenConversation: (Long) -> Unit,
    onFindRelated: () -> Unit,
    onDiscuss: () -> Unit,
    onOrganize: (ArtifactType, List<Long>) -> Unit,
    onConfigureAi: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    // 导出走系统的“新建文件”：不申请存储权限。用户取消了就什么都不做
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MARKDOWN)) { uri ->
        if (uri != null) scope.launch { writeDocument(context, uri) { viewModel.exportTo(it) } }
    }
    val entry = state.data?.entry

    EntryDetailContent(
        state = state,
        actions = EntryDetailActions(
            onBack = onBack,
            onEdit = onEdit,
            onExport = { entry?.let { launcher.launch(EntryMarkdown.fileName(it)) } },
            onDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::delete,
            onCancelDelete = viewModel::cancelDelete,
            onOpenEntry = onOpenEntry,
            onOpenArtifact = onOpenArtifact,
            onOpenConversation = onOpenConversation,
            onFindRelated = onFindRelated,
            onDiscuss = onDiscuss,
            onConfigureAi = onConfigureAi,
            onOpenOrganize = viewModel::openOrganize,
            onPickType = viewModel::pickType,
            onTogglePick = viewModel::togglePick,
            onStartOrganize = { viewModel.organizeRequest()?.let { (type, ids) -> onOrganize(type, ids) } },
            onCloseOrganize = viewModel::closeOrganize,
        ),
    )
}

private const val MARKDOWN = "text/markdown"
private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 记录详情：顶栏“记录”；一张卡片是记录自己（名字、什么时候建的什么时候改的、分类和标签、正文按纯文本原样）；
 * 下面一排：配置了 AI 是“讨论”“找相关记录”“整理”，没配置是“找相关记录”“配置 AI”；再依次是“可能相关”（本机匹配，够格的才有）、“成果 n”、“对话 n”（有才显示）；
 * 最下面一排编辑、导出、删除。
 * 记录不在了：中间一句“这条记录不在了”。
 */
@Composable
fun EntryDetailContent(state: EntryDetailUiState, actions: EntryDetailActions) {
    Scaffold(
        modifier = Modifier.testTag("page-entry-detail"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("记录", onBack = actions.onBack) },
    ) { padding ->
        val data = state.data
        if (data == null) {
            if (!state.loading) {
                Box(Modifier.fillMaxSize().padding(padding)) {
                    Text(
                        "这条记录不在了", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(Dimens.pagePadding),
                    )
                }
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = Dimens.pagePadding),
        ) {
            EntryCard(data, state.today)
            Spacer(Modifier.height(Dimens.cardGap))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.aiConfigured) {
                    // “找相关记录”字多：给它宽一点，窄屏加大字体也放得下
                    PillButton("讨论", actions.onDiscuss, Modifier.weight(1f).testTag("detail-discuss"), PillKind.TONAL)
                    PillButton("找相关记录", actions.onFindRelated, Modifier.weight(1.8f).testTag("detail-related"))
                    PillButton("整理", actions.onOpenOrganize, Modifier.weight(1f).testTag("detail-organize"))
                } else {
                    PillButton("找相关记录", actions.onFindRelated, Modifier.weight(1f).testTag("detail-related"))
                    PillButton("配置 AI", actions.onConfigureAi, Modifier.weight(1f).testTag("detail-configure-ai"))
                }
            }
            if (data.related.isNotEmpty()) {
                Section("可能相关", "本机匹配") {
                    data.related.forEachIndexed { index, related ->
                        if (index > 0) Divider()
                        RelatedRow(related.entry.id, EntryRules.displayName(related.entry.title, related.entry.content), related.hits, onClick = { actions.onOpenEntry(related.entry.id) })
                    }
                }
            }
            if (data.artifacts.isNotEmpty()) {
                Section("成果 ${data.artifacts.size}", null) {
                    data.artifacts.forEachIndexed { index, artifact ->
                        if (index > 0) Divider()
                        LinkRow(
                            "detail-artifact-${artifact.id}", artifact.title, "${artifact.type.label} · ${day(artifact.updatedAt, state.today)}",
                            onClick = { actions.onOpenArtifact(artifact.id) },
                        )
                    }
                }
            }
            if (data.conversations.isNotEmpty()) {
                Section("对话 ${data.conversations.size}", null) {
                    data.conversations.forEachIndexed { index, talk ->
                        if (index > 0) Divider()
                        LinkRow(
                            "detail-conversation-${talk.conversation.id}", talk.conversation.title,
                            "${day(talk.conversation.createdAt, state.today)} · ${talk.messageCount} 条消息",
                            onClick = { actions.onOpenConversation(talk.conversation.id) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("编辑", actions.onEdit, Modifier.weight(1f).testTag("detail-edit"))
                PillButton("导出", actions.onExport, Modifier.weight(1f).testTag("detail-export"))
                PillButton("删除", actions.onDelete, Modifier.weight(1f).testTag("detail-delete"), PillKind.DANGER)
            }
        }
    }
    if (state.confirmDelete) {
        ConfirmDialog(
            title = "删除这条记录？", text = "30 天内可以在回收站恢复。", confirmLabel = "删除",
            onConfirm = actions.onConfirmDelete, onDismiss = actions.onCancelDelete, destructive = true,
        )
    }
    state.organize?.let { sheet ->
        OrganizeSheet(sheet, actions.onPickType, actions.onTogglePick, actions.onStartOrganize, actions.onCloseOrganize)
    }
}

/**
 * “整理成”的弹层：六种成果类型一排小标签（单选，一开始是技术笔记）；可能相关的记录一行一条、带勾选框（可以多选，也可以一条不选）；
 * 最下面“开始整理”
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrganizeSheet(sheet: OrganizeState, onPickType: (ArtifactType) -> Unit, onTogglePick: (Long) -> Unit, onStart: () -> Unit, onDismiss: () -> Unit) {
    AppBottomSheet("整理成", onDismiss = onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ArtifactType.organizeTypes.forEach { type ->
                val on = type == sheet.type
                ChipButton(selected = on, onClick = { onPickType(type) }, modifier = Modifier.testTag("organize-type-${type.name}")) { ChipText(type.label, on) }
            }
        }
        if (sheet.related.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("可能相关", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            sheet.related.forEach { related ->
                val id = related.entry.id
                ListRow(
                    title = EntryRules.displayName(related.entry.title, related.entry.content),
                    circle = true,
                    state = if (id in sheet.picked) ItemState.DONE else null,
                    onCircleClick = { onTogglePick(id) },
                    onClick = { onTogglePick(id) },
                    modifier = Modifier.testTag("organize-pick-$id"),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PillButton("开始整理", onStart, Modifier.fillMaxWidth().testTag("organize-start"), PillKind.SOLID)
    }
}

/** 记录自己：名字、什么时候建的什么时候改的、分类（浅绿小标签）和标签（灰色小标签）、正文 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryCard(data: EntryDetailData, today: LocalDate) {
    val scheme = MaterialTheme.colorScheme
    val entry = data.entry
    val zone = ZoneId.systemDefault()
    val createdDay = entry.createdAt.atZone(zone).toLocalDate()
    val updatedDay = entry.updatedAt.atZone(zone).toLocalDate()
    AppCard(Modifier.fillMaxWidth()) {
        Text(EntryRules.displayName(entry.title, entry.content), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, modifier = Modifier.testTag("detail-name"))
        Spacer(Modifier.height(6.dp))
        Text(
            // 同一天改的只写时刻；不是同一天，更新时间前面带上日期
            "${day(createdDay, today)} ${CLOCK.format(entry.createdAt.atZone(zone))} 创建 · " +
                (if (updatedDay == createdDay) "" else "${day(updatedDay, today)} ") + "${CLOCK.format(entry.updatedAt.atZone(zone))} 更新",
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.testTag("detail-times"),
        )
        if (entry.category != null || entry.tags.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(Modifier.testTag("detail-chips"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                entry.category?.let { MiniTag(it) }
                entry.tags.forEach { GreyTag(it) }
            }
        }
        Spacer(Modifier.height(14.dp))
        // 纯文本，原样：不把正文里的井号、星号当成排版。可以长按选中复制
        SelectionContainer {
            Text(
                entry.content, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400), color = scheme.onSurface,
                modifier = Modifier.fillMaxWidth().testTag("detail-body"),
            )
        }
    }
}

/** 一个区块：小标题（右边可以带一行小字），下面一张卡片；卡片里的行之间一条细线 */
@Composable
private fun Section(title: String, trailing: String?, rows: @Composable () -> Unit) {
    Spacer(Modifier.height(Dimens.cardGap))
    SectionTitle(title, Modifier.padding(top = 4.dp), trailing = trailing)
    Spacer(Modifier.height(Dimens.cardGap))
    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) { rows() }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)

/** “可能相关”里的一行：那条记录的名字；下面是命中的地方；右边一个箭头 */
@Composable
private fun RelatedRow(id: Long, name: String, hits: EntryHits, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("related-$id")
            .heightIn(min = Dimens.listRowMinHeight).padding(horizontal = Dimens.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            HitTags(hits)
        }
        Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

/** 成果或者对话的一行：名字，下面一行小字，右边一个箭头 */
@Composable
private fun LinkRow(tag: String, title: String, line: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag)
            .heightIn(min = Dimens.listRowMinHeight).padding(horizontal = Dimens.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(line, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

private fun day(at: Instant, today: LocalDate): String = day(at.atZone(ZoneId.systemDefault()).toLocalDate(), today)
private fun day(date: LocalDate, today: LocalDate): String = Formatting.entryDate(date, today)
