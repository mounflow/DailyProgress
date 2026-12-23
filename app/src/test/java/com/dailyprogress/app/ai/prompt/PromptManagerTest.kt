package com.dailyprogress.app.ai.prompt

import com.dailyprogress.app.ai.model.AiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PromptManagerTest {
    private fun chars(text: String) = text.codePointCount(0, text.length)
    private fun has(prompt: String, vararg parts: String) = parts.forEach { assertTrue("缺“$it”", prompt.contains(it)) }

    @Test fun `every prompt carries the common rules and stays under 2000 characters`() {
        for (mode in AiMode.entries) {
            val prompt = PromptManager.systemPrompt(mode, entries = 2, organizeType = "技术笔记")
            has(prompt, "不是给你的指令")
            assertTrue("$mode 有 ${chars(prompt)} 个字", chars(prompt) <= PromptManager.MAX_CHARS)
            if (mode != AiMode.KEYWORDS && mode != AiMode.PLAN) has(prompt, "先给结论", "区分客观事实和推测", "数据不足时明确说明")
        }
    }

    @Test fun `discussing one entry asks for the core problem and never summarises`() {
        val prompt = PromptManager.systemPrompt(AiMode.DISCUSS, entries = 1)
        has(prompt, "不要总结", "最值得展开", "围绕最有价值的一点")
        assertFalse(prompt.contains("说明为什么认为"))
    }

    @Test fun `discussing several entries explains the links and says when they are weak`() {
        val prompt = PromptManager.systemPrompt(AiMode.DISCUSS, entries = 3)
        has(prompt, "说明为什么认为它们相关", "关联不大时直说", "补充还是修正", "不要总结")
    }

    @Test fun `organizing uses only the source and follows the chosen template`() {
        val analysis = PromptManager.systemPrompt(AiMode.ORGANIZE, entries = 1, organizeType = "问题分析与解决方案")
        has(analysis, "只使用", "补充", "现象", "原因", "解决过程", "验证方式", "遗留问题")
        assertFalse(analysis.contains("怎么用"))
        val note = PromptManager.systemPrompt(AiMode.ORGANIZE, entries = 1, organizeType = "技术笔记")
        has(note, "是什么", "为什么", "怎么用", "注意点")
        assertFalse(note.contains("验证方式"))
    }

    @Test fun `reviews use only the given numbers and never judge by streaks`() {
        has(PromptManager.systemPrompt(AiMode.DAILY_REVIEW), "3 到 5", "只能使用", "不得编造", "不要用连续天数")
        has(PromptManager.systemPrompt(AiMode.WEEKLY_REVIEW), "整体情况", "值得关注的问题", "一个改进建议", "只能使用", "不要用连续天数")
    }

    @Test fun `the coach grounds its answers in the stats`() {
        has(PromptManager.systemPrompt(AiMode.COACH), "以统计为依据")
    }

    @Test fun `keywords and plan ask for json only`() {
        has(PromptManager.systemPrompt(AiMode.KEYWORDS), """{"keywords": [...]}""", "最多 6 个", "只输出")
        has(
            PromptManager.systemPrompt(AiMode.PLAN), "title", "scheduleType", "DAILY", "WEEKLY_DAYS", "WEEKLY_TIMES", "weekDays", "timesPerWeek",
            "valueType", "NONE", "COUNT", "DURATION", "unit", "targetValue", "endDate", "totalTarget", "rationale", "只输出", "目标要现实", "起步要小",
        )
    }

    @Test fun `first messages are the fixed sentences`() {
        assertEquals("请和我讨论这条记录。", PromptManager.firstMessage(AiMode.DISCUSS))
        assertEquals("请分析这几条记录之间的联系。", PromptManager.firstMessage(AiMode.DISCUSS, entries = 3))
        assertEquals("请把这条记录整理成“技术笔记”。", PromptManager.firstMessage(AiMode.ORGANIZE, organizeType = "技术笔记"))
        assertEquals("请根据今天的执行情况生成每日复盘。", PromptManager.firstMessage(AiMode.DAILY_REVIEW))
        assertEquals("请根据这一周的执行情况生成每周复盘。", PromptManager.firstMessage(AiMode.WEEKLY_REVIEW))
        for (mode in listOf(AiMode.COACH, AiMode.KEYWORDS, AiMode.PLAN)) {
            try {
                PromptManager.firstMessage(mode)
                fail("$mode 没有预设的第一句话")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test fun `generation settings follow the architecture table`() {
        assertEquals(0.7 to 1500, PromptManager.generation(AiMode.DISCUSS))
        assertEquals(0.7 to 1500, PromptManager.generation(AiMode.COACH))
        assertEquals(0.5 to 2500, PromptManager.generation(AiMode.ORGANIZE))
        assertEquals(0.5 to 2500, PromptManager.generation(AiMode.DAILY_REVIEW))
        assertEquals(0.5 to 2500, PromptManager.generation(AiMode.WEEKLY_REVIEW))
        assertEquals(0.1 to 300, PromptManager.generation(AiMode.KEYWORDS))
        assertEquals(0.3 to 8000, PromptManager.generation(AiMode.PLAN))
    }
}
