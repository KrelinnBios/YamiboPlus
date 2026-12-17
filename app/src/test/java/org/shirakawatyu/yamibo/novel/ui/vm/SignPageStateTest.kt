package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SignPageParser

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
}
