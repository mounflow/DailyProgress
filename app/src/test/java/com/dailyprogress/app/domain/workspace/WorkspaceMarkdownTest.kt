package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipInputStream

class WorkspaceMarkdownTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private fun day(name: String): Instant = LocalDate.parse(name).atTime(21, 4).atZone(zone).toInstant()
    private fun entry(id: Long, title: String?, content: String = "正文", created: String = "2026-12-19", deletedAt: Instant? = null, tags: List<String> = emptyList()) = WorkspaceEntry(
        id = id, title = title, content = content, tags = tags, createdAt = day(created), updatedAt = day(created), deletedAt = deletedAt,
    )
    private fun artifact(id: Long, title: String, sources: List<Long>, type: ArtifactType = ArtifactType.TECH_NOTE, saved: String = "2026-12-20", content: String = "成果的正文", deletedAt: Instant? = null) = Artifact(
        id = id, title = title, content = content, type = type, sourceEntryIds = sources, createdAt = day(saved).minusSeconds(3600), updatedAt = day(saved), deletedAt = deletedAt,
    )

    @Test fun `one file per entry, each carrying its own artifacts`() {
        val first = entry(1, "C语言笔记", "malloc 和 free", tags = listOf("C语言"))
        val second = entry(2, null, "第一行是名字\n第二行")
        val trashed = entry(3, "回收站里的", deletedAt = day("2026-12-21"))
        val files = WorkspaceMarkdown.files(
            listOf(trashed, second, first),
            listOf(
                artifact(11, "输入框的取舍", listOf(1), ArtifactType.PROBLEM_ANALYSIS),
                artifact(10, "C语言的成果", listOf(1), saved = "2026-12-19"),
                artifact(12, "另一条的成果", listOf(2), ArtifactType.WEEKLY_REVIEW),
                artifact(13, "回收站里的成果", listOf(1), deletedAt = day("2026-12-21")),
            ),
            zone,
        )
        // 没有标题的记录，文件名用 ID（设计 5.4）
        assertEquals(listOf("2026-12-19 C语言笔记.md", "2026-12-19 记录 2.md"), files.map { it.first })
        // 内容和单独导出一条记录一模一样：成果从旧到新
        assertEquals(EntryMarkdown.render(first, listOf(artifact(11, "输入框的取舍", listOf(1), ArtifactType.PROBLEM_ANALYSIS), artifact(10, "C语言的成果", listOf(1), saved = "2026-12-19")), zone), files[0].second)
        assertEquals(EntryMarkdown.render(second, listOf(artifact(12, "另一条的成果", listOf(2), ArtifactType.WEEKLY_REVIEW)), zone), files[1].second)
    }

    @Test fun `artifacts without an exported entry get a file of their own`() {
        val entry = entry(1, "记录", "正文")
        val files = WorkspaceMarkdown.files(
            listOf(entry, entry(3, "回收站里的", deletedAt = day("2026-12-21"))),
            listOf(
                artifact(21, "每日复盘", emptyList(), ArtifactType.DAILY_REVIEW, saved = "2026-12-21"),          // 本来就没有来源记录
                artifact(22, "来源已经删了的", listOf(3), saved = "2026-12-21"),                                  // 来源记录在回收站里，没有导出
                artifact(23, "几个来源里的一个还在", listOf(3, 1), saved = "2026-12-21"),                          // 跟着还在的那条走
            ),
            zone,
        )
        assertEquals(listOf("2026-12-19 记录.md", "2026-12-21 每日复盘：每日复盘.md", "2026-12-21 技术笔记：来源已经删了的.md"), files.map { it.first })
        assertEquals(WorkspaceMarkdown.artifact(artifact(21, "每日复盘", emptyList(), ArtifactType.DAILY_REVIEW, saved = "2026-12-21"), zone), files[1].second)
        assertEquals(WorkspaceMarkdown.artifact(artifact(22, "来源已经删了的", listOf(3), saved = "2026-12-21"), zone), files[2].second)
        assertTrue(files[0].second.contains("几个来源里的一个还在"))                                // 没有再单独出一个文件
    }

    @Test fun `names lose illegal characters and duplicates get a number`() {
        val files = WorkspaceMarkdown.files(
            listOf(entry(1, "a/b: 标题"), entry(2, "a b  标题"), entry(3, "a/b: 标题"), entry(4, "a b 标题"), entry(5, null)),
            listOf(artifact(31, "很长的成果".repeat(20), emptyList(), saved = "2026-12-21"), artifact(32, "???", emptyList(), saved = "2026-12-21"), artifact(33, "同一?个", emptyList(), saved = "2026-12-21"), artifact(34, "同一个", emptyList(), saved = "2026-12-21")),
            zone,
        )
        assertEquals(
            listOf("2026-12-19 ab 标题.md", "2026-12-19 a b 标题.md", "2026-12-19 ab 标题 (2).md", "2026-12-19 a b 标题 (2).md", "2026-12-19 记录 5.md"),
            files.take(5).map { it.first },
        )
        val rest = files.drop(5).map { it.first }
        // 去完什么都不剩的用 ID；半角的问号会被去掉，于是 33 和 34 撞了名：后来的加 (2)
        assertEquals("2026-12-21 技术笔记：成果 32.md", rest[1])
        assertEquals("2026-12-21 技术笔记：同一个.md", rest[2])
        assertEquals("2026-12-21 技术笔记：同一个 (2).md", rest[3])
        assertTrue(rest[0], rest[0].startsWith("2026-12-21 技术笔记：很长") && rest[0].endsWith(".md"))
        // 文件名都不超过 200 个字节，也各不相同
        for ((name, _) in files) assertTrue("$name 有 ${name.toByteArray().size} 字节", name.toByteArray().size <= 200)
        assertEquals(files.size, files.map { it.first }.toSet().size)
    }

    @Test fun `a number that is already taken by a real title is skipped`() {
        val files = WorkspaceMarkdown.files(listOf(entry(1, "笔记"), entry(2, "笔记 (2)"), entry(3, "笔记")), emptyList(), zone)
        assertEquals(listOf("2026-12-19 笔记.md", "2026-12-19 笔记 (2).md", "2026-12-19 笔记 (3).md"), files.map { it.first })
    }

    @Test fun `long titles that would share a name still get a file each`() {
        val long = "很长".repeat(150)
        val files = WorkspaceMarkdown.files(listOf(entry(1, long), entry(2, long), entry(3, long)), emptyList(), zone)
        val names = files.map { it.first }
        assertEquals(3, names.toSet().size)
        assertTrue(names[1].endsWith(" (2).md"))
        assertTrue(names[2].endsWith(" (3).md"))
        // 序号要留出地方：截短的是标题，不是序号
        for (name in names) assertTrue("$name 有 ${name.toByteArray().size} 字节", name.toByteArray().size <= 200)
    }

    @Test fun `a zip holds every file with its name`() {
        val files = listOf(
            "2026-12-19 C语言笔记.md" to "# C语言笔记\n\n正文\n",
            "2026-12-20 第一行是名字.md" to "# 第一行是名字\n\n第二行\n",
            "2026-12-21 每日复盘：每日复盘.md" to "# 每日复盘\n\n今天做了……\n",
        )
        val bytes = ByteArrayOutputStream()
        WorkspaceMarkdown.writeZip(files, bytes)
        val read = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                read[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        assertEquals(files, read.map { it.key to it.value })
    }

    @Test fun `a single artifact is a markdown file of its own`() {
        val artifact = artifact(41, "每周复盘", listOf(1), ArtifactType.WEEKLY_REVIEW, saved = "2026-12-21", content = "这一周做了三件事。")
        assertEquals(
            "# 每周复盘\n\n类型：每周复盘\n创建时间：2026-12-21 20:04\n更新时间：2026-12-21 21:04\n\n这一周做了三件事。\n",
            WorkspaceMarkdown.artifact(artifact, zone),
        )
        assertEquals("2026-12-21 每周复盘：每周复盘.md", WorkspaceMarkdown.artifactFileName(artifact, zone))
        assertEquals("2026-12-20 技术笔记：ab 标题.md", WorkspaceMarkdown.artifactFileName(artifact(42, "a/b: 标题  ", emptyList()), zone))
        assertEquals("2026-12-20 技术笔记：成果 43.md", WorkspaceMarkdown.artifactFileName(artifact(43, "???", emptyList()), zone))
    }
}
