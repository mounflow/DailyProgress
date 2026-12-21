package com.dailyprogress.app.model

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class AttachmentTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `attachments round trip through json`() {
        val list = listOf(
            Attachment("entry", id = 42, title = "kmalloc 和 malloc 的区别", chars = 1204, truncated = true, note = "命中的词：malloc"),
            Attachment("dayStats", date = "2026-12-20"),
            Attachment("periodStats", from = "2026-12-14", to = "2026-12-20"),
        )
        val text = json.encodeToString(ListSerializer(Attachment.serializer()), list)
        assertEquals(list, json.decodeFromString(ListSerializer(Attachment.serializer()), text))
    }

    @Test fun `missing optional fields and unknown fields are fine`() {
        val a = json.decodeFromString(Attachment.serializer(), """{"type":"entry","truncated":true,"somethingNew":1}""")
        assertEquals(Attachment("entry", truncated = true), a)
    }
}
