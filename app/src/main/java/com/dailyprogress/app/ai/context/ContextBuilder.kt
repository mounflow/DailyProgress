package com.dailyprogress.app.ai.context

import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.model.Attachment

/**
 * 把资料渲染成带标签的文本块，控制长度，给出“附带清单”，并裁剪对话历史（架构 7.4、设计文档 6.5）。
 * 纯函数，不碰数据库：资料由用例组装，这里只管怎么写、发多少。
 */
object ContextBuilder {
    const val MAX_ENTRY_CHARS = 8000
    const val MAX_ENTRIES = 5
    const val MAX_TOTAL_CHARS = 30000
    const val MAX_HISTORY_TURNS = 12
    const val MAX_HISTORY_CHARS = 12000

    private const val SKIP_NOTE = "超出 5 条，未发送"
    private const val REFERENCES = "以下是这次对话的参考资料："
    private const val REFERENCES_END = "（参考资料结束）"
    private const val OMITTED = "（更早的对话已省略）"

    /** 发给服务商的消息，和这一轮实际发了哪些资料的清单 */
    data class PreparedRequest(val turns: List<ChatTurn>, val manifest: List<Attachment>, val omittedEarlier: Boolean)

    /** 这一轮发出去的记录：截短以后的正文，和它在清单里的序号 */
    private data class Sent(val content: String, val cut: Boolean)

    private class Fit(val sent: Map<Long, Sent>, val manifest: List<Attachment>, val hasData: Boolean)

    fun prepare(request: AiRequest): PreparedRequest {
        val fit = fit(request.context)
        val kept = recent(request.history)
        val omittedEarlier = kept.size < request.history.size
        // 参考资料和“更早的对话已省略”接在第一条用户消息的前面：不会出现两条挨着的用户消息
        val turns = ArrayList<ChatTurn>((kept + ChatTurn(TurnRole.USER, request.userText)).map { it })
        val first = turns.indexOfFirst { it.role == TurnRole.USER }
        if (first >= 0) {
            val prefix = buildString {
                val data = buildList {
                    if (request.dataOverview.isNotEmpty()) add(overview(request.dataOverview))
                    if (fit.hasData) add(blocks(request.context, fit.sent))
                }
                if (data.isNotEmpty()) append(REFERENCES).append("\n\n").append(data.joinToString("\n\n")).append("\n\n").append(REFERENCES_END).append("\n\n")
                if (omittedEarlier) append(OMITTED).append("\n\n")
            }
            if (prefix.isNotEmpty()) turns[first] = turns[first].copy(content = prefix + turns[first].content)
        }
        return PreparedRequest(turns, fit.manifest, omittedEarlier)
    }

    /** 只算清单：和 [prepare] 算出来的一样 */
    fun manifestOf(items: List<ContextItem>): List<Attachment> = fit(items).manifest

    /** 一份资料写成一块。[number] 是这条记录在这一批发出去的记录里排第几 */
    fun render(item: ContextItem, number: Int = 1): String = when (item) {
        is ContextItem.Entry -> buildString {
            append("【记录 ").append(number).append("】创建于 ").append(item.createdAt)
            if (item.title != null) append(" ｜ 标题：").append(item.title)
            append('\n').append(item.content).append("\n【记录 ").append(number).append(" 结束】")
        }
        is ContextItem.DayStats -> stats(item.date.toString(), item.lines, null)
        is ContextItem.PeriodStats -> stats("${item.from} 至 ${item.to}", item.lines, item.previousRate)
    }

    private fun stats(range: String, lines: List<String>, previousRate: Int?): String = buildString {
        append("【执行统计】").append(range).append('\n')
        lines.forEach { append(it).append('\n') }
        if (previousRate != null) append("上一周期总体完成率：").append(previousRate).append("%\n")
        append("【执行统计结束】")
    }

    /** 当前数据概览：每次请求自动带上，不占附带的记录名额，也不进附带清单 */
    private fun overview(lines: List<String>): String = buildString {
        append("【数据概览】\n")
        lines.forEach { append(it).append('\n') }
        append("【数据概览结束】")
    }

    private fun blocks(items: List<ContextItem>, sent: Map<Long, Sent>): String {
        var number = 0
        return items.filter { it !is ContextItem.Entry || sent.containsKey(it.id) }.joinToString("\n\n") { item ->
            if (item is ContextItem.Entry) render(item.copy(content = sent.getValue(item.id).content), ++number) else render(item)
        }
    }

    /**
     * 记录最多发 5 条；每条最多 8000 个字；加起来超过 30000 个字时把“每条最多发多少”往下调，
     * 调到总量不超为止——最长的几条先被截。执行统计不占这 30000 个字。
     */
    private fun fit(items: List<ContextItem>): Fit {
        val entries = items.filterIsInstance<ContextItem.Entry>().take(MAX_ENTRIES)
        var cap = MAX_ENTRY_CHARS
        while (entries.sumOf { minOf(chars(it.content), cap) } > MAX_TOTAL_CHARS) cap -= 10
        val sent = entries.associate { it.id to Sent(cut(it.content, cap), chars(it.content) > cap) }
        var index = 0
        val manifest = items.map { item ->
            when (item) {
                is ContextItem.Entry -> {
                    val order = index++
                    if (order < MAX_ENTRIES) {
                        val full = chars(item.content)
                        Attachment("entry", id = item.id, title = item.title, chars = full, truncated = sent.getValue(item.id).cut, note = if (sent.getValue(item.id).cut) "已截断，共 $full 字" else null)
                    } else {
                        Attachment("entry", id = item.id, title = item.title, chars = chars(item.content), truncated = false, note = SKIP_NOTE)
                    }
                }
                is ContextItem.DayStats -> Attachment("dayStats", date = item.date.toString())
                is ContextItem.PeriodStats -> Attachment("periodStats", from = item.from.toString(), to = item.to.toString())
            }
        }
        return Fit(sent, manifest, entries.isNotEmpty() || items.any { it !is ContextItem.Entry })
    }

    private fun recent(history: List<ChatTurn>): List<ChatTurn> {
        var used = 0
        val kept = ArrayList<ChatTurn>()
        for (turn in history.asReversed()) {
            val length = chars(turn.content)
            if (kept.size >= MAX_HISTORY_TURNS || used + length > MAX_HISTORY_CHARS) break
            kept += turn
            used += length
        }
        return kept.asReversed().toList()
    }

    private fun chars(text: String): Int = text.codePointCount(0, text.length)

    /** 取前 [limit] 个字（按码点算），不会把一个 emoji 切成两半 */
    private fun cut(text: String, limit: Int): String = if (chars(text) <= limit) text else text.substring(0, text.offsetByCodePoints(0, limit))
}
