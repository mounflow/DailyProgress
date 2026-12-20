package com.dailyprogress.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Test

class DayTitleTest {
    @Test fun `today's title splits into today and the date`() { assertEquals("今天" to "12月19日 周六", splitDayTitle("今天 · 12月19日 周六")) }
    @Test fun `another day splits into the date and the weekday`() { assertEquals("12月18日" to "周五", splitDayTitle("12月18日 周五")) }
    @Test fun `a title that does not split stays on one line`() { assertEquals("某一天" to null, splitDayTitle("某一天")) }
}
