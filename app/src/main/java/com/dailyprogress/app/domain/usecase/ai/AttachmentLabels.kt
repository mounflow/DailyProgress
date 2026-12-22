package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.model.Attachment
import java.time.LocalDate

/**
 * 附带的资料在界面上叫什么（消息上面的小标签、待发的附带、附带清单）：
 * “记录 · C语言笔记”“今天的执行统计”“执行统计 · 12月19日”“执行统计 · 12月14日–12月20日”
 */
object AttachmentLabels {
    /** 发出去的请求里的一份资料 */
    fun tag(item: ContextItem, today: LocalDate): String = when (item) {
        is ContextItem.Entry -> entry(item.title)
        is ContextItem.DayStats -> day(item.date, today)
        is ContextItem.PeriodStats -> period(item.from, item.to)
    }

    /** 消息清单里记着的一项。认不出来的类型、读不出的日期也不出错：说得出多少说多少 */
    fun tag(attachment: Attachment, today: LocalDate): String = label(attachment, today)

    /** 附带清单里的一项：一天、一段时间都带上日期，不写“今天” */
    fun manifestTag(attachment: Attachment): String = label(attachment, null)

    private fun label(attachment: Attachment, today: LocalDate?): String = when (attachment.type) {
        "entry" -> entry(attachment.title)
        "dayStats" -> attachment.date?.let { date(it) }?.let { if (today != null && it == today) "今天的执行统计" else "$STATS · ${Formatting.dateLabel(it)}" } ?: STATS
        "periodStats" -> dates(attachment)?.let { (from, to) -> period(from, to) } ?: STATS
        else -> attachment.title ?: STATS
    }

    /** 一天：今天的不写日期 */
    fun day(date: LocalDate, today: LocalDate): String = if (date == today) "今天的执行统计" else "$STATS · ${Formatting.dateLabel(date)}"

    /** 一段时间 */
    fun period(from: LocalDate, to: LocalDate): String = "$STATS · ${Formatting.dateLabel(from)}–${Formatting.dateLabel(to)}"

    private const val STATS = "执行统计"

    private fun entry(title: String?) = "记录 · ${title?.takeIf { it.isNotBlank() } ?: EntryRules.NO_TITLE}"

    private fun date(text: String): LocalDate? = runCatching { LocalDate.parse(text) }.getOrNull()

    private fun dates(attachment: Attachment): Pair<LocalDate, LocalDate>? {
        val from = attachment.from?.let { date(it) } ?: return null
        val to = attachment.to?.let { date(it) } ?: return null
        return from to to
    }
}
