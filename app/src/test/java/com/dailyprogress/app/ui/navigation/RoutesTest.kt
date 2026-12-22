package com.dailyprogress.app.ui.navigation

import com.dailyprogress.app.domain.model.ArtifactType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class RoutesTest {
    @Test fun `the chat routes are built from their parts`() {
        assertEquals("conversation/7", Routes.conversation(7))
        assertEquals("ai/discuss/3", Routes.aiDiscuss(3))
        assertEquals("ai/discuss-together/3?ids=3,5,9", Routes.aiDiscussTogether(3, listOf(3L, 5L, 9L)))
        assertEquals("ai/organize/3?type=KEY_POINTS&ids=5,9", Routes.aiOrganize(3, ArtifactType.KEY_POINTS, listOf(5L, 9L)))
        assertEquals("ai/review-day/2026-12-22", Routes.aiReviewDay(LocalDate.parse("2026-12-22")))
        assertEquals("ai/review-week/2026-12-21", Routes.aiReviewWeek(LocalDate.parse("2026-12-21")))
    }

    @Test fun `the route patterns and the builders agree`() {
        fun fills(pattern: String, vararg values: String): String {
            var text = pattern
            values.forEach { text = text.replaceFirst("\\{[a-zA-Z]+}".toRegex(), it) }
            return text
        }
        assertEquals(Routes.aiDiscuss(3), fills(Routes.AI_DISCUSS, "3"))
        assertEquals(Routes.aiDiscussTogether(3, listOf(5L)), fills(Routes.AI_DISCUSS_TOGETHER, "3", "5"))
        assertEquals(Routes.aiOrganize(3, ArtifactType.KEY_POINTS, listOf(5L)), fills(Routes.AI_ORGANIZE, "3", "KEY_POINTS", "5"))
        assertEquals(Routes.aiReviewDay(LocalDate.parse("2026-12-22")), fills(Routes.AI_REVIEW_DAY, "2026-12-22"))
        assertEquals(Routes.aiReviewWeek(LocalDate.parse("2026-12-21")), fills(Routes.AI_REVIEW_WEEK, "2026-12-21"))
        assertEquals(Routes.conversation(7), fills(Routes.CONVERSATION, "7"))
        assertEquals("ai/coach", Routes.AI_COACH)
    }

    @Test fun `record ids in a route are comma separated, and unreadable ones are dropped`() {
        assertEquals(listOf(1L, 2L, 3L), routeIds("1,2,3"))
        assertEquals(emptyList<Long>(), routeIds(""))
        assertEquals(emptyList<Long>(), routeIds(null))
        assertEquals(listOf(1L, 2L), routeIds(" 1 ,x,,2,2.0,99999999999999999999 "))
    }
}
