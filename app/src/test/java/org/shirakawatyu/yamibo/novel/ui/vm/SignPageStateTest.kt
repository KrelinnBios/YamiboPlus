package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SignPageParser
import org.shirakawatyu.yamibo.novel.repository.SignRepository

class SignPageStateTest {
    @Test
    fun calendarDoesNotDependOnPluginAndUsesMondayFirst() {
        val state = SignPageState(today = 20240229, signedDates = setOf(20240101, 20240229))
        val days = state.calendar()
        assertEquals(3, days.takeWhile { it == null }.size)
        assertEquals(29, days.filterNotNull().size)
        assertTrue(days.last()!!.today && days.last()!!.signed)
        assertFalse(days.first { it != null }!!.signed)
        assertTrue(state.signedToday)
    }

    @Test
    fun previousMonthNeverMovesTodaysMarkerOrReusesWrongHoliday() {
        val details = SignPageParser.parse("""
            <table id="tablehead"><tr><th>2026年12月</th></tr></table>
            <table id="tablebody"><tr><td><div class="day">1</div><div class="holiday">节日</div></td></tr></table>
        """)
        val state = SignPageState(today = 20261201, signedDates = setOf(20261201), details = details)
        assertEquals("节日", state.calendar().filterNotNull().first().holiday)
        val previous = state.copy(month = 11)
        assertEquals(6, previous.calendar().takeWhile { it == null }.size)
        assertTrue(previous.calendar().filterNotNull().none { it.today || it.signed || it.holiday.isNotEmpty() })
        assertTrue(previous.signedToday)
    }

    @Test
    fun returningFromWebIsNotProofOfSignIn() {
        val state = SignPageState(today = 20261201, signedDates = setOf(20261130))
        assertFalse(state.signedToday)
        val refreshed = state.copy(signedDates = state.signedDates + 20261201)
        assertTrue(refreshed.signedToday)
        assertTrue(refreshed.calendar().filterNotNull().single { it.today }.signed)
    }

    @Test
    fun streakCountsFromTodayOrYesterdayAcrossMonthBoundary() {
        val signed = setOf(20260227, 20260228, 20260301)
        assertEquals(3, computeSignStreak(signed, today = 20260301))
        assertEquals(3, computeSignStreak(signed, today = 20260302))
        assertEquals(0, computeSignStreak(signed, today = 20260303))
        assertEquals(4, SignPageState(today = 20260302, signedDates = signed + 20260302).streakDays)
    }

    @Test
    fun capturedSignDetailsAreIsolatedByAccount() {
        SignRepository.clearCapturedDetails()
        val dataA = SignPageParser.parse("""
            <table id="tablehead"><tr><th>2026年12月</th></tr></table>
            <table id="tablebody"><tr><td><div class="day">18</div></td></tr></table>
            <div id="tblist"><div class="hui-media-content"><a href="home.php?mod=space&uid=9">坛友A</a></div></div>
        """)
        SignRepository.rememberCapturedDetails("1001", dataA, "2026-12-24")
        assertEquals("坛友A", SignRepository.getCapturedDetails("1001", "2026-12-24")?.records?.single()?.username)
        assertNull(SignRepository.getCapturedDetails("1002", "2026-12-24"))
        assertNull(SignRepository.getCapturedDetails("1001", "2026-12-25"))
        SignRepository.clearCapturedDetails()
    }
}
