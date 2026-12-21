package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 一条记录导出成一个 Markdown 文件（设计文档 5.4）：一级标题（显示用的名字）、创建与更新时间、分类、标签、正文原样，
 * 分隔线，然后是它的每一条成果（二级标题“类型：标题”，正文），从旧到新。
 */
object EntryMarkdown {
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val FORBIDDEN: Regex = Regex("[\\\\/:*?\"<>|]")
    private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val BLANKS: Regex = Regex("\\s+")

    fun render(entry: WorkspaceEntry, artifacts: List<Artifact>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("# ").append(EntryRules.displayName(entry.title, entry.content)).append("\n\n")
        append("创建时间：").append(time(entry.createdAt, zone)).append('\n')
        append("更新时间：").append(time(entry.updatedAt, zone)).append('\n')
        entry.category?.let { append("分类：").append(it).append('\n') }
        if (entry.tags.isNotEmpty()) append("标签：").append(entry.tags.joinToString("、")).append('\n')
        append('\n')
        // 正文原样，只在最后补一个换行
        append(entry.content)
        if (!entry.content.endsWith("\n")) append('\n')
        val oldestFirst = artifacts.sortedWith(compareBy({ it.createdAt }, { it.id }))
        if (oldestFirst.isNotEmpty()) {
            append("\n---\n")
            oldestFirst.forEach { artifact ->
                append("\n## ").append(artifact.type.label).append("：").append(artifact.title).append("\n\n").append(artifact.content)
                if (!artifact.content.endsWith("\n")) append('\n')
            }
        }
    }

    /**
     * 文件名：“2026-12-19 标题.md”。日期是创建那天（按设备时区）。标题里文件名不许有的字符（\\ / : * ? " < > |）去掉，
     * 换行当成一个空格，首尾的点和空格去掉；没有标题（或者去完什么都不剩）用“记录 {id}”。
     * 整个名字不超过 200 个字节：文件名有上限，中文一个字三个字节。
     */
    fun fileName(entry: WorkspaceEntry, zone: ZoneId = ZoneId.systemDefault()): String {
        val title = EntryRules.cleanLine(entry.title)?.let(::safeName)?.ifEmpty { null } ?: "记录 ${entry.id}"
        return fit("${day(entry.createdAt, zone)} $title") + ".md"
    }

    internal fun time(at: java.time.Instant, zone: ZoneId): String = TIME.format(at.atZone(zone))

    /** 创建那天，2026-12-19 */
    internal fun day(at: java.time.Instant, zone: ZoneId): String = DAY.format(at.atZone(zone))

    /** 去掉文件名里不许有的字符，空白折成一个空格，再去掉首尾的点和空格 */
    internal fun safeName(title: String): String =
        title.replace(BLANKS, " ").replace(FORBIDDEN, "").trim(' ', '.')

    /** 太长就从后面截，不把一个 emoji 切成两半；给“.md”留出地方 */
    internal fun fit(name: String): String = fitTo(name, MAX_NAME_BYTES - ".md".length)

    /** “{stem} (n).md”：重名时用的。截短的是 stem，序号和“.md”都留出地方，不会被截掉 */
    internal fun numbered(stem: String, number: Int): String {
        val suffix = " ($number)"
        return fitTo(stem, MAX_NAME_BYTES - ".md".length - suffix.toByteArray(Charsets.UTF_8).size) + suffix + ".md"
    }

    /** 截到不超过 [limit] 个字节：不把一个 emoji 切成两半，最后不留空格和点 */
    private fun fitTo(name: String, limit: Int): String {
        if (name.toByteArray(Charsets.UTF_8).size <= limit) return name
        var end = name.length
        while (end > 0 && name.substring(0, end).toByteArray(Charsets.UTF_8).size > limit) end--
        if (end > 0 && Character.isHighSurrogate(name[end - 1])) end--
        return name.substring(0, end).trimEnd(' ', '.')
    }

    /** 文件名一共最多这么多字节（常见的上限是 255） */
    private const val MAX_NAME_BYTES = 200
}
