package com.dailyprogress.app.domain.workspace

/** 技术词：字母或下划线开头、后面跟字母数字下划线点连字符的词，如 malloc、RT-Thread、_ptr1 */
object Terms {
    private val pattern = Regex("[A-Za-z_][A-Za-z0-9_.-]+")

    /** 常见的英文虚词、代词和网址用词。它们到处都是，分不出记录 */
    private val stopWords = setOf(
        "a", "an", "the", "and", "or", "of", "to", "in", "on", "for", "is", "are", "be", "been", "being", "am",
        "this", "that", "these", "those", "with", "from", "by", "at", "as", "it", "its", "if", "not", "no", "nor",
        "but", "so", "than", "then", "too", "very", "can", "will", "just", "should", "now", "also", "only",
        "we", "you", "your", "our", "my", "me", "us", "i", "he", "she", "they", "them", "their", "his", "her", "him", "it's",
        "do", "does", "did", "done", "doing", "have", "has", "had", "was", "were", "would", "could", "may", "might", "must",
        "when", "what", "which", "who", "whom", "how", "where", "why", "all", "any", "each", "every", "more", "most",
        "other", "some", "such", "own", "same", "about", "after", "before", "between", "into", "through", "during",
        "above", "below", "up", "down", "out", "off", "over", "under", "again", "further", "once", "here", "there",
        "because", "while", "until", "against", "without", "within", "both", "few", "yes", "www", "http", "https",
        "com", "org", "net", "html", "htm",
    )

    /** 一段文字里的技术词：小写、去掉停用词、不重复，最多 12 个。出现次数多的在前，一样多时长的在前，再一样时先出现的在前 */
    fun technicalTerms(text: String): List<String> {
        val counts = LinkedHashMap<String, Int>()
        for (match in pattern.findAll(text)) {
            val term = match.value.lowercase().trimEnd('.', '_', '-')
            if (term.length < 2 || term in stopWords) continue
            counts[term] = (counts[term] ?: 0) + 1
        }
        return counts.entries
            // sortedWith 是稳定的：次数和长度都一样的，保持先出现的在前
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key.length })
            .map { it.key }
            .take(MAX_TERMS)
    }

    const val MAX_TERMS = 12
}
