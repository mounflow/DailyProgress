package com.dailyprogress.app.domain.usecase.workspace

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.workspace.EntryFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class WorkspaceFilterTest {
    private val zone = ZoneOffset.UTC

    private fun entry(id: Long, title: String?, content: String, category: String? = null, tags: List<String> = emptyList(), at: String = "2026-12-20T08:00:00Z") = EntryRow(
        WorkspaceEntry(id = id, title = title, content = content, category = category, tags = tags, createdAt = Instant.parse(at), updatedAt = Instant.parse(at)),
        name = title ?: "", excerpt = "", artifactCount = 0,
    )

    private fun artifact(id: Long, title: String, content: String, type: ArtifactType = ArtifactType.TECH_NOTE) = ArtifactRow(
        Artifact(id = id, title = title, content = content, type = type, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH), sourceCount = 0,
    )

    @Test fun `artifacts match on title or content in any case`() {
        val a = artifact(1, "Compose 笔记", "正文")
        val b = artifact(2, "别的东西", "讲到 ROOM 的事")
        val c = artifact(3, "无关", "无关")
        val both = artifact(4, "Compose 和 Room", "两个词都有")
        // 每个关键词都要出现在同一条成果的标题或正文里
        assertEquals(listOf(both), WorkspaceFilter.artifacts(listOf(a, b, c, both), "compose ROOM", null))
        assertTrue(WorkspaceFilter.artifacts(listOf(a, b, c), "compose ROOM", null).isEmpty())
        assertEquals(listOf(a), WorkspaceFilter.artifacts(listOf(a, b, c), "COMPOSE", null))
        assertEquals(listOf(b), WorkspaceFilter.artifacts(listOf(a, b, c), "room", null))
        assertEquals(listOf(a, b, c), WorkspaceFilter.artifacts(listOf(a, b, c), "   ", null))
        assertTrue(WorkspaceFilter.artifacts(listOf(a, b, c), "没有这个词", null).isEmpty())
    }

    @Test fun `the type filter keeps one type`() {
        val a = artifact(1, "甲", "x")
        val b = artifact(2, "乙", "x", ArtifactType.DAILY_REVIEW)
        val c = artifact(3, "丙", "x", ArtifactType.DAILY_REVIEW)
        assertEquals(listOf(b, c), WorkspaceFilter.artifacts(listOf(a, b, c), "", ArtifactType.DAILY_REVIEW))
        assertEquals(listOf(a, b, c), WorkspaceFilter.artifacts(listOf(a, b, c), "", null))
    }

    @Test fun `type and search work together`() {
        val a = artifact(1, "甲", "讲了 compose")
        val b = artifact(2, "乙 compose", "x", ArtifactType.DAILY_REVIEW)
        val c = artifact(3, "丙", "compose", ArtifactType.DAILY_REVIEW)
        assertEquals(listOf(b, c), WorkspaceFilter.artifacts(listOf(a, b, c), "COMPOSE", ArtifactType.DAILY_REVIEW))
    }

    @Test fun `entries are searched and filtered together`() {
        val a = entry(1, "Compose 笔记", "正文", category = "技术", tags = listOf("x"))
        val b = entry(2, "另一个", "compose 内容", category = "生活", tags = listOf("y"), at = "2026-12-18T08:00:00Z")
        val c = entry(3, "第三", "无关", category = "技术", tags = listOf("y"), at = "2026-12-10T08:00:00Z")
        val rows = listOf(a, b, c)
        assertEquals(listOf(a, b), WorkspaceFilter.entries(rows, "COMPOSE", EntryFilters(), zone))
        assertEquals(listOf(b), WorkspaceFilter.entries(rows, "  内容   compose ", EntryFilters(), zone))    // 两个关键词都要在同一条里
        assertTrue(WorkspaceFilter.entries(rows, "内容 笔记", EntryFilters(), zone).isEmpty())           // 各占一条不算
        assertEquals(listOf(a), WorkspaceFilter.entries(rows, "compose", EntryFilters(category = "技术"), zone))
        assertEquals(listOf(b, c), WorkspaceFilter.entries(rows, "", EntryFilters(tags = setOf("y")), zone))
        assertEquals(listOf(c), WorkspaceFilter.entries(rows, "", EntryFilters(category = "技术", tags = setOf("y")), zone))
        assertEquals(listOf(a, b), WorkspaceFilter.entries(rows, "", EntryFilters(from = LocalDate.of(2026, 12, 18)), zone))
        assertEquals(listOf(b), WorkspaceFilter.entries(rows, "", EntryFilters(from = LocalDate.of(2026, 12, 18), to = LocalDate.of(2026, 12, 18)), zone))
    }

}
