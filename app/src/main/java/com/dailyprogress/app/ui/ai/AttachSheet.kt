package com.dailyprogress.app.ui.ai

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.stats.ItemState
import com.dailyprogress.app.domain.usecase.ai.AttachmentLabels
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RowTone
import com.dailyprogress.app.ui.components.SectionTitle
import java.time.LocalDate

/** 弹层里的一样执行统计：[picked] 是待发的里面有它；[attached] 是这次对话已经附带过那一天、那一段，不能再选 */
data class StatsOption(val item: ContextItem, val label: String, val picked: Boolean, val attached: Boolean)

/**
 * “附带”的弹层（设计 4.6）。[options] 是三样执行统计；[pending] 是待发的附带，和输入框上面的小标签是同一份；
 * [attachedEntries] 是这次对话已经附带过的记录；[full]：待发的加上已经附带的记录到了 5 条，别的记录不能再勾（执行统计不占这 5 条）
 */
data class AttachState(
    val options: List<StatsOption> = emptyList(),
    val query: String = "",
    val results: List<WorkspaceEntry> = emptyList(),
    val pending: List<ContextItem> = emptyList(),
    val attachedEntries: Set<Long> = emptySet(),
    val full: Boolean = false,
)

data class AttachActions(
    val onClose: () -> Unit = {},
    val onToggleStats: (ContextItem) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onToggleEntry: (Long) -> Unit = {},
    val onDone: () -> Unit = {},
)

private val STATS_TAGS = listOf("attach-stats-day", "attach-stats-week", "attach-stats-month")

/** 附带弹层：上面三样执行统计，下面搜记录、一行一条带勾选框，最下面“完成”。[today] 只是用来说“今天”是哪天 */
@Composable
fun AttachSheet(state: AttachState, actions: AttachActions, today: LocalDate) {
    val pendingEntries = state.pending.filterIsInstance<ContextItem.Entry>().map { it.id }.toSet()
    val note = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W400)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    AppBottomSheet("附带资料", onDismiss = actions.onClose) {
        SectionTitle("执行统计")
        Spacer(Modifier.height(4.dp))
        state.options.forEachIndexed { index, option ->
            PickRow(
                title = option.label, subtitle = span(option.item, today), picked = option.picked, attached = option.attached, locked = false,
                onToggle = { actions.onToggleStats(option.item) }, modifier = Modifier.testTag(STATS_TAGS.getOrElse(index) { "attach-stats-$index" }),
            )
        }
        Spacer(Modifier.height(16.dp))
        FormTextField(state.query, actions.onSearch, Modifier.testTag("attach-search"), placeholder = "搜索记录")
        if (state.full) {
            Text(
                "最多附带 ${ChatUseCases.MAX_ATTACHED_ENTRIES} 条记录", style = note, color = quiet,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp).testTag("attach-full"),
            )
        }
        Spacer(Modifier.height(6.dp))
        when {
            state.results.isEmpty() -> Text(
                if (state.query.isBlank()) "还没有记录" else "没有找到相关的记录", style = note, color = quiet,
                modifier = Modifier.padding(start = 4.dp, top = 10.dp),
            )
            else -> state.results.forEach { entry ->
                val attached = entry.id in state.attachedEntries
                val picked = entry.id in pendingEntries
                PickRow(
                    title = EntryRules.displayName(entry.title, entry.content),
                    subtitle = if (attached) "已附带" else null,
                    picked = picked, attached = attached,
                    // 满了以后没勾上的不能再勾；勾上的还能取消
                    locked = state.full && !picked,
                    onToggle = { actions.onToggleEntry(entry.id) },
                    modifier = Modifier.testTag("attach-entry-${entry.id}"),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PillButton("完成", actions.onDone, Modifier.fillMaxWidth().testTag("attach-done"), kind = PillKind.SOLID)
    }
}

/** 这一样统计管的是哪一天、哪一段：“今天”“12月21日–12月22日” */
private fun span(item: ContextItem, today: LocalDate): String = when (item) {
    is ContextItem.DayStats -> if (item.date == today) "今天" else Formatting.dateLabel(item.date)
    is ContextItem.PeriodStats -> Formatting.rangeLabel(DateRange(item.from, item.to))
    is ContextItem.Entry -> ""
}

/** 一行可以勾的资料：左边是状态圆，点了整行都是勾或取消。已经附带过的淡下去、不能再点；[locked] 是记录满了不能勾 */
@Composable
private fun PickRow(title: String, subtitle: String?, picked: Boolean, attached: Boolean, locked: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    ListRow(
        title = title, modifier = modifier, circle = true,
        state = if (picked) ItemState.DONE else null,
        tone = if (attached && !picked) RowTone.DONE else RowTone.NORMAL,
        subtitle = subtitle,
        enabled = !attached && !locked,
        onCircleClick = onToggle,
        onClick = onToggle,
    )
}

/** 附带清单：这次对话附带过的全部资料，一样一行。记录带字数和说明；一样都没有就说一声 */
@Composable
fun ManifestSheet(manifest: List<Attachment>, onDismiss: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    AppBottomSheet("附带清单", onDismiss = onDismiss, titleTag = "sheet-manifest") {
        if (manifest.isEmpty()) {
            Text(
                "这次对话没有附带资料", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W400),
                color = quiet, modifier = Modifier.padding(vertical = 12.dp).testTag("manifest-empty"),
            )
        }
        manifest.forEachIndexed { index, attachment ->
            ListRow(
                title = AttachmentLabels.manifestTag(attachment),
                subtitle = listOfNotNull(attachment.chars?.let { "$it 字" }, attachment.note).joinToString(" · ").ifEmpty { null },
                modifier = Modifier.testTag("manifest-$index"),
            )
        }
    }
}
