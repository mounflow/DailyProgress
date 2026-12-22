package com.dailyprogress.app.domain.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class EntryMarkdownTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val created = Instant.parse("2026-12-19T13:04:00Z")      // 上海 21:04
    private val updated = Instant.parse("2026-12-19T13:30:00Z")

    private fun entry(
        title: String? = "显示用的标题", content: String = "正文原样", category: String? = "技术", tags: List<String> = listOf("C语言", "Linux"),
        id: Long = 5, createdAt: Instant = created, updatedAt: Instant = updated,
    ) = WorkspaceEntry(id = id, title = title, content = content, category = category, tags = tags, createdAt = createdAt, updatedAt = updatedAt)

    private fun artifact(id: Long, type: ArtifactType, title: String, content: String, at: Instant) =
        Artifact(id = id, title = title, content = content, type = type, sourceEntryIds = listOf(5L), createdAt = at, updatedAt = at)

    @Test fun `the file has a title, times, category, tags, the body and every artifact in order`() {
        // 传进来的成果新的在前：文件里从旧到新
        val artifacts = listOf(
            artifact(2, ArtifactType.PROBLEM_ANALYSIS, "后来的", "后来\n的正文", created.plus(Duration.ofHours(2))),
            artifact(1, ArtifactType.TECH_NOTE, "成果的标题", "成果的正文", created.plus(Duration.ofHours(1))),
        )
        assertEquals(
            """
            # 显示用的标题

            创建时间：2026-12-19 21:04
            更新时间：2026-12-19 21:30
            分类：技术
            标签：C语言、Linux

            正文原样

            ---

            ## 技术笔记：成果的标题

            成果的正文

            ## 问题分析与解决方案：后来的

            后来
            的正文
            """.trimIndent() + "\n",
            EntryMarkdown.render(entry(), artifacts, zone),
        )
    }

    @Test fun `missing category and tags leave no empty lines`() {
        assertEquals(
            """
            # 显示用的标题

            创建时间：2026-12-19 21:04
            更新时间：2026-12-19 21:30

            正文原样
            """.trimIndent() + "\n",
            EntryMarkdown.render(entry(category = null, tags = emptyList()), emptyList(), zone),
        )
        // 没有成果就不写分隔线
        assertEquals(
            """
            # 标题

            创建时间：2026-12-19 21:04
            更新时间：2026-12-19 21:30
            分类：技术

            正文
            """.trimIndent() + "\n",
            EntryMarkdown.render(entry("标题", "正文", tags = emptyList()), emptyList(), zone),
        )
    }

    @Test fun `without a title the heading is the first line of the body`() {
        val text = EntryMarkdown.render(entry(title = null, content = "\n  第一行是名字  \n\n第二行\n", category = null, tags = emptyList()), emptyList(), zone)
        // 正文原样，不多不少（开头的空行、缩进都在）
        assertEquals("# 第一行是名字\n\n创建时间：2026-12-19 21:04\n更新时间：2026-12-19 21:30\n\n" + "\n  第一行是名字  \n\n第二行\n", text)
    }

    @Test fun `file names drop characters a file name cannot have`() {
        assertEquals("2026-12-19 abcdefghij.md", EntryMarkdown.fileName(entry("a/b\\c:d*e?f\"g<h>i|j"), zone))
        assertEquals("2026-12-19 标题.md", EntryMarkdown.fileName(entry("  ...标题...  "), zone))
        assertEquals("2026-12-19 v1.0 笔记.md", EntryMarkdown.fileName(entry("v1.0 笔记"), zone))     // 中间的点留着
        assertEquals("2026-12-19 第一行 第二行.md", EntryMarkdown.fileName(entry("第一行\n第二行"), zone))
        assertEquals("2026-12-19 ？？啦.md", EntryMarkdown.fileName(entry("？？啦"), zone))               // 全角的问号是允许的
        assertEquals("2026-12-19 记录 5.md", EntryMarkdown.fileName(entry("???"), zone))                // 去完什么都不剩，也用 ID
    }

    @Test fun `artifacts are listed oldest first, and by id when created at the same time`() {
        val same = created.plus(Duration.ofHours(1))
        val md = EntryMarkdown.render(entry("标题"), listOf(
            artifact(3, ArtifactType.TECH_NOTE, "乙", "乙的正文", same),
            artifact(2, ArtifactType.TECH_NOTE, "丙", "丙的正文", created.plus(Duration.ofHours(2))),
            artifact(1, ArtifactType.TECH_NOTE, "甲", "甲的正文", same),
        ), zone)
        val positions = listOf("甲的正文", "乙的正文", "丙的正文").map { md.indexOf(it) }
        assertTrue("应该按创建时间、同一时间按 id 从小到大：$positions", positions[0] in 0 until positions[1] && positions[1] < positions[2])
    }

    @Test fun `without a title the file is named after the id`() {
        assertEquals("2026-12-19 记录 5.md", EntryMarkdown.fileName(entry(null), zone))
        assertEquals("2026-12-19 记录 5.md", EntryMarkdown.fileName(entry("   "), zone))
    }

    @Test fun `the date in the name is the day the entry was created on this device`() {
        // 上海时间已经是 12 月 20 日凌晨 1 点
        val late = Instant.parse("2026-12-19T17:00:00Z")
        assertEquals("2026-12-20 标题.md", EntryMarkdown.fileName(entry("标题", createdAt = late), zone))
        assertEquals("2026-12-19 标题.md", EntryMarkdown.fileName(entry("标题", createdAt = late), ZoneId.of("UTC")))
        // 是创建那天，不是更新那天
        assertEquals("2026-12-20 标题.md", EntryMarkdown.fileName(entry("标题", createdAt = late, updatedAt = Instant.parse("2026-12-25T00:00:00Z")), zone))
    }

    @Test fun `a very long title is cut so the file name still fits`() {
        val cjk = EntryMarkdown.fileName(entry("很".repeat(100)), zone)
        assertEquals("2026-12-19 ", cjk.take(11))
        assertTrue(cjk.endsWith(".md"))
        assertTrue("中文名：${cjk.toByteArray().size} 字节", cjk.toByteArray().size <= 200)

        val emoji = EntryMarkdown.fileName(entry("😀".repeat(100)), zone)
        assertTrue("emoji 名：${emoji.toByteArray().size} 字节", emoji.toByteArray().size <= 200)
        assertTrue(emoji.endsWith(".md"))
        // 没有把一个 emoji 切成两半：名字里只有一对一对的高位、低位代理
        val only = emoji.removePrefix("2026-12-19 ").removeSuffix(".md")
        assertTrue(only.chunked(2).all { it.length == 2 && Character.isHighSurrogate(it[0]) && Character.isLowSurrogate(it[1]) })
    }
}
