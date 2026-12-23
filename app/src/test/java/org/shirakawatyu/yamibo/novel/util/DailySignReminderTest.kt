package org.shirakawatyu.yamibo.novel.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailySignReminderTest {
    @Test fun onlyConfirmedUnsignedDayReminds() {
        val today = "2026-12-24"
        assertTrue(shouldRemindSign(TodaySignStatus.NOT_SIGNED, today, null))
        assertTrue(shouldRemindSign(TodaySignStatus.NOT_SIGNED, today, "2026-12-23"))
        assertFalse(shouldRemindSign(TodaySignStatus.NOT_SIGNED, today, today))
        assertFalse(shouldRemindSign(TodaySignStatus.SIGNED, today, null))
        assertFalse(shouldRemindSign(TodaySignStatus.UNKNOWN, today, null))
        assertFalse(shouldRemindSign(null, today, null))
    }
}
