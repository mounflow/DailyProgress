package com.dailyprogress.app.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.workspace.EntryHits
import com.dailyprogress.app.domain.workspace.RelatedEntry
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.MiniTag
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class RelatedActions(
    val onBack: () -> Unit = {},
    val onToggle: (Long) -> Unit = {},
    val onOpenEntry: (Long) -> Unit = {},
    val onDiscussTogether: (List<Long>) -> Unit = {},   // 勾上的记录，按候选里的顺序
    val onConfigureAi: () -> Unit = {},
    val onConsent: () -> Unit = {},
    val onDeclineConsent: () -> Unit = {},
)

@Composable
fun RelatedScreen(
    viewModel: RelatedViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onDiscussTogether: (List<Long>) -> Unit,
    onConfigureAi: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RelatedContent(
        state,
        RelatedActions(
            onBack = onBack,
            onToggle = viewModel::toggle,
            onOpenEntry = onOpenEntry,
            onDiscussTogether = onDiscussTogether,
            onConfigureAi = onConfigureAi,
            onConsent = viewModel::onConsent,
            onDeclineConsent = viewModel::onDeclineConsent,
        ),
    )
}

/**
 * 找相关记录（设计文档 4.5）：顶栏“找相关记录”，下面一行小字说找到几条（用了 AI 关键词的再说一句）、最多一起讨论几条；
 * 正在用 AI 提取关键词、或者没提取出来，再下面一行说明；
 * 候选在一张卡片里一行一条——左边勾选框，中间标题和命中的地方，右边箭头；点行进那条记录，点勾选框是勾。
 * 没有候选：中间一句“没有找到相关的记录”。最下面一个胶囊：配置了 AI 是“一起讨论”（至少勾一条才能点），没配置是“配置 AI”。
 * 第一次用 AI 提取关键词前先问一句。
 */
@Composable
fun RelatedContent(state: RelatedUiState, actions: RelatedActions) {
    Scaffold(
        modifier = Modifier.testTag("page-related"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("找相关记录", onBack = actions.onBack) },
    ) { padding ->
        val candidates = state.result?.candidates.orEmpty()
        if (state.loading) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, bottom = Dimens.pagePadding),
        ) {
            Text(
                if (candidates.isEmpty()) "没有在本机找到相关的记录"
                else "找到 ${candidates.size} 条相关记录" +
                    (if (state.aiKeywords.isNotEmpty()) " · 用了 AI 提取的关键词" else "") +
                    " · 最多一起讨论 $RELATED_MAX_CHECKED 条",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp).testTag("related-header"),
            )
            val note = when {
                state.aiLoading -> "正在用 AI 提取关键词…"
                state.aiFailed -> "AI 关键词没有提取出来"
                else -> null
            }
            if (note != null) {
                Text(
                    note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp).testTag("related-ai-note"),
                )
            }
            if (candidates.isEmpty()) {
                Text(
                    "没有找到相关的记录", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 120.dp),
                )
            } else {
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    candidates.forEachIndexed { index, candidate ->
                        if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                        CandidateRow(
                            candidate,
                            checked = candidate.entry.id in state.checked,
                            checkable = candidate.entry.id in state.checked || !state.full,
                            onToggle = actions.onToggle,
                            onOpen = actions.onOpenEntry,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (state.aiConfigured) {
                val checked = candidates.map { it.entry.id }.filter { it in state.checked }
                PillButton(
                    "一起讨论", { actions.onDiscussTogether(checked) }, Modifier.fillMaxWidth().testTag("related-discuss"),
                    PillKind.SOLID, enabled = checked.isNotEmpty(),
                )
            } else {
                PillButton("配置 AI", actions.onConfigureAi, Modifier.fillMaxWidth().testTag("related-configure-ai"), PillKind.SOLID)
            }
        }
    }
    if (state.askConsent) {
        ConfirmDialog(
            title = "会把这条记录的前 2000 字发给 AI 提取关键词，不会发送其他记录。", text = "", confirmLabel = "继续",
            onConfirm = actions.onConsent, onDismiss = actions.onDeclineConsent,
            tag = "related-consent", confirmTag = "related-consent-continue", dismissTag = "related-consent-cancel",
        )
    }
}

/** 候选的一行。点行进那条记录；左边的勾选框自己是一个可勾的节点 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateRow(candidate: RelatedEntry, checked: Boolean, checkable: Boolean, onToggle: (Long) -> Unit, onOpen: (Long) -> Unit) {
    val entry = candidate.entry
    Row(
        Modifier.fillMaxWidth().clickable(onClick = { onOpen(entry.id) }).testTag("related-candidate-${entry.id}")
            .heightIn(min = 64.dp).padding(horizontal = Dimens.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickBox(checked, checkable, onToggle = { onToggle(entry.id) }, tag = "related-check-${entry.id}")
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                EntryRules.displayName(entry.title, entry.content), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("related-title-${entry.id}"),
            )
            if (!candidate.hits.isEmpty) {
                Spacer(Modifier.height(6.dp))
                HitTags(candidate.hits)
            }
        }
        Spacer(Modifier.width(8.dp))
        Chevron()
    }
}

/** 40dp 的圆角方框：勾上是主色底加一个对勾，没勾是一圈细边；不能勾的时候整块四成不透明 */
@Composable
private fun TickBox(checked: Boolean, enabled: Boolean, onToggle: () -> Unit, tag: String) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(40.dp).alpha(if (enabled) 1f else 0.4f).clip(shape)
            .background(if (checked) scheme.primary else Color.Transparent)
            .border(1.5.dp, if (checked) Color.Transparent else MaterialTheme.appColors.outlineSoft, shape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, interactionSource = remember { MutableInteractionSource() }, indication = ripple()) { onToggle() }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(22.dp))
    }
}

private val EntryHits.isEmpty: Boolean get() = tags.isEmpty() && category == null && terms.isEmpty() && keywords.isEmpty()

/** 命中的地方，各一个浅绿小标签：标签、分类、技术词、AI 给的关键词 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HitTags(hits: EntryHits, modifier: Modifier = Modifier) {
    if (hits.isEmpty) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        hits.tags.forEach { MiniTag("标签 · $it") }
        hits.category?.let { MiniTag("分类 · $it") }
        hits.terms.forEach { MiniTag("词 · $it") }
        hits.keywords.forEach { MiniTag("AI · $it") }
    }
}
