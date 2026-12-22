package com.dailyprogress.app.ai.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseParserTest {
    @Test fun `data lines make an event at the blank line`() {
        val parser = SseParser()
        assertNull(parser.feed("""data: {"choices":[{"delta":{"content":"你"}}]}"""))
        assertEquals("""{"choices":[{"delta":{"content":"你"}}]}""", parser.feed(""))
    }

    @Test fun `comments and other fields are ignored`() {
        val parser = SseParser()
        assertNull(parser.feed(": keep-alive"))
        assertNull(parser.feed("event: message"))
        assertNull(parser.feed("id: 3"))
        assertNull(parser.feed("data: [DONE]"))
        assertEquals("[DONE]", parser.feed(""))
        assertNull(parser.feed(""))
    }

    @Test fun `an event without a closing blank line comes out at the end`() {
        val parser = SseParser()
        assertNull(parser.feed("data: x"))
        assertEquals("x", parser.end())
        assertNull(parser.end())
    }

    @Test fun `several data lines in one event are joined with newlines`() {
        val parser = SseParser()
        parser.feed("data: a")
        parser.feed("data:b")
        assertEquals("a\nb", parser.feed(""))
    }
}
