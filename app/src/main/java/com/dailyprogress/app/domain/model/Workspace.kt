package com.dailyprogress.app.domain.model

import java.time.Instant

/** 工作区的一条记录（PRD 6.2）。deletedAt 不为空表示在回收站里 */
data class WorkspaceEntry(
    val id: Long = 0,
    val title: String?,
    val content: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

enum class EntryProblem { EMPTY_CONTENT }

/** 记录的规则：上限、清洗、显示用的标题。字数按码点算 */
object EntryRules {
    const val MAX_CONTENT = 20000
    const val MAX_TITLE = 100
    const val MAX_CATEGORY = 20
    const val MAX_TAGS = 10
    const val MAX_TAG_LENGTH = 20
    const val NO_TITLE = "（无标题）"

    /** 超过 max 个字的部分不要 */
    fun limit(raw: String, max: Int): String {
        if (raw.charCount() <= max) return raw
        return raw.substring(0, raw.offsetByCodePoints(0, max))
    }

    /** 去掉首尾的空白；空了就是没有 */
    fun cleanLine(raw: String?): String? = raw?.trimWhitespace()?.takeIf { it.isNotEmpty() }

    /** 去掉首尾空白，空的和重复的不要，最多 10 个 */
    fun cleanTags(raw: List<String>): List<String> = raw.mapNotNull { cleanLine(it) }.distinct().take(MAX_TAGS)

    /** 正文为空或只有空白时不能保存 */
    fun problem(content: String): EntryProblem? = if (content.isBlank()) EntryProblem.EMPTY_CONTENT else null

    /** 显示用的标题：有标题用标题，没有用正文第一行（第一行有字的行） */
    fun displayName(title: String?, content: String): String =
        title?.takeIf { it.isNotBlank() } ?: content.lineSequence().map { it.trimWhitespace() }.firstOrNull { it.isNotEmpty() } ?: NO_TITLE

    /** 正文前两行有字的行，用换行连起来 */
    fun excerpt(content: String): String =
        content.lineSequence().map { it.trimWhitespace() }.filter { it.isNotEmpty() }.take(2).joinToString("\n")
}

private fun String.trimWhitespace(): String = trim { it.isWhitespace() }
