package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.model.statusOn
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.StatsText
import com.dailyprogress.app.model.ToolArgs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * AI 的数据引擎：把数据库里的全部数据交给模型查询，并允许它修改「近日」（今天和之前 6 天）的数据。
 *
 * - 读工具：执行统计、计划（含阶段目标）、搜索记录（SQLite LIKE + 匹配规则）、读记录、临时任务、成果。
 * - 写工具：新建/编辑/移到回收站记录、记录/清除计划进度、加任务、改任务完成状态——都必须先经用户确认，
 *   而且只能动最近 7 天（含今天）的数据。
 * - [overview] 每次请求自动带上，是给模型的当前数据概览（不占附带记录的名额）。
 */
class DataEngine(
    private val workspace: WorkspaceRepository,
    private val plans: PlanRepository,
    private val tasks: TaskRepository,
    private val progress: ProgressRepository,
    private val artifacts: ArtifactRepository,
    private val clock: Clock,
) {
    private fun today(): LocalDate = LocalDate.now(clock)

    /** 能修改的最早日期：今天和之前 6 天 */
    private fun windowStart(): LocalDate = today().minusDays((RECENT_DAYS - 1).toLong())

    private fun inWindow(date: LocalDate): Boolean = !date.isBefore(windowStart()) && !date.isAfter(today())

    // ---------- 概览 ----------

    suspend fun overview(): List<String> {
        val today = today()
        val histories = plans.observeHistories().first()
        val allTasks = tasks.observeTasks().first()
        val day = StatsCalculator.dayStats(today, today, histories, allTasks)
        val week = StatsCalculator.periodStats(today.minusDays((RECENT_DAYS - 1).toLong()), today, today, histories, allTasks)
        val lines = ArrayList<String>()
        lines += "今天是 $today（${weekday(today)}）；可以查询全部数据，只能修改 $today 和之前 ${RECENT_DAYS - 1} 天（${windowStart()} 起）的数据；用户要求修改时直接调用工具，应用会在执行前让用户确认。"
        if (histories.isEmpty()) lines += "计划：还没有计划。"
        else {
            lines += "计划（${histories.size} 个）："
            histories.forEach { lines += planLine(it, today) }
        }
        lines += "今天的执行统计：" + StatsText.day(day).joinToString("；")
        val rate = StatsCalculator.completionRate(week.due, week.done)
        lines += "最近 ${RECENT_DAYS} 天：应做 ${week.due}，已完成 ${week.done}" + (rate?.let { "，完成率 $it%" } ?: "")
        val todayTasks = allTasks.filter { it.date == today }
        lines += if (todayTasks.isEmpty()) "今天的临时任务：没有" else "今天的临时任务：" + todayTasks.joinToString("；") { "#${it.id}「${it.title}」" + if (it.doneAt != null) "已完成" else "未完成" }
        val entries = workspace.observeEntries().first()
        lines += "记录：共 ${entries.size} 条" + if (entries.isEmpty()) "。" else "，最近的：" + entries.take(OVERVIEW_ENTRIES).joinToString("；") { entry ->
            "#${entry.id} ${dayOf(entry)}「${EntryRules.displayName(entry.title, entry.content)}」"
        }
        val arts = artifacts.observeArtifacts().first()
        lines += if (arts.isEmpty()) "成果：还没有。" else "成果：共 ${arts.size} 条，最近的：" + arts.take(5).joinToString("；") { "#${it.id} ${it.createdAt.atZone(clock.zone).toLocalDate()}「${it.title}」" }
        return lines
    }

    private fun dayOf(entry: WorkspaceEntry): LocalDate = entry.createdAt.atZone(clock.zone).toLocalDate()

    private fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }

    private fun planLine(history: com.dailyprogress.app.domain.model.PlanHistory, today: LocalDate): String {
        val plan = history.plan
        val c = plan.config
        val end = c.endDate?.let { "，截止 $it" } ?: ""
        val stage = StatsCalculator.stageGoal(history, today)?.let { "，阶段进度 ${fmt(it.done)}/${fmt(it.target)}" } ?: ""
        return "#${plan.id}「${plan.title}」${statusLabel(plan.statusOn(today))}，${scheduleLabel(c)}，${valueLabel(c)}$end$stage"
    }

    private fun statusLabel(status: PlanStatus): String = when (status) {
        PlanStatus.ACTIVE -> "进行中"; PlanStatus.PAUSED -> "已暂停"; PlanStatus.ENDED -> "已结束"
    }

    private fun scheduleLabel(c: PlanConfig): String = when (c.scheduleType) {
        ScheduleType.DAILY -> "每天"
        ScheduleType.WEEKLY_DAYS -> "每周 " + c.weekDays.sortedBy { it.value }.joinToString("、") { weekdayOf(it.value) }
        ScheduleType.WEEKLY_TIMES -> "每周 ${c.timesPerWeek ?: "?"} 次"
    }

    private fun weekdayOf(n: Int): String = if (n in 1..7) weekday(LocalDate.of(2024, 1, n).let { it }) else "$n"
    private fun valueLabel(c: PlanConfig): String = when (c.valueType) {
        ValueType.NONE -> "仅打卡"
        ValueType.COUNT -> "数量" + (c.unit?.let { "（$it）" } ?: "") + (c.targetValue?.let { "，每次 ${fmt(it)}" } ?: "")
        ValueType.DURATION -> "时长" + (c.targetValue?.let { "，每次 ${fmt(it)} 分钟" } ?: "")
    }

    private fun fmt(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    // ---------- 工具 ----------

    val tools: List<ToolSpec> = listOf(
        ToolSpec(
            "query_stats", "查询某段日期（含首尾）的执行统计：应做、完成、每个计划的情况；同一天给出当天应做项明细。",
            """{"type":"object","properties":{"from":{"type":"string","description":"开始日期 YYYY-MM-DD"},"to":{"type":"string","description":"结束日期 YYYY-MM-DD，和 from 相同就是一天"}},"required":["from","to"]}""",
        ),
        ToolSpec(
            "list_plans", "列出全部计划：状态、排期、记录方式、截止日期、阶段目标进度。",
            """{"type":"object","properties":{}}""",
        ),
        ToolSpec(
            "search_entries", "搜索全部记录（标题、正文、分类、标签，所有关键词都要出现，不含回收站），可按创建日期筛，新的在前。",
            """{"type":"object","properties":{"query":{"type":"string","description":"搜索词，多个词用空格隔开；空字符串表示按时间列最近的记录"},"from":{"type":"string","description":"可选，最早创建日期 YYYY-MM-DD"},"to":{"type":"string","description":"可选，最晚创建日期 YYYY-MM-DD"},"limit":{"type":"integer","description":"最多返回几条，默认 10，最多 30"}},"required":["query"]}""",
        ),
        ToolSpec(
            "read_entry", "读一条记录的完整正文（最多 8000 字）和它的分类、标签、创建的成果。",
            """{"type":"object","properties":{"id":{"type":"integer","description":"记录编号"}},"required":["id"]}""",
        ),
        ToolSpec(
            "list_tasks", "列出某段日期里的临时任务（含是否完成）。不传日期就是今天。",
            """{"type":"object","properties":{"from":{"type":"string","description":"开始日期 YYYY-MM-DD"},"to":{"type":"string","description":"结束日期 YYYY-MM-DD"}}}""",
        ),
        ToolSpec(
            "list_artifacts", "列出成果（AI 整理、复盘保存下来的内容），可按标题/正文关键词筛，新的在前。",
            """{"type":"object","properties":{"query":{"type":"string","description":"可选关键词"},"limit":{"type":"integer","description":"最多几条，默认 10，最多 30"}}}""",
        ),
        ToolSpec(
            "read_artifact", "读一份成果的完整内容。",
            """{"type":"object","properties":{"id":{"type":"integer","description":"成果编号"}},"required":["id"]}""",
        ),
        ToolSpec(
            "save_entry", "新建一条记录（日期是现在）。应用会在保存前让用户确认。",
            """{"type":"object","properties":{"title":{"type":"string","description":"标题，可省"},"content":{"type":"string","description":"正文"},"category":{"type":"string","description":"分类，可省"},"tags":{"type":"array","items":{"type":"string"},"description":"标签，可省"}},"required":["content"]}""",
        ),
        ToolSpec(
            "edit_entry", "修改一条最近 7 天内创建的记录，只改传了的字段。应用会在修改前让用户确认。",
            """{"type":"object","properties":{"id":{"type":"integer","description":"记录编号"},"title":{"type":"string"},"content":{"type":"string"},"category":{"type":"string"},"tags":{"type":"array","items":{"type":"string"}}},"required":["id"]}""",
        ),
        ToolSpec(
            "trash_entry", "把一条最近 7 天内创建的记录移到回收站（可在回收站恢复）。应用会在删除前让用户确认。",
            """{"type":"object","properties":{"id":{"type":"integer","description":"记录编号"}},"required":["id"]}""",
        ),
        ToolSpec(
            "record_progress", "给某个计划在某天（默认今天，只能是最近 7 天内）记录进度、打卡，或者清除该天记录。应用会在记录前让用户确认。",
            """{"type":"object","properties":{"planId":{"type":"integer","description":"计划编号"},"date":{"type":"string","description":"日期 YYYY-MM-DD，可省默认为今天"},"value":{"type":"number","description":"记录的数量或时长；仅打卡的计划不传"},"clear":{"type":"boolean","description":"true 表示清除这一天的记录"}},"required":["planId"]}""",
        ),
        ToolSpec(
            "add_task", "在某天（默认今天，只能是最近 7 天内）加一个临时任务。应用会在添加前让用户确认。",
            """{"type":"object","properties":{"title":{"type":"string","description":"任务内容"},"date":{"type":"string","description":"日期 YYYY-MM-DD，可省默认为今天"}},"required":["title"]}""",
        ),
        ToolSpec(
            "set_task_done", "把最近 7 天内的一个临时任务标为已完成或未完成。应用会在修改前让用户确认。",
            """{"type":"object","properties":{"taskId":{"type":"integer","description":"任务编号"},"done":{"type":"boolean","description":"true 完成，false 未完成"}},"required":["taskId","done"]}""",
        ),
    )

    /** 执行一个工具调用。[confirm] 对写操作先问用户，返回 false 就什么也不改 */
    suspend fun execute(call: ToolCall, confirm: suspend (String) -> Boolean): String {
        val args = ToolArgs.parse(call.arguments) ?: return "参数不是合法的 JSON 对象。"
        return try {
            when (call.name) {
                "query_stats" -> queryStats(args)
                "list_plans" -> listPlans()
                "search_entries" -> searchEntries(args)
                "read_entry" -> readEntry(args)
                "list_tasks" -> listTasks(args)
                "list_artifacts" -> listArtifacts(args)
                "read_artifact" -> readArtifact(args)
                "save_entry" -> saveEntry(args, confirm)
                "edit_entry" -> editEntry(args, confirm)
                "trash_entry" -> trashEntry(args, confirm)
                "record_progress" -> recordProgress(args, confirm)
                "add_task" -> addTask(args, confirm)
                "set_task_done" -> setTaskDone(args, confirm)
                else -> "没有这个工具：${call.name}"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "执行失败：" + (e.message ?: e.javaClass.simpleName)
        }
    }

    // ---------- 读 ----------

    private suspend fun queryStats(args: ToolArgs): String {
        val from = dateArg(args.text("from")) ?: return "日期格式不对，用 YYYY-MM-DD。"
        val to = dateArg(args.text("to")) ?: return "日期格式不对，用 YYYY-MM-DD。"
        if (to.isBefore(from)) return "结束日期不能早于开始日期。"
        if (ChronoUnit.DAYS.between(from, to) > 366) return "一次最多查 366 天。"
        val today = today()
        val histories = plans.observeHistories().first()
        val allTasks = tasks.observeTasks().first()
        val text = if (from == to) {
            StatsText.day(StatsCalculator.dayStats(from, today, histories, allTasks)).joinToString("\n")
        } else {
            val stats = StatsCalculator.periodStats(from, to, today, histories, allTasks)
            val lines = StatsText.period(stats).toMutableList()
            val previous = StatsCalculator.periodStats(from.minusDays(ChronoUnit.DAYS.between(from, to) + 1), from.minusDays(1), today, histories, allTasks)
            StatsCalculator.completionRate(previous.due, previous.done)?.let { lines += "上一周期总体完成率：$it%" }
            lines.joinToString("\n")
        }
        return "执行统计 $from 至 $to：\n$text"
    }

    private suspend fun listPlans(): String {
        val today = today()
        val histories = plans.observeHistories().first()
        if (histories.isEmpty()) return "还没有计划。"
        return histories.joinToString("\n\n") { history ->
            val plan = history.plan
            val c = plan.config
            val goal = StatsCalculator.stageGoal(history, today)
            buildString {
                append("#").append(plan.id).append("「").append(plan.title).append("」").append(statusLabel(plan.statusOn(today)))
                append("，").append(scheduleLabel(c)).append("，").append(valueLabel(c))
                append("，开始 ").append(plan.startDate)
                c.endDate?.let { append("，截止 ").append(it) }
                if (goal != null) {
                    append("；阶段目标：到 ").append(goal.endDate).append(" 累计 ").append(fmt(goal.done)).append("/").append(fmt(goal.target))
                    append("，已过 ").append(goal.elapsedDays).append("/").append(goal.totalDays).append(" 天")
                }
            }
        }
    }

    private suspend fun searchEntries(args: ToolArgs): String {
        val query = args.text("query").orEmpty()
        val from = args.text("from")?.let { dateArg(it) ?: return "from 日期格式不对，用 YYYY-MM-DD。" }
        val to = args.text("to")?.let { dateArg(it) ?: return "to 日期格式不对，用 YYYY-MM-DD。" }
        val limit = (args.long("limit")?.toInt() ?: 10).coerceIn(1, 30)
        val found = workspace.search(query, from, to, limit)
        if (found.isEmpty()) return "没有找到符合条件的记录。"
        return "找到 ${found.size} 条：\n" + found.joinToString("\n") { entryLine(it) }
    }

    private fun entryLine(entry: WorkspaceEntry): String = buildString {
        append("#").append(entry.id).append(" ").append(dayOf(entry))
        append("「").append(EntryRules.displayName(entry.title, entry.content)).append("」")
        entry.category?.let { append(" 分类：").append(it) }
        if (entry.tags.isNotEmpty()) append(" 标签：").append(entry.tags.joinToString("、"))
        append(" ｜ ").append(entry.content.replace('\n', ' ').take(80))
    }

    private suspend fun readEntry(args: ToolArgs): String {
        val id = args.long("id") ?: return "缺少记录编号 id。"
        val entry = workspace.get(id) ?: return "没有编号为 $id 的记录。"
        if (entry.deletedAt != null) return "记录 #$id 在回收站里。"
        val arts = artifacts.observeArtifacts().first().filter { id in it.sourceEntryIds }
        return buildString {
            append("记录 #").append(entry.id).append("，创建于 ").append(dayOf(entry))
            entry.title?.let { append("，标题：").append(it) }
            entry.category?.let { append("，分类：").append(it) }
            if (entry.tags.isNotEmpty()) append("，标签：").append(entry.tags.joinToString("、"))
            if (arts.isNotEmpty()) append("，相关成果：").append(arts.joinToString("、") { "#${it.id}「${it.title}」" })
            append("\n").append(truncate(entry.content, 8000))
        }
    }

    private suspend fun listTasks(args: ToolArgs): String {
        val today = today()
        val from = args.text("from")?.let { dateArg(it) ?: return "from 日期格式不对，用 YYYY-MM-DD。" } ?: today
        val to = args.text("to")?.let { dateArg(it) ?: return "to 日期格式不对，用 YYYY-MM-DD。" } ?: from
        if (to.isBefore(from)) return "结束日期不能早于开始日期。"
        val found = tasks.observeTasks().first().filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
        if (found.isEmpty()) return "$from 至 $to 没有临时任务。"
        return found.joinToString("\n") { "#${it.id} ${it.date} 「${it.title}」" + if (it.doneAt != null) "已完成" else "未完成" }
    }

    private suspend fun listArtifacts(args: ToolArgs): String {
        val query = args.text("query")?.lowercase()
        val limit = (args.long("limit")?.toInt() ?: 10).coerceIn(1, 30)
        val all = artifacts.observeArtifacts().first()
        val found = all.filter { query == null || it.title.lowercase().contains(query) || it.content.lowercase().contains(query) }.take(limit)
        if (found.isEmpty()) return "没有找到成果。"
        return found.joinToString("\n") { art ->
            val day = art.createdAt.atZone(clock.zone).toLocalDate()
            "#${art.id} $day ${art.type.label}「${art.title}」｜${art.content.replace('\n', ' ').take(80)}"
        }
    }

    private suspend fun readArtifact(args: ToolArgs): String {
        val id = args.long("id") ?: return "缺少成果编号 id。"
        val art = artifacts.get(id) ?: return "没有编号为 $id 的成果。"
        if (art.deletedAt != null) return "成果 #$id 在回收站里。"
        val day = art.createdAt.atZone(clock.zone).toLocalDate()
        return "成果 #${art.id}，$day，${art.type.label}，标题：${art.title}\n" + truncate(art.content, 6000)
    }

    // ---------- 写（近日 + 用户确认） ----------

    private suspend fun saveEntry(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val content = args.text("content") ?: return "缺少正文 content。"
        if (EntryRules.problem(content) != null) return "正文不能为空。"
        val title = args.text("title")?.let { EntryRules.cleanLine(EntryRules.limit(it, EntryRules.MAX_TITLE)) }
        val category = args.text("category")?.let { EntryRules.cleanLine(EntryRules.limit(it, EntryRules.MAX_CATEGORY)) }
        val tags = EntryRules.cleanTags(args.list("tags").orEmpty().map { EntryRules.limit(it, EntryRules.MAX_TAG_LENGTH) })
        val contentCut = EntryRules.limit(content, EntryRules.MAX_CONTENT)
        val shown = title ?: EntryRules.displayName(null, contentCut)
        val ask = "新建一条今天的记录「$shown」：\n" + truncate(contentCut, 120)
        if (!confirm(ask)) return DENIED
        val now = clock.instant()
        val id = workspace.save(WorkspaceEntry(title = title, content = contentCut, category = category, tags = tags, createdAt = now, updatedAt = now))
        return "已新建记录 #$id。"
    }

    private suspend fun editEntry(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val id = args.long("id") ?: return "缺少记录编号 id。"
        val entry = workspace.get(id) ?: return "没有编号为 $id 的记录。"
        if (entry.deletedAt != null) return "记录 #$id 在回收站里。"
        val day = dayOf(entry)
        if (!inWindow(day)) return "只能修改最近 $RECENT_DAYS 天（${windowStart()} 起）创建的记录；#$id 创建于 $day，不能改。"
        val titleArg = args.text("title")
        val contentArg = args.text("content")
        val categoryArg = args.text("category")
        val tagsArg = args.list("tags")
        if (titleArg == null && contentArg == null && categoryArg == null && tagsArg == null) return "没有要修改的字段。"
        val newContent = contentArg?.let { EntryRules.limit(it, EntryRules.MAX_CONTENT) } ?: entry.content
        if (EntryRules.problem(newContent) != null) return "正文不能为空。"
        val newTitle = titleArg?.let { EntryRules.cleanLine(EntryRules.limit(it, EntryRules.MAX_TITLE)) } ?: entry.title
        val newCategory = categoryArg?.let { EntryRules.cleanLine(EntryRules.limit(it, EntryRules.MAX_CATEGORY)) } ?: entry.category
        val newTags = tagsArg?.let { EntryRules.cleanTags(it.map { t -> EntryRules.limit(t, EntryRules.MAX_TAG_LENGTH) }) } ?: entry.tags
        val ask = buildString {
            append("修改记录 #").append(id).append("「").append(EntryRules.displayName(entry.title, entry.content)).append("」")
            val changes = ArrayList<String>()
            if (titleArg != null) changes += "标题改为「${newTitle ?: ""}」"
            if (contentArg != null) changes += "正文改为：" + truncate(newContent, 120)
            if (categoryArg != null) changes += "分类改为「${newCategory ?: ""}」"
            if (tagsArg != null) changes += "标签改为「${newTags.joinToString("、")}」"
            append("：").append(changes.joinToString("；"))
        }
        if (!confirm(ask)) return DENIED
        workspace.save(entry.copy(title = newTitle, content = newContent, category = newCategory, tags = newTags))
        return "已修改记录 #$id。"
    }

    private suspend fun trashEntry(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val id = args.long("id") ?: return "缺少记录编号 id。"
        val entry = workspace.get(id) ?: return "没有编号为 $id 的记录。"
        if (entry.deletedAt != null) return "记录 #$id 已经在回收站里了。"
        val day = dayOf(entry)
        if (!inWindow(day)) return "只能删除最近 $RECENT_DAYS 天创建的记录；#$id 创建于 $day，不能删。"
        if (!confirm("把记录 #$id「${EntryRules.displayName(entry.title, entry.content)}」移到回收站？（可在回收站恢复）")) return DENIED
        workspace.moveToTrash(id)
        return "已把记录 #$id 移到回收站。"
    }

    private suspend fun recordProgress(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val planId = args.long("planId") ?: return "缺少计划编号 planId。"
        val plan = plans.get(planId) ?: return "没有编号为 $planId 的计划。"
        val date = args.text("date")?.let { dateArg(it) ?: return "日期格式不对，用 YYYY-MM-DD。" } ?: today()
        if (!inWindow(date)) return "只能修改最近 $RECENT_DAYS 天（${windowStart()} 至 ${today()}）的数据，$date 不在范围内。"
        val clear = args.bool("clear") == true
        val value = args.double("value")
        val c = plan.config
        val ask: String
        if (clear) {
            ask = "清除计划 #$planId「${plan.title}」在 $date 的记录。"
        } else if (value != null) {
            if (c.valueType == ValueType.NONE) return "计划「${plan.title}」是仅打卡的计划，不能记数量或时长。"
            if (value <= 0) return "记录值必须大于 0。"
            val unit = if (c.valueType == ValueType.DURATION) "分钟" else c.unit.orEmpty()
            ask = "给计划 #$planId「${plan.title}」在 $date 记录 ${fmt(value)}$unit。"
        } else {
            ask = "给计划 #$planId「${plan.title}」在 $date 打卡。"
        }
        if (!confirm(ask)) return DENIED
        if (clear) progress.delete(planId, date)
        else progress.save(planId, date, if (c.valueType == ValueType.NONE) null else value)
        return if (clear) "已清除计划「${plan.title}」在 $date 的记录。" else "已记录计划「${plan.title}」在 $date 的进度。"
    }

    private suspend fun addTask(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val title = args.text("title")?.trim() ?: return "缺少任务内容 title。"
        val date = args.text("date")?.let { dateArg(it) ?: return "日期格式不对，用 YYYY-MM-DD。" } ?: today()
        if (!inWindow(date)) return "只能修改最近 $RECENT_DAYS 天（${windowStart()} 至 ${today()}）的数据，$date 不在范围内。"
        if (!confirm("在 $date 加一个临时任务「$title」。")) return DENIED
        val id = tasks.add(title, date)
        return "已添加临时任务 #$id。"
    }

    private suspend fun setTaskDone(args: ToolArgs, confirm: suspend (String) -> Boolean): String {
        val taskId = args.long("taskId") ?: return "缺少任务编号 taskId。"
        val done = args.bool("done") ?: return "缺少 done（true/false）。"
        val task = tasks.get(taskId) ?: return "没有编号为 $taskId 的临时任务。"
        if (!inWindow(task.date)) return "只能修改最近 $RECENT_DAYS 天（${windowStart()} 至 ${today()}）的任务；#$taskId 在 ${task.date}，不能改。"
        if ((task.doneAt != null) == done) return "任务 #$taskId 已经是" + if (done) "已完成。" else "未完成。"
        if (!confirm("把 ${task.date} 的临时任务 #$taskId「${task.title}」标为" + (if (done) "已完成。" else "未完成。"))) return DENIED
        tasks.setDone(taskId, done)
        return "已更新临时任务 #$taskId。"
    }

    private fun dateArg(raw: String?): LocalDate? = try {
        raw?.let { LocalDate.parse(it.trim()) }
    } catch (e: DateTimeParseException) {
        null
    }

    private fun truncate(text: String, max: Int): String = if (text.length <= max) text else text.substring(0, max) + "…（后面还有 ${text.length - max} 字）"

    companion object {
        /** 能修改最近几天（含今天） */
        const val RECENT_DAYS = 7
        const val DENIED = "用户没有允许这次修改，没有执行。"
        private const val OVERVIEW_ENTRIES = 10
    }
}
