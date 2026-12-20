package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.testutil.Fixtures.d
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodsTest {
    @Test fun `a week runs from Monday to Sunday`() {
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), Periods.weekOf(d("2026-12-19")))
        assertEquals(DateRange(d("2026-12-14"), d("2026-12-20")), Periods.weekOf(d("2026-12-14")))
    }

    @Test fun `a month is the calendar month`() {
        assertEquals(DateRange(d("2026-12-01"), d("2026-12-31")), Periods.monthOf(d("2026-12-19")))
        assertEquals(DateRange(d("2027-02-01"), d("2027-02-28")), Periods.monthOf(d("2027-02-10")))
    }

    @Test fun `shift moves whole weeks and months`() {
        assertEquals(d("2026-12-12"), Periods.shift(d("2026-12-19"), TrendUnit.WEEK, -1))
        assertEquals(d("2027-01-19"), Periods.shift(d("2026-12-19"), TrendUnit.MONTH, 1))
        assertEquals(d("2027-02-28"), Periods.shift(d("2027-01-31"), TrendUnit.MONTH, 1))
    }

    @Test fun `the history window starts on the first of the month two months back`() {
        assertEquals(d("2026-10-01"), Periods.historyWindowStart(d("2026-12-19")))
        assertEquals(d("2025-11-01"), Periods.historyWindowStart(d("2026-01-05")))
    }
}
