package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.WorkspaceEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class EntryMatcherTest {
    private val utc: ZoneId = ZoneOffset.UTC

    private fun at(day: Int) = Instant.parse("2026-12-${day.toString().padStart(2, '0')}T08:00:00Z")
    private fun entry(
        id: Long, title: String? = null, content: String, tags: List<String> = emptyList(), category: String? = null,
        created: Instant = at(1), updated: Instant = created, deletedAt: Instant? = null,
    ) = WorkspaceEntry(id, title, content, category, tags, created, updated, deletedAt)

    @Test fun `every keyword must appear somewhere, regardless of english case`() {
        val a = entry(1, "Malloc 分析", "用 gdb")
        val b = entry(2, "内存", "malloc 之后 free", tags = listOf("GDB"))
        val c = entry(3, "别的", "无关")
        assertEquals(listOf(a, b), EntryMatcher.search(listOf(a, b, c), "malloc gdb", zone = utc))
        assertEquals(listOf(a, b), EntryMatcher.search(listOf(a, b, c), "MALLOC", zone = utc))
        assertEquals(listOf(b), EntryMatcher.search(listOf(a, b, c), "malloc free", zone = utc))
        assertEquals(listOf(a, b), EntryMatcher.search(listOf(a, b, c), "gdb", zone = utc))
        assertEquals(listOf(b), EntryMatcher.search(listOf(a, b, c), "内存", zone = utc))
    }

    @Test fun `a query of only blanks, or no query, matches everything`() {
        val list = listOf(entry(1, "一", "a"), entry(2, "二", "b"))
        assertEquals(list, EntryMatcher.search(list, "   \n ", zone = utc))
        assertEquals(list, EntryMatcher.search(list, "", zone = utc))
        assertEquals(listOf("a", "b"), EntryMatcher.splitQuery("  a \n b "))
    }

    @Test fun `regex characters and wildcards are plain text`() {
        val x = entry(1, content = "正文里有 (a)[b].*%_ 和 C:\\path")
        val y = entry(2, content = "ab % _")
        val z = entry(3, content = "nothing here")
        val all = listOf(x, y, z)
        assertEquals(listOf(x), EntryMatcher.search(all, "[b].*%_", zone = utc))
        assertEquals(listOf(x), EntryMatcher.search(all, "%_", zone = utc))
        // 带空格的查询是两个关键词，各自都要出现
        assertEquals(listOf(x, y), EntryMatcher.search(all, "% _", zone = utc))
        assertEquals(listOf(x), EntryMatcher.search(all, "C:\\path", zone = utc))
        assertEquals(listOf(x), EntryMatcher.search(all, ".", zone = utc))
        // 星号不是通配符：只有正文里真有星号的那条才算
        assertEquals(listOf(x), EntryMatcher.search(all, "*", zone = utc))
    }

    @Test fun `filters narrow the result by category, any tag, and creation date`() {
        val e1 = entry(1, "一", "a", category = "技术", tags = listOf("C"), created = at(1))
        val e2 = entry(2, "二", "a", category = "技术", tags = listOf("Linux"), created = at(10))
        val e3 = entry(3, "三", "a", category = "生活", tags = listOf("C"), created = at(20))
        val e4 = entry(4, "四", "a", created = at(20))
        val all = listOf(e1, e2, e3, e4)
        assertEquals(listOf(e1, e2), EntryMatcher.search(all, "", EntryFilters(category = "技术"), utc))
        assertEquals(listOf(e2), EntryMatcher.search(all, "", EntryFilters(tags = setOf("Linux")), utc))
        assertEquals(listOf(e1, e2, e3), EntryMatcher.search(all, "", EntryFilters(tags = setOf("C", "Linux")), utc))
        assertEquals(listOf(e2, e3, e4), EntryMatcher.search(all, "", EntryFilters(from = Fixtures.day(10)), utc))
        assertEquals(listOf(e1, e2), EntryMatcher.search(all, "", EntryFilters(to = Fixtures.day(10)), utc))
        assertEquals(listOf(e2), EntryMatcher.search(all, "", EntryFilters(category = "技术", from = Fixtures.day(10)), utc))
        assertTrue(EntryFilters().isEmpty)
        assertFalse(EntryFilters(to = Fixtures.day(10)).isEmpty)
    }

    @Test fun `creation dates follow the device time zone`() {
        val lateEvening = entry(1, "一", "a", created = Instant.parse("2026-12-19T23:30:00Z"))
        val shanghai = ZoneId.of("Asia/Shanghai")
        assertEquals(listOf(lateEvening), EntryMatcher.search(listOf(lateEvening), "", EntryFilters(from = Fixtures.day(20)), shanghai))
        assertEquals(emptyList<WorkspaceEntry>(), EntryMatcher.search(listOf(lateEvening), "", EntryFilters(from = Fixtures.day(20)), utc))
    }

    @Test fun `related entries score tags, category, shared terms and ai keywords`() {
        val current = entry(1, "kmalloc 和 malloc 的区别", "kmalloc 返回的指针要对齐。malloc 不对齐。", tags = listOf("C语言", "Linux"), category = "技术")
        val sameTag = entry(2, content = "malloc 返回的指针为什么要对齐", tags = listOf("C语言"), category = "技术")
        val sameCategoryOnly = entry(3, content = "gdb 跟踪一次内存泄漏")
        val sameCategory = sameCategoryOnly.copy(content = "gdb 跟踪一次野指针", category = "技术")
        val oneTerm = entry(4, content = "用 malloc 之前要检查 flags，用 free 之后要清空 flags")
        val twoTerms = entry(5, content = "kmalloc 和 vmalloc、malloc 三者的区别")
        val keywordInBody = entry(6, content = "内存泄漏排查")
        val keywordInTag = entry(7, content = "别的", tags = listOf("内存管理"))
        val others = listOf(sameTag, sameCategory, oneTerm, twoTerms, keywordInBody, keywordInTag)

        val result = EntryMatcher.related(current, others, aiKeywords = listOf("内存泄漏", "内存管理"))
        assertEquals(listOf(2L, 5L, 4L, 6L, 7L), result.map { it.entry.id })
        assertEquals(mapOf(2L to 7, 5L to 5, 4L to 2, 6L to 2, 7L to 2), result.associate { it.entry.id to it.score })
        val top = result.first()
        assertEquals(listOf("C语言"), top.hits.tags)
        assertEquals("技术", top.hits.category)
        assertEquals(listOf("malloc"), top.hits.terms)
        assertEquals(emptyList<String>(), top.hits.keywords)
        assertEquals(listOf("kmalloc", "malloc"), result[1].hits.terms)
        assertEquals(listOf("malloc"), result[2].hits.terms)
        assertEquals(listOf("内存泄漏"), result[3].hits.keywords)
        assertEquals(listOf("内存管理"), result[4].hits.keywords)

        // 没有 AI 关键词时那两条就不算相关
        assertEquals(listOf(2L, 5L, 4L), EntryMatcher.related(current, others).map { it.entry.id })
        // 只同分类（1 分）不够格
        assertEquals(emptyList<RelatedEntry>(), EntryMatcher.related(current, listOf(sameCategoryOnly)))
    }

    @Test fun `rare terms count for more than common ones`() {
        fun shared(n: Int): List<RelatedEntry> {
            val current = entry(1, content = "linux 和 zephyr")
            val others = (1..n).map { entry(it + 1L, content = "第 $it 条：linux") }
            return EntryMatcher.related(current, others)
        }
        fun scores(n: Int) = shared(n).map { it.score }.distinct()
        assertEquals(listOf(3), scores(1))      // 一共出现在 2 条里
        assertEquals(listOf(2), scores(9))      // 一共 10 条
        assertEquals(emptyList<RelatedEntry>(), shared(10))       // 一共 11 条，只值 1 分，不够格
    }

    @Test fun `only entries scoring two or more are candidates, at most eight, strongest first`() {
        val current = entry(1, content = "正文", tags = (1..10).map { "标签$it" }, category = "技术")
        val friends = (1..10).map { i -> entry(i + 1L, content = "第 $i 条", tags = listOf("标签$i"), category = "技术", updated = at(i)) }
        val categoryOnly = entry(99, content = "只同分类", category = "技术")
        val result = EntryMatcher.related(current, friends + categoryOnly)
        assertEquals(8, result.size)
        assertEquals(listOf(11L, 10L, 9L, 8L, 7L, 6L, 5L, 4L), result.map { it.entry.id })
        assertEquals(3, EntryMatcher.related(current, friends, limit = 3).size)
    }

    @Test fun `the entry itself and trashed entries are never candidates`() {
        val current = entry(1, content = "malloc", tags = listOf("X"))
        val trashed = entry(2, content = "malloc", tags = listOf("X"), deletedAt = at(5))
        assertEquals(emptyList<RelatedEntry>(), EntryMatcher.related(current, listOf(current, trashed)))
        assertEquals(listOf(current), EntryMatcher.search(listOf(current, trashed), "", zone = utc))
    }

    @Test fun `possibly related needs a shared tag or two shared terms, at most three`() {
        val current = entry(1, content = "alpha beta gamma", tags = listOf("T"), category = "技术")
        val twoTerms = entry(2, content = "alpha beta", updated = at(1))
        val oneTerm = entry(3, content = "alpha", updated = at(1))
        val sameCategory = entry(4, content = "别的", category = "技术", updated = at(1))
        val tagged = (5..8).map { entry(it.toLong(), content = "有标签 $it", tags = listOf("T"), updated = at(it)) }
        val result = EntryMatcher.possiblyRelated(current, tagged + twoTerms + oneTerm + sameCategory)
        assertEquals(listOf(2L, 8L, 7L), result.map { it.entry.id })
        assertTrue(result.none { it.entry.id == 3L || it.entry.id == 4L })
    }

    @Test fun `highlight ranges ignore case and merge overlaps`() {
        assertEquals(listOf(0..5, 9..14), EntryMatcher.highlight("Malloc 和 malloc", listOf("malloc", "alloc")))
        assertEquals(listOf(0..2), EntryMatcher.highlight("aaa", listOf("aa")))
        assertEquals(emptyList<IntRange>(), EntryMatcher.highlight("abc", emptyList()))
        assertEquals(listOf(4..5), EntryMatcher.highlight("abc 中文", listOf("中文")))
    }

    private object Fixtures {
        fun day(n: Int) = java.time.LocalDate.of(2026, 12, n)
    }
}
