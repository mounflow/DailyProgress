package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupData

private val SCHEDULE_TYPES = ScheduleType.entries.map { it.name }.toSet()
private val VALUE_TYPES = ValueType.entries.map { it.name }.toSet()
private val STATUSES = PlanStatus.entries.map { it.name }.toSet()
private val ARTIFACT_TYPES = ArtifactType.entries.map { it.name }.toSet()
private val KINDS = ConversationKind.entries.map { it.name }.toSet()
private val ROLES = MessageRole.entries.map { it.name }.toSet()
private val MESSAGE_STATUSES = MessageStatus.entries.map { it.name }.toSet()
/** 日期（epoch day）合理的范围：1970 年起，到大约一万年。再往外的日子 LocalDate 表示不了，从数据库里读出来就会抛异常 */
private const val MAX_DAY = 3_000_000L

/** 一张表里的 id：要大于 0，不能重复 */
private fun MutableList<String>.checkIds(name: String, ids: List<Long>) {
    val seen = HashSet<Long>()
    ids.forEachIndexed { index, value ->
        if (value <= 0) add("第 ${index + 1} 条${name}的 id 不对（$value）")
        else if (!seen.add(value)) add("${name}里有重复的 id（$value）")
    }
}

private fun MutableList<String>.checkDay(name: String, day: Long) {
    if (day !in 0..MAX_DAY) add("${name}不对（$day）")
}

/** 排期和目标的数值：按星期的排期至少选了一天，每周几次在 1 到 6 之间；每次目标大于 0、不超过 100000；阶段总量大于 0 */
private fun MutableList<String>.checkNumbers(config: BackupConfig) {
    val byDays = config.scheduleType == ScheduleType.WEEKLY_DAYS.name
    val byTimes = config.scheduleType == ScheduleType.WEEKLY_TIMES.name
    if (config.weekDays !in 0..127 || (byDays && config.weekDays == 0) || (byTimes && (config.timesPerWeek == null || config.timesPerWeek !in 1..6))) {
        add("有计划的排期不对")
    }
    val target = config.targetValue
    if (target != null && (target <= 0.0 || target > 100_000.0)) add("有计划的目标不对（$target）")
    val total = config.totalTarget
    if (total != null && total <= 0.0) add("有计划的阶段总量不对（$total）")
    config.endDate?.let { checkDay("计划的截止日期", it) }
}

/**
 * 这份备份能不能导入（PRD 8.1 的四步里的第二步）：应用标识、文件版本、id、必填的文字、枚举、引用。
 * 返回说人话的问题清单；空的就是合格。只看文件本身，不碰数据库。
 */
fun BackupData.problems(): List<String> = buildList {
    if (app != BackupData.APP) add("不是日拱一足的备份文件（应用标识是“$app”，应该是 ${BackupData.APP}）")
    if (schemaVersion != BackupData.SCHEMA_VERSION) add("这个版本的备份文件（版本 $schemaVersion）现在这个 App 读不了")
    if (tombstones.any { it.key.isBlank() }) add("有删除标记的 key 是空的")
    if (tombstones.map { it.key }.toSet().size != tombstones.size) add("删除标记里有重复的 key")

    checkIds("计划", plans.map { it.id })
    checkIds("计划版本", planRevisions.map { it.id })
    checkIds("临时任务", tasks.map { it.id })
    checkIds("记录", entries.map { it.id })
    checkIds("成果", artifacts.map { it.id })
    checkIds("对话", conversations.map { it.id })
    checkIds("消息", messages.map { it.id })
    val logKeys = HashSet<Pair<Long, Long>>()
    // 数值：和新建计划时的校验（PlanValidation）一致；日期要在显示得了的范围里，不然页面一读就出错
    plans.forEach { checkDay("计划的开始日期", it.startDate) }
    planRevisions.forEach { checkDay("计划版本的生效日期", it.effectiveFrom) }
    tasks.forEach { checkDay("临时任务的日期", it.date) }
    artifacts.forEach { artifact -> artifact.sourceStart?.let { checkDay("成果的来源日期", it) }; artifact.sourceEnd?.let { checkDay("成果的来源日期", it) } }
    conversations.forEach { it.refDate?.let { day -> checkDay("复盘的日期", day) } }
    for (log in progressLogs) {
        if (log.planId <= 0 || log.date !in 0..MAX_DAY) add("有进度记录的计划或日期不对")
        if (!logKeys.add(log.planId to log.date)) add("进度记录里有重复的（计划 ${log.planId}，第 ${log.date} 天）")
    }

    // 必填的文字
    if (plans.any { it.title.isBlank() }) add("有计划没有标题")
    if (entries.any { it.content.isBlank() }) add("有记录的正文是空的")
    if (artifacts.any { it.title.isBlank() }) add("有成果没有标题")
    if (conversations.any { it.title.isBlank() }) add("有对话没有标题")
    // 写了一半被打断的那条消息可以没有字
    if (messages.any { it.content.isBlank() && it.status != MessageStatus.INTERRUPTED.name }) add("有消息的内容是空的")

    // 枚举
    for (config in plans.map { it.config } + planRevisions.map { it.config }) {
        if (config.scheduleType !in SCHEDULE_TYPES) add("有计划的排期类型不认识（${config.scheduleType}）")
        if (config.valueType !in VALUE_TYPES) add("有计划的记录方式不认识（${config.valueType}）")
        if (config.status !in STATUSES) add("有计划的状态不认识（${config.status}）")
        checkNumbers(config)
    }
    artifacts.map { it.artifactType }.filter { it !in ARTIFACT_TYPES }.distinct().forEach { add("有成果的类型不认识（$it）") }
    conversations.map { it.kind }.filter { it !in KINDS }.distinct().forEach { add("有对话的种类不认识（$it）") }
    messages.map { it.role }.filter { it !in ROLES }.distinct().forEach { add("有消息的角色不认识（$it）") }
    messages.map { it.status }.filter { it !in MESSAGE_STATUSES }.distinct().forEach { add("有消息的状态不认识（$it）") }

    // 引用：指的东西要存在。成果的来源记录、对话指向的记录不查——记录删了成果和对话还在
    val planIds = plans.map { it.id }.toSet()
    planRevisions.map { it.planId }.filter { it !in planIds }.distinct().forEach { add("有计划版本指向不存在的计划（$it）") }
    progressLogs.map { it.planId }.filter { it !in planIds }.distinct().forEach { add("有进度记录指向不存在的计划（$it）") }
    val conversationIds = conversations.map { it.id }.toSet()
    messages.map { it.conversationId }.filter { it !in conversationIds }.distinct().forEach { add("有消息指向不存在的对话（$it）") }
    artifacts.mapNotNull { it.conversationId }.filter { it !in conversationIds }.distinct().forEach { add("有成果指向不存在的对话（$it）") }
}
