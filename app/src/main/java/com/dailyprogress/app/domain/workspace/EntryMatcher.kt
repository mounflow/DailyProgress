package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.WorkspaceEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 搜索时的筛选：分类相等、标签有任意一个相同、创建日期在起止之间（两头都算） */
data class EntryFilters(
    val category: String? = null,
    val tags: Set<String> = emptySet(),
    val from: LocalDate? = null,
    val to: LocalDate? = null,
) {
    val isEmpty: Boolean get() = category == null && tags.isEmpty() && from == null && to == null

    fun accepts(entry: WorkspaceEntry, zone: ZoneId): Boolean {
        if (category != null && entry.category != category) return false
        if (tags.isNotEmpty() && entry.tags.none { it in tags }) return false
        if (from != null || to != null) {
            val day = entry.createdAt.atZone(zone).toLocalDate()
            if (from != null && day.isBefore(from)) return false
            if (to != null && day.isAfter(to)) return false
        }
        return true
    }
}

/** 这条记录为什么相关：命中的标签、分类、技术词、AI 关键词 */
data class EntryHits(
    val tags: List<String> = emptyList(),
    val category: String? = null,
    val terms: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
)

data class RelatedEntry(val entry: WorkspaceEntry, val score: Int, val hits: EntryHits)

/**
 * 本机匹配（PRD 6.6、6.7）：搜索、相关记录打分、高亮。
 * 全部在内存里对取出来的记录做，一次扫描，不写 SQL。
 */
object EntryMatcher {
    /** 关键词按空白切开 */
    fun splitQuery(query: String): List<String> = query.split(WHITESPACE).filter { it.isNotEmpty() }

    /** 每个关键词（不分英文大小写）都要在标题、正文、某个标签、分类的任意一处里出现。保持原来的顺序，不含回收站里的记录 */
    fun search(entries: List<WorkspaceEntry>, query: String, filters: EntryFilters = EntryFilters(), zone: ZoneId = ZoneId.systemDefault()): List<WorkspaceEntry> {
        val words = splitQuery(query).map { it.lowercase() }
        return entries.filter { entry ->
            entry.deletedAt == null && words.all { word -> fields(entry).any { it.contains(word) } } && filters.accepts(entry, zone)
        }
    }

    /**
     * 当前记录对其余记录的打分：相同的标签每个 4 分；分类相同 1 分；相同的技术词每个 1–3 分（越少见越高）；
     * AI 关键词在对方的标题、正文、标签、分类里出现每个 2 分。只留 2 分以上的，最多 [limit] 条。
     */
    fun related(
        current: WorkspaceEntry,
        entries: List<WorkspaceEntry>,
        aiKeywords: List<String> = emptyList(),
        limit: Int = MAX_CANDIDATES,
    ): List<RelatedEntry> {
        val pool = entries.filter { it.id != current.id && it.deletedAt == null }
        val currentTerms = Terms.technicalTerms(textOf(current))
        // 每个技术词出现在多少条记录里（含当前这条）
        val documentFrequency = HashMap<String, Int>()
        for (entry in pool + current) Terms.technicalTerms(textOf(entry)).forEach { documentFrequency[it] = (documentFrequency[it] ?: 0) + 1 }

        val keywords = aiKeywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return pool.mapNotNull { entry ->
            val entryTerms = Terms.technicalTerms(textOf(entry)).toSet()
            val tags = current.tags.filter { it in entry.tags }
            val sameCategory = current.category != null && current.category == entry.category
            val terms = currentTerms.filter { it in entryTerms }
            val lowered = fields(entry)
            val hits = keywords.filter { keyword -> lowered.any { it.contains(keyword) } }
            val score = tags.size * TAG_POINTS + (if (sameCategory) 1 else 0) +
                terms.sumOf { termPoints(documentFrequency[it] ?: 0) } + hits.size * KEYWORD_POINTS
            if (score < MIN_SCORE) null
            else RelatedEntry(entry, score, EntryHits(tags, if (sameCategory) current.category else null, terms, hits))
        }.sortedWith(compareByDescending<RelatedEntry> { it.score }.thenByDescending { it.entry.updatedAt })
            .take(limit)
    }

    /** 记录详情底部的“可能相关”：有相同的标签，或者至少两个相同的技术词。最多 3 条 */
    fun possiblyRelated(current: WorkspaceEntry, entries: List<WorkspaceEntry>): List<RelatedEntry> =
        related(current, entries, limit = Int.MAX_VALUE)
            .filter { it.hits.tags.isNotEmpty() || it.hits.terms.size >= 2 }
            .take(POSSIBLY_RELATED)

    /** [text] 里 [terms] 出现的位置（不分英文大小写）。区间是 UTF-16 下标、两头都算，重叠的并成一个，按先后排 */
    fun highlight(text: String, terms: List<String>): List<IntRange> {
        val lowered = text.lowercase()
        val found = mutableListOf<IntRange>()
        for (raw in terms) {
            val term = raw.lowercase()
            if (term.isEmpty()) continue
            var from = 0
            while (true) {
                val at = lowered.indexOf(term, from)
                if (at < 0) break
                found += at..(at + term.length - 1)
                from = at + 1
            }
        }
        found.sortBy { it.first }
        val merged = mutableListOf<IntRange>()
        for (range in found) {
            val last = merged.lastOrNull()
            if (last != null && range.first <= last.last + 1) merged[merged.lastIndex] = last.first..maxOf(last.last, range.last) else merged += range
        }
        return merged
    }

    const val MAX_CANDIDATES = 8
    const val POSSIBLY_RELATED = 3
    private const val TAG_POINTS = 4
    private const val KEYWORD_POINTS = 2
    private const val MIN_SCORE = 2
    private val WHITESPACE = Regex("\\s+")

    /** 这个词出现在不超过 2 条记录里是 3 分，不超过 10 条是 2 分，否则 1 分 */
    internal fun termPoints(documentFrequency: Int): Int = when {
        documentFrequency <= 2 -> 3
        documentFrequency <= 10 -> 2
        else -> 1
    }

    private fun textOf(entry: WorkspaceEntry): String = (entry.title ?: "") + "\n" + entry.content

    private fun fields(entry: WorkspaceEntry): List<String> =
        listOfNotNull(entry.title, entry.category, entry.content).plus(entry.tags).map { it.lowercase() }
}
