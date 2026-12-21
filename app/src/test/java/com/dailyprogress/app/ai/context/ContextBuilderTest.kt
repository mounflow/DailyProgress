package com.dailyprogress.app.ai.context

import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.model.Attachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ContextBuilderTest {
    private fun d(date: String): LocalDate = LocalDate.parse(date)
    private val day = d("2026-12-05")
    private fun entry(id: Long, title: String? = "标题$id", content: String = "正文$id") = ContextItem.Entry(id, title, day, content)
    private fun turn(role: TurnRole, text: String) = ChatTurn(role, text)
    private fun request(context: List<ContextItem> = emptyList(), history: List<ChatTurn> = emptyList(), text: String = "你好") =
        AiRequest(AiMode.DISCUSS, text, context, history)
    private fun chars(text: String) = text.codePointCount(0, text.length)

    @Test fun `an entry is rendered as a labelled block`() {
        assertEquals(
            "【记录 1】创建于 2026-12-05 ｜ 标题：kmalloc 和 malloc 的区别\n正文在这里\n【记录 1 结束】",
            ContextBuilder.render(entry(1, "kmalloc 和 malloc 的区别", "正文在这里")),
        )
        assertEquals("【记录 1】创建于 2026-12-05\n第一行就是名字\n【记录 1 结束】", ContextBuilder.render(entry(1, null, "第一行就是名字")))
        // 序号是它在这一批发出去的记录里排第几
        val prepared = ContextBuilder.prepare(request(context = listOf(entry(1), entry(2))))
        assertTrue(prepared.turns.single().content.contains("【记录 2】创建于 2026-12-05 ｜ 标题：标题2\n正文2\n【记录 2 结束】"))
    }

    @Test fun `stats are rendered with their dates and the previous rate`() {
        val period = ContextItem.PeriodStats(
            d("2026-12-14"), d("2026-12-20"),
            listOf("整体：应做 15，已完成 12，完成率 80%", "背单词（每天 · 50 个）：应做 7，完成 5，累计 230 个"),
            previousRate = 72,
        )
        assertEquals(
            "【执行统计】2026-12-14 至 2026-12-20\n整体：应做 15，已完成 12，完成率 80%\n背单词（每天 · 50 个）：应做 7，完成 5，累计 230 个\n" +
                "上一周期总体完成率：72%\n【执行统计结束】",
            ContextBuilder.render(period),
        )
        assertEquals("【执行统计】2026-12-19\n应做 5，已完成 3\n【执行统计结束】", ContextBuilder.render(ContextItem.DayStats(d("2026-12-19"), listOf("应做 5，已完成 3"))))
        // 没有上一周期的完成率就没有那一行
        assertFalse(ContextBuilder.render(period.copy(previousRate = null)).contains("上一周期"))
    }

    @Test fun `a long entry is cut at 8000 characters and the manifest says so`() {
        val prepared = ContextBuilder.prepare(request(context = listOf(entry(1, "长", "字".repeat(9000)))))
        val text = prepared.turns.single().content
        assertTrue(text.contains("字".repeat(8000) + "\n【记录 1 结束】"))
        assertFalse(text.contains("字".repeat(8001)))
        assertEquals(listOf(Attachment("entry", id = 1, title = "长", chars = 9000, truncated = true, note = "已截断，共 9000 字")), prepared.manifest)
        // 正好 8000 个字不截，也不写说明
        val exact = ContextBuilder.prepare(request(context = listOf(entry(2, "正好", "字".repeat(8000)))))
        assertEquals(listOf(Attachment("entry", id = 2, title = "正好", chars = 8000, truncated = false)), exact.manifest)
        // 不把一个 emoji 切成两半
        val edge = ContextBuilder.prepare(request(context = listOf(entry(3, "边", "a".repeat(7999) + "😀" + "尾巴")))).turns.single().content
        assertTrue(edge.contains("a".repeat(7999) + "😀\n【记录 1 结束】"))
        assertFalse(edge.contains("尾巴"))
        val whole = ContextBuilder.prepare(request(context = listOf(entry(4, "整", "a".repeat(8000) + "😀")))).turns.single().content
        assertTrue(whole.contains("a".repeat(8000) + "\n【记录 1 结束】"))
        assertFalse(whole.contains("😀"))
    }

    @Test fun `only the first five entries are sent`() {
        val items = (1L..6L).map { entry(it) }
        val prepared = ContextBuilder.prepare(request(context = items))
        val text = prepared.turns.single().content
        assertTrue(text.contains("【记录 5】"))
        assertFalse(text.contains("【记录 6】"))
        assertFalse(text.contains("正文6"))
        assertEquals(6, prepared.manifest.size)
        assertEquals(Attachment("entry", id = 6, title = "标题6", chars = 3, truncated = false, note = "超出 5 条，未发送"), prepared.manifest[5])
        assertEquals(Attachment("entry", id = 1, title = "标题1", chars = 3, truncated = false), prepared.manifest[0])
    }

    @Test fun `the total is brought under 30000 by cutting the longest entries`() {
        val items = (1L..5L).map { entry(it, content = "字".repeat(8000)) }
        val prepared = ContextBuilder.prepare(request(context = items))
        val text = prepared.turns.single().content
        assertEquals(30000, text.count { it == '字' })
        assertTrue(prepared.manifest.all { it.truncated == true && it.chars == 8000 && it.note == "已截断，共 8000 字" })
        // 最长的先截：一条长的、几条短的，只截那条长的
        val mixed = ContextBuilder.prepare(request(context = listOf(entry(1, content = "长".repeat(8000))) + (2L..5L).map { entry(it, content = "短".repeat(5600)) }))
        assertTrue(mixed.manifest[0].truncated == true)
        assertTrue(mixed.manifest.drop(1).all { it.truncated == false })
    }

    @Test fun `history keeps the last twelve turns within 12000 characters`() {
        val fifteen = (1..15).map { turn(if (it % 2 == 1) TurnRole.USER else TurnRole.ASSISTANT, "第${it}句") }
        val kept = ContextBuilder.prepare(request(history = fifteen))
        assertEquals(13, kept.turns.size)
        assertEquals("第4句", kept.turns.first().content)
        assertTrue(kept.omittedEarlier)
        assertTrue(kept.turns[1].content.startsWith("（更早的对话已省略）\n\n第5句"))
        // 太长的从前面省：只留得下的最后几条，并注明更早的省了
        val long = "长".repeat(5000)
        val heavy = listOf(
            turn(TurnRole.USER, long), turn(TurnRole.ASSISTANT, long), turn(TurnRole.USER, long),
            turn(TurnRole.ASSISTANT, long), turn(TurnRole.USER, long), turn(TurnRole.ASSISTANT, "好"),
        )
        val trimmed = ContextBuilder.prepare(request(history = heavy))
        assertEquals(listOf(TurnRole.ASSISTANT, TurnRole.USER, TurnRole.ASSISTANT, TurnRole.USER), trimmed.turns.map { it.role })
        assertTrue(trimmed.omittedEarlier)
        // 省略的说明接在留下的第一条用户消息前面
        assertTrue(trimmed.turns[1].content.startsWith("（更早的对话已省略）\n\n" + long))
    }

    @Test fun `the reference block is merged into the first user turn`() {
        val block = ContextBuilder.render(entry(7, "带标题的", "内容"))
        val withHistory = ContextBuilder.prepare(request(context = listOf(entry(7, "带标题的", "内容")), history = listOf(turn(TurnRole.USER, "第一问"), turn(TurnRole.ASSISTANT, "第一答")), text = "第二问"))
        assertEquals(listOf(TurnRole.USER, TurnRole.ASSISTANT, TurnRole.USER), withHistory.turns.map { it.role })
        assertEquals("以下是这次对话的参考资料：\n\n$block\n\n（参考资料结束）\n\n第一问", withHistory.turns[0].content)
        assertEquals("第二问", withHistory.turns[2].content)
        val fresh = ContextBuilder.prepare(request(context = listOf(entry(7, "带标题的", "内容")), text = "第二问"))
        assertEquals(listOf("以下是这次对话的参考资料：\n\n$block\n\n（参考资料结束）\n\n第二问"), fresh.turns.map { it.content })
        // 几份资料之间空一行
        val two = ContextBuilder.prepare(request(context = listOf(entry(1), ContextItem.DayStats(d("2026-12-19"), listOf("应做 5")))))
        assertTrue(two.turns.single().content.contains("【记录 1 结束】\n\n【执行统计】2026-12-19"))
    }

    @Test fun `the manifest is the same with or without a request`() {
        val items = listOf(entry(1), entry(2, null, "字".repeat(9000)), ContextItem.DayStats(d("2026-12-19"), listOf("应做 5")), ContextItem.PeriodStats(d("2026-12-14"), d("2026-12-20"), listOf("整体：应做 15"))) + (3L..9L).map { entry(it) }
        assertEquals(ContextBuilder.prepare(request(context = items)).manifest, ContextBuilder.manifestOf(items))
        assertEquals(
            listOf(
                Attachment("dayStats", date = "2026-12-19"),
                Attachment("periodStats", from = "2026-12-14", to = "2026-12-20"),
            ),
            ContextBuilder.manifestOf(items.drop(2).take(2)),
        )
    }

    @Test fun `an empty context sends only the user's text`() {
        val prepared = ContextBuilder.prepare(request())
        assertEquals(listOf(ChatTurn(TurnRole.USER, "你好")), prepared.turns)
        assertEquals(emptyList<Attachment>(), prepared.manifest)
        assertFalse(prepared.omittedEarlier)
    }
}
