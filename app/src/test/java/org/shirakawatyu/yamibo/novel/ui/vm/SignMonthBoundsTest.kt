package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignMonthBoundsTest {
    @Test fun futureMonthsAndYearsStopAtTheForumMonth() {
        assertEquals(2026 to 12, boundedSignMonth(2027, 1, 20261218))
        assertEquals(2027 to 1, boundedSignMonth(2027, 2, 20270101))
        assertEquals(2026 to 12, boundedSignMonth(2026, 13, 20261218))
        assertFalse(SignPageState(today = 20261218).canGoToNextMonth)
    }

    @Test fun olderMonthsStillAllowNextAndRespectYearBoundaries() {
        assertEquals(2026 to 12, boundedSignMonth(2026, 12, 20270101))
        assertEquals(2026 to 11, boundedSignMonth(2026, 11, 20261218))
        assertTrue(SignPageState(today = 20270101, year = 2026, month = 12).canGoToNextMonth)
    }
}
