package com.dailyprogress.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryRulesTest {
    @Test fun `a blank content is the only thing that cannot be saved`() {
        assertEquals(EntryProblem.EMPTY_CONTENT, EntryRules.problem("  \n\t "))
        assertNull(EntryRules.problem("a"))
    }

    @Test fun `the name falls back to the first line that has text`() {
        assertEquals("第二行有字", EntryRules.displayName(null, "\n\n  第二行有字  \n第三行"))
        assertEquals("标题", EntryRules.displayName("标题", "\n\n正文"))
        assertEquals(EntryRules.NO_TITLE, EntryRules.displayName(null, " \n "))
    }

    @Test fun `titles, categories and tags are cleaned and capped`() {
        assertNull(EntryRules.cleanLine("  "))
        assertEquals("技术", EntryRules.cleanLine("  技术 "))
        assertEquals(listOf("a", "b"), EntryRules.cleanTags(listOf(" a ", "", "a", "b")))
        assertEquals((1..10).map { "标签$it" }, EntryRules.cleanTags((1..11).map { "标签$it" }))
    }

    @Test fun `the limits count characters not bytes`() {
        assertEquals("😀😀", EntryRules.limit("😀😀😀", 2))
        val body = "😀".repeat(EntryRules.MAX_CONTENT)
        assertEquals(body, EntryRules.limit(body, EntryRules.MAX_CONTENT))
    }

    @Test fun `the excerpt is the first two lines that have text`() {
        assertEquals("第一行\n第二行", EntryRules.excerpt("\n\n第一行\n\n第二行\n第三行"))
        assertEquals("只有一行", EntryRules.excerpt("  只有一行  "))
        assertEquals("", EntryRules.excerpt(" \n "))
    }
}
