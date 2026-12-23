package com.dailyprogress.app.ai.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResponseParserTest {
    @Test fun `keywords are read from plain json`() {
        assertEquals(listOf("malloc", "gdb"), ResponseParser.keywords("""{"keywords": ["malloc", "gdb"]}"""))
    }

    @Test fun `keywords are cut at six and cleaned up`() {
        val text = """好的，关键词如下：
            |```json
            |{"keywords": ["malloc", " gdb ", "", "malloc", "kmalloc", "slab", "valgrind", "内存泄漏", "页表"]}
            |```
        """.trimMargin()
        assertEquals(listOf("malloc", "gdb", "kmalloc", "slab", "valgrind", "内存泄漏"), ResponseParser.keywords(text))
    }

    @Test fun `no json means no keywords`() {
        assertEquals(emptyList<String>(), ResponseParser.keywords("""{"result": []}"""))
        assertEquals(emptyList<String>(), ResponseParser.keywords(""))
        assertEquals(emptyList<String>(), ResponseParser.keywords("""{"keywords": ["a" """))
    }

    @Test fun `the first balanced object is extracted and braces inside strings do not count`() {
        val text = """前缀 {"a": "x } y", "b": {"c": 1}} 后缀 {"d": 2}"""
        assertEquals("""{"a": "x } y", "b": {"c": 1}}""", ResponseParser.firstJsonObject(text))
        assertNull(ResponseParser.firstJsonObject("没有对象"))
        assertNull(ResponseParser.firstJsonObject("""{"a": {"b": 1}"""))
        assertNull(ResponseParser.firstJsonObject("""{"a": "没有收尾的引号}"""))
    }

    @Test fun `a plan survives a code fence, chatter and quoted numbers`() {
        val reply = """
            好的，计划如下：
            ```json
            {"title": "背六级词汇", "scheduleType": "WEEKLY_DAYS", "weekDays": ["1", 3], "timesPerWeek": null,
             "valueType": "COUNT", "unit": "个", "targetValue": "50", "endDate": "2027-03-31", "totalTarget": 3600,
             "rationale": "每周三次，比每天做容易坚持。", "extra": true}
            ```
        """.trimIndent()
        val plan = ResponseParser.plan(reply)!!
        assertEquals("背六级词汇", plan.title)
        assertEquals("WEEKLY_DAYS", plan.scheduleType)
        assertEquals(listOf(1, 3), plan.weekDays)
        assertEquals("COUNT", plan.valueType)
        assertEquals("个", plan.unit)
        assertEquals(50.0, plan.targetValue!!, 0.0)
        assertEquals("2027-03-31", plan.endDate)
        assertEquals(3600.0, plan.totalTarget!!, 0.0)
        assertEquals("每周三次，比每天做容易坚持。", plan.rationale)
    }

    @Test fun `null for a non-nullable plan field falls back to the default`() {
        val reply = """{"title": "半马训练", "scheduleType": "WEEKLY_TIMES", "weekDays": null, "timesPerWeek": 4,
            "valueType": "DURATION", "unit": null, "targetValue": 30, "endDate": null, "totalTarget": null, "rationale": "循序渐进。"}"""
        val plan = ResponseParser.plan(reply)!!
        assertEquals(emptyList<Int>(), plan.weekDays)
        assertEquals(4, plan.timesPerWeek)
        assertEquals(30.0, plan.targetValue!!, 0.0)
    }

    @Test fun `an unbalanced or missing object gives no plan`() {
        assertNull(ResponseParser.plan("今天做不了。"))
        assertNull(ResponseParser.plan("""{"title": "x", "scheduleType": "DAILY""""))
        assertNull(ResponseParser.plan("""{"title": "x", "weekDays": ["周一"]}"""))
    }
}
