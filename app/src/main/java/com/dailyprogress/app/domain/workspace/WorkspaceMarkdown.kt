package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.WorkspaceEntry
import java.io.OutputStream
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 工作区的 Markdown 导出（设计文档 5.4）：每条不在回收站里的记录一个文件，带着它的成果（内容同 [EntryMarkdown.render]）；
 * 不属于任何一条导出记录的成果（本来就没有来源，或者来源记录都找不到了）各自一个文件。全部打成一个 ZIP。
 */
object WorkspaceMarkdown {
    /** 文件名 → 内容。文件名各不相同；记录的文件在前（从旧到新），剩下的是自己成一个文件的成果 */
    fun files(entries: List<WorkspaceEntry>, artifacts: List<Artifact>, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, String>> {
        val liveEntries = entries.filter { it.deletedAt == null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val liveArtifacts = artifacts.filter { it.deletedAt == null }.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val carried = HashSet<Long>()                      // 已经跟着某条记录进了文件的成果
        val files = ArrayList<Pair<String, String>>()
        for (entry in liveEntries) {
            val own = liveArtifacts.filter { entry.id in it.sourceEntryIds }
            own.forEach { carried += it.id }
            files += EntryMarkdown.fileName(entry, zone) to EntryMarkdown.render(entry, own, zone)
        }
        for (artifact in liveArtifacts) {
            if (artifact.id !in carried) files += artifactFileName(artifact, zone) to artifact(artifact, zone)
        }
        return withUniqueNames(files)
    }

    /** 一个成果单独是一个文件：一级标题是成果的标题，然后是类型、创建与更新时间、正文原样 */
    fun artifact(artifact: Artifact, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
        append("# ").append(artifact.title).append("\n\n")
        append("类型：").append(artifact.type.label).append('\n')
        append("创建时间：").append(EntryMarkdown.time(artifact.createdAt, zone)).append('\n')
        append("更新时间：").append(EntryMarkdown.time(artifact.updatedAt, zone)).append("\n\n")
        append(artifact.content)
        if (!artifact.content.endsWith("\n")) append('\n')
    }

    /** “2026-12-21 每周复盘：这一周的复盘.md”：保存那天（设备时区）、类型、标题。标题的清理办法同记录的文件名 */
    fun artifactFileName(artifact: Artifact, zone: ZoneId = ZoneId.systemDefault()): String {
        val title = EntryRules.cleanLine(artifact.title)?.let(EntryMarkdown::safeName)?.ifEmpty { null } ?: "成果 ${artifact.id}"
        return EntryMarkdown.fit("${EntryMarkdown.day(artifact.updatedAt, zone)} ${artifact.type.label}：$title") + ".md"
    }

    /** 把这些文件写成一个 ZIP（文件名用 UTF-8）。写完会关掉这个流 */
    fun writeZip(files: List<Pair<String, String>>, out: OutputStream) {
        ZipOutputStream(out, Charsets.UTF_8).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    /**
     * 名字撞了的后面试着加“ (2)”“ (3)”，加到不撞为止（ZIP 里不许有重名的条目）。
     * 加了序号的名字可能本来就是一个标题（“笔记 (2)”），很长的标题截短以后也可能撞：所以是接着往后试，不是只试一次
     */
    private fun withUniqueNames(files: List<Pair<String, String>>): List<Pair<String, String>> {
        val seen = HashSet<String>()
        return files.map { (name, content) ->
            val stem = name.removeSuffix(".md")
            var candidate = name
            var number = 1
            while (!seen.add(candidate)) candidate = EntryMarkdown.numbered(stem, ++number)
            candidate to content
        }
    }
}
