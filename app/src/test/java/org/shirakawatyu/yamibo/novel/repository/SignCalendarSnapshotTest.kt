package org.shirakawatyu.yamibo.novel.repository

import org.junit.Assert.*
import org.junit.Test

class SignCalendarSnapshotTest {
    @Test
    fun reopeningUsesSameDayCoverageButNeverUnloadedMonths() {
        val snapshot = SignCalendarSnapshot(20261224, 202612, setOf(20261222, 20261223))
        val reopened = SignCalendarSnapshot.decode(snapshot.encode(), 20261224)
        assertEquals(snapshot, reopened)
        assertTrue(reopened!!.covers(2026, 12))
        assertFalse(reopened.covers(2026, 11))
        assertFalse(reopened.covers(2027, 1))
        assertNull(SignCalendarSnapshot.decode(snapshot.encode(), 20261225))
    }

    @Test
    fun olderMonthAndNewlyConfirmedSignPreserveKnownDates() {
        val original = SignCalendarSnapshot(20261224, 202612, setOf(20261223))
        val older = SignCalendarSnapshot(20261224, 202611, setOf(20261130, 20261224))
        val merged = original.merge(older)
        assertEquals(setOf(20261130, 20261223, 20261224), merged.signedDates)
        assertTrue(merged.covers(2026, 11))
        assertTrue(merged.covers(2026, 12))
    }

    @Test
    fun rejectsMalformedOrFutureDataAndCanCacheEmptyResults() {
        assertNull(SignCalendarSnapshot.decode("20261224|202613|", 20261224))
        assertNull(SignCalendarSnapshot.decode("20261224|202612|20261225", 20261224))
        assertNull(SignCalendarSnapshot.decode("20261224|202612|abc", 20261224))
        val empty = SignCalendarSnapshot(20261224, 202612, emptySet())
        assertEquals(empty, SignCalendarSnapshot.decode(empty.encode(), 20261224))
    }
}