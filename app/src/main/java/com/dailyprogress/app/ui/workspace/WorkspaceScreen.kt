package com.dailyprogress.app.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.usecase.workspace.ArtifactRow
import com.dailyprogress.app.domain.usecase.workspace.EntryRow
import com.dailyprogress.app.domain.workspace.EntryFilters
import com.dailyprogress.app.domain.workspace.EntryMatcher
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppIcons
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ChoiceChips
import com.dailyprogress.app.ui.components.DatePickerField
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.GreyTag
import com.dailyprogress.app.ui.components.HighlightedText
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillFab
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.SegmentOption
import com.dailyprogress.app.ui.components.SegmentedControl
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate
import java.time.ZoneId

data class WorkspaceActions(
    val onTabChange: (WorkspaceTab) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onTypeChange: (ArtifactType?) -> Unit = {},
    val onFilterChange: (EntryFilters) -> Unit = {},
    val onOpenFilter: () -> Unit = {},
    val onCloseFilter: () -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onOpenEntry: (Long) -> Unit = {},
    val onOpenArtifact: (Long) -> Unit = {},
    val onNewEntry: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
fun WorkspaceScreen(
    viewModel: WorkspaceViewModel,
    onNewEntry: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenArtifact: (Long) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose { }
    }
    WorkspaceContent(
        state = state,
        actions = WorkspaceActions(
            onTabChange = viewModel::onTabChange,
            onQueryChange = viewModel::onQueryChange,
            onTypeChange = viewModel::setType,
            onFilterChange = viewModel::setFilter,
            onOpenFilter = viewModel::openFilter,
            onCloseFilter = viewModel::closeFilter,
            onClearFilters = viewModel::clearFilters,
            onOpenEntry = onOpenEntry,
            onOpenArtifact = onOpenArtifact,
            onNewEntry = onNewEntry,
            onOpenSettings = onOpenSettings,
        ),
    )
}

/**
 * 工作区首页：顶栏（齿轮进设置）；分段控件“记录 / 成果”；搜索一行（记录分页右边还有筛选按钮）；
 * 记录分页是一张卡片，一行一条记录；成果分页先是一排类型小标签，再是一张卡片；右下角绿色胶囊“记录”（只在记录分页）。
 * 记录分页的筛选弹层从下面弹出来。
 */
@Composable
fun WorkspaceContent(state: WorkspaceUiState, actions: WorkspaceActions) {
    val entries = state.tab == WorkspaceTab.ENTRIES
    Scaffold(
        modifier = Modifier.testTag("page-workspace"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar("工作区", actions = { RoundIconButton(Icons.Filled.Settings, "设置", actions.onOpenSettings) })
        },
        floatingActionButton = {
            // “记录”只属于记录分页；位置和计划页的“新建”一样
            if (entries) PillFab("记录", Icons.Filled.Edit, actions.onNewEntry, Modifier.testTag("workspace-new"))
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = Dimens.pagePadding)) {
            SegmentedControl(
                options = listOf(SegmentOption("记录", "workspace-tab-entries"), SegmentOption("成果", "workspace-tab-artifacts")),
                selected = if (entries) 0 else 1,
                onSelect = { actions.onTabChange(if (it == 0) WorkspaceTab.ENTRIES else WorkspaceTab.ARTIFACTS) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Dimens.cardGap))
            SearchRow(
                query = state.query,
                placeholder = if (entries) "搜索标题、正文、标签、分类" else "搜索成果",
                onQuery = actions.onQueryChange,
                // null：这个分页没有筛选按钮
                filterOn = if (entries) !state.filters.isEmpty else null,
                onOpenFilter = actions.onOpenFilter,
            )
            Spacer(Modifier.height(Dimens.cardGap))
            // 卡片有多高就多高，最高到右下角按钮上面；列表在卡片里面滚
            Box(Modifier.weight(1f, fill = false)) {
                when (state.tab) {
                    WorkspaceTab.ENTRIES -> EntriesPane(state, actions)
                    WorkspaceTab.ARTIFACTS -> ArtifactsPane(state, actions)
                }
            }
            Spacer(Modifier.height(76.dp))
        }
    }
    if (state.filterOpen) FilterSheet(state, actions)
}


/** 搜索框加（记录分页的）筛选按钮。有筛选条件时按钮右上角有一个绿色圆点；关键词不算 */
@Composable
private fun SearchRow(query: String, placeholder: String, onQuery: (String) -> Unit, filterOn: Boolean?, onOpenFilter: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FormTextField(
            query, onQuery, Modifier.weight(1f).testTag("workspace-search"),
            placeholder = placeholder, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        if (filterOn != null) {
            Spacer(Modifier.width(8.dp))
            Box {
                RoundIconButton(AppIcons.FilterList, "筛选", onOpenFilter, Modifier.testTag("workspace-filter"))
                if (filterOn) {
                    // 压在白色圆钮的右上沿上
                    Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 6.dp).size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("workspace-filter-on"))
                }
            }
        }
    }
}

/** 成果分页：类型小标签一行（横着滑）；下面是卡片，或者空状态 */
@Composable
private fun ArtifactsPane(state: WorkspaceUiState, actions: WorkspaceActions) {
    if (!state.loaded) return
    Column(Modifier.fillMaxWidth()) {
        TypeChips(state.type, actions.onTypeChange)
        Spacer(Modifier.height(Dimens.cardGap))
        when {
            state.artifactTotal == 0 -> EmptyState("还没有成果。和 AI 讨论或整理后的内容可以存成成果。", null, null, Modifier.weight(1f))
            state.artifacts.isEmpty() -> EmptyState("没有找到匹配的记录", "清除筛选", actions.onClearFilters, Modifier.weight(1f))
            else -> ArtifactCard(state, actions)
        }
    }
}

/** “全部”加八种类型，横着滑。选中的那个是浅绿的；点“全部”回到全部 */
@Composable
private fun TypeChips(type: ArtifactType?, onTypeChange: (ArtifactType?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("artifact-types")) {
        ChoiceChips(
            options = listOf(ALL_TYPES) + ArtifactType.entries.map { it.label },
            selected = setOf(type?.label ?: ALL_TYPES),
            onToggle = { label -> onTypeChange(ArtifactType.entries.firstOrNull { it.label == label }) },
            tagFor = { label -> "artifact-type-" + (ArtifactType.entries.firstOrNull { it.label == label }?.name ?: "ALL") },
        )
    }
}

private const val ALL_TYPES = "全部"

@Composable
private fun ArtifactCard(state: WorkspaceUiState, actions: WorkspaceActions) {
    AppCard(Modifier.fillMaxWidth().testTag("artifact-list"), contentPadding = PaddingValues(0.dp)) {
        LazyColumn(Modifier.fillMaxWidth()) {
            itemsIndexed(state.artifacts, key = { _, row -> row.artifact.id }) { index, row ->
                if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                ArtifactRowItem(row, state.today, onClick = { actions.onOpenArtifact(row.artifact.id) })
            }
        }
    }
}

