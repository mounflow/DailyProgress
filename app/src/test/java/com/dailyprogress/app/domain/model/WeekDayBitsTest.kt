package com.dailyprogress.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class WeekDayBitsTest {
    @Test fun `monday is 1 and sunday is 64`() {
        assertEquals(1, WeekDayBits.encode(setOf(DayOfWeek.MONDAY)))
        assertEquals(64, WeekDayBits.encode(setOf(DayOfWeek.SUNDAY)))
    }

    @Test fun `encode and decode round trip`() {
        val all = DayOfWeek.entries.toSet()
        assertEquals(127, WeekDayBits.encode(all))
        assertEquals(all, WeekDayBits.decode(127))
        assertEquals(emptySet<DayOfWeek>(), WeekDayBits.decode(0))
    }
}