/** 一条成果：标题（一行）；小字“类型 · 保存日期”；有来源记录时再一行“来源 n 条记录”；右边一个箭头 */
@Composable
private fun ArtifactRowItem(row: ArtifactRow, today: LocalDate, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val artifact = row.artifact
    val date = remember(artifact.updatedAt, today) {
        Formatting.entryDate(artifact.updatedAt.atZone(ZoneId.systemDefault()).toLocalDate(), today)
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("artifact-row-${artifact.id}")
            .heightIn(min = Dimens.listRowMinHeight).padding(horizontal = Dimens.listRowPaddingH, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(artifact.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text("${artifact.type.label} · $date", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            if (row.sourceCount > 0) {
                Spacer(Modifier.height(2.dp))
                Text("来源 ${row.sourceCount} 条记录", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.height(16.dp))
    }
}

/**
 * 记录分页的筛选弹层：分类单选（第一个是“全部”）、标签多选、创建日期的起止；最下面“清除筛选”和“完成”。
 * 这里不存自己的状态：每点一下就把新的筛选条件交给外面，弹层显示的是外面给回来的。
 */
@Composable
private fun FilterSheet(state: WorkspaceUiState, actions: WorkspaceActions) {
    val scheme = MaterialTheme.colorScheme
    val filters = state.filters
    val change: (EntryFilters) -> Unit = actions.onFilterChange
    AppBottomSheet("筛选", onDismiss = actions.onCloseFilter, titleTag = "filter-title") {
        Text("分类", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        ChoiceChips(
            options = listOf(ALL_TYPES) + state.categories,
            selected = setOf(filters.category ?: ALL_TYPES),
            onToggle = { name -> change(filters.copy(category = if (name == ALL_TYPES) null else name)) },
            modifier = Modifier.fillMaxWidth(),
            tagFor = { "filter-category-$it" },
        )
        Spacer(Modifier.height(14.dp))
        Text("标签", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        if (state.tags.isEmpty()) {
            Text("还没有标签。记一条的时候可以给它加标签。", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        } else {
            ChoiceChips(
                options = state.tags,
                selected = filters.tags,
                onToggle = { name -> change(filters.copy(tags = if (name in filters.tags) filters.tags - name else filters.tags + name)) },
                modifier = Modifier.fillMaxWidth(),
                tagFor = { "filter-tag-$it" },
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("创建日期", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("开始", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                DatePickerField(filters.from, { change(filters.copy(from = it)) }, tagBase = "filter-from", clearable = true)
            }
            Column(Modifier.weight(1f)) {
                Text("结束", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                DatePickerField(filters.to, { change(filters.copy(to = it)) }, tagBase = "filter-to", clearable = true)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("清除筛选", actions.onClearFilters, Modifier.weight(1f).testTag("filter-clear"))
            PillButton("完成", actions.onCloseFilter, Modifier.weight(1f).testTag("filter-done"), PillKind.SOLID)
        }
    }
}

@Composable
private fun EntriesPane(state: WorkspaceUiState, actions: WorkspaceActions) {
    if (!state.loaded) return
    when {
        state.total == 0 -> EmptyState("还没有记录。想到什么，随手记一条。", "记一条", actions.onNewEntry, Modifier.fillMaxSize())
        state.rows.isEmpty() -> EmptyState("没有找到匹配的记录", "清除筛选", actions.onClearFilters, Modifier.fillMaxSize())
        else -> EntryCard(state, actions)
    }
}

/** 一张卡片，里面一行一条记录，行之间一条细线 */
@Composable
private fun EntryCard(state: WorkspaceUiState, actions: WorkspaceActions) {
    val terms = EntryMatcher.splitQuery(state.query)
    AppCard(Modifier.fillMaxWidth().testTag("workspace-list"), contentPadding = PaddingValues(0.dp)) {
        LazyColumn(Modifier.fillMaxWidth()) {
            itemsIndexed(state.rows, key = { _, row -> row.entry.id }) { index, row ->
                if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                EntryRowItem(row, terms, state.today, onClick = { actions.onOpenEntry(row.entry.id) })
            }
        }
    }
}

/**
 * 一条记录：名字（一行）；摘要（正文前两行）；下面一行是分类、标签（多了横向滑动）和靠右的日期；
 * 右上角是“成果 n”。搜索命中的字加粗变绿。
 */
@Composable
private fun EntryRowItem(row: EntryRow, terms: List<String>, today: LocalDate, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val id = row.entry.id
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("entry-row-$id")
            .heightIn(min = Dimens.listRowMinHeight).padding(horizontal = Dimens.listRowPaddingH, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            HighlightedText(
                row.name, EntryMatcher.highlight(row.name, terms), Modifier.fillMaxWidth().testTag("entry-name-$id"),
                style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (row.excerpt.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                HighlightedText(
                    row.excerpt, EntryMatcher.highlight(row.excerpt, terms), Modifier.fillMaxWidth().testTag("entry-excerpt-$id"),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W400), color = scheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            MetaLine(row, today)
        }
        if (row.artifactCount > 0) {
            Spacer(Modifier.width(6.dp))
            // 和名字的底线对齐，不是和它的上沿
            Text(
                "成果 ${row.artifactCount}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W700), color = scheme.primary,
                maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline().testTag("entry-artifacts-$id"),
            )
        }
    }
}

/**
 * 名字下面那一行：分类（绿色小字）、标签（灰色小标签，放不下就横向滑动）、日期（靠右）。
 * 日期永远完整；分类最多占标签前面的六成地方，放不下用省略号。
 */
@Composable
private fun MetaLine(row: EntryRow, today: LocalDate) {
    val scheme = MaterialTheme.colorScheme
    val date = remember(row.entry.createdAt, today) {
        Formatting.entryDate(row.entry.createdAt.atZone(ZoneId.systemDefault()).toLocalDate(), today)
    }
    val dateStyle = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val entry = row.entry
    BoxWithConstraints {
        val dateWidth = measurer.measure(AnnotatedString(date), style = dateStyle, softWrap = false, maxLines = 1).size.width.let { with(LocalDensity.current) { it.toDp() } }
        val free = maxWidth - dateWidth - 8.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.widthIn(max = free), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                entry.category?.let {
                    Text(
                        it, style = MaterialTheme.typography.labelMedium, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = if (entry.tags.isEmpty()) free else free * 0.6f),
                    )
                }
                if (entry.tags.isNotEmpty()) {
                    TagStrip(entry.tags, Modifier.weight(1f, fill = false).testTag("entry-tags-${entry.id}"), fadeTag = "entry-tags-fade-${entry.id}")
                }
            }
            Spacer(Modifier.weight(1f))
            Text(date, style = dateStyle, color = scheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
    }
}

/** 标签横着排，放不下可以滑动。右边被切到的地方淡出到卡片底色：看得出后面还有，也不是半个小标签硬生生断在那里 */
@Composable
private fun TagStrip(tags: List<String>, modifier: Modifier = Modifier, fadeTag: String) {
    val card = MaterialTheme.appColors.card
    val scroll = rememberScrollState()
    Box(modifier) {
        Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(4.dp)) { tags.forEach { GreyTag(it) } }
        // maxValue 要等第一次排版以后才知道：排完了会重新组一遍。
        // 列表里的行高度没有上限，“占满高度”在这里不管用：先跟外面这一块一样大，再在最右边放 20dp
        if (scroll.maxValue > 0) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(20.dp)
                        .background(Brush.horizontalGradient(0f to card.copy(alpha = 0f), 1f to card))
                        .testTag(fadeTag),
                )
            }
        }
    }
}
