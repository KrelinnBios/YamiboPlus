package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateMessageRefreshTest {
    @Test
    fun refreshSlowsDownAndStopsAfterFiveMinutes() {
        assertEquals(5_000L, privateMessageRefreshDelay(0))
        assertEquals(5_000L, privateMessageRefreshDelay(59_999))
        assertEquals(15_000L, privateMessageRefreshDelay(60_000))
        assertEquals(15_000L, privateMessageRefreshDelay(179_999))
        assertEquals(30_000L, privateMessageRefreshDelay(180_000))
        assertEquals(30_000L, privateMessageRefreshDelay(299_999))
        assertNull(privateMessageRefreshDelay(300_000))
        assertNull(privateMessageRefreshDelay(900_000))
    }

    @Test
    fun foregroundBadgePollIsRateLimitedPerAccount() {
        assertFalse(isMessageBadgeRefreshDue(true, 0, 299_999_000_000L, false))
        assertTrue(isMessageBadgeRefreshDue(true, 0, 300_000_000_000L, false))
        assertTrue(isMessageBadgeRefreshDue(false, 0, 1, false))
        assertTrue(isMessageBadgeRefreshDue(true, 0, 1, true))
        assertEquals(30_000L, MESSAGE_BADGE_TICK_MS)
    }

    @Test
    fun badgeChecksUseForegroundRootAndMessageTransitions() {
        val chat = "NativePrivateMessagePage/{url}"
        val messages = "NativeMessageCenterPage"
        assertTrue(shouldCheckMessageBadge(null, "BBSPage"))
        assertTrue(shouldCheckMessageBadge("MinePage", messages))
        assertTrue(shouldCheckMessageBadge(chat, messages))
        assertTrue(shouldCheckMessageBadge(chat, "NativeUserProfilePage/{uid}"))
        assertFalse(shouldCheckMessageBadge(messages, chat))
        assertTrue(shouldCheckMessageBadge("BBSPage", "MinePage"))
        assertTrue(shouldCheckMessageBadge("BBSPage", "FavoritePage"))
        assertTrue(shouldCheckMessageBadge(messages, "MinePage"))
        assertFalse(shouldCheckMessageBadge("MinePage", "MinePage"))
        assertTrue(shouldForceMessageBadge(null, "MinePage"))
        assertTrue(shouldForceMessageBadge(messages, "MinePage"))
        assertFalse(shouldForceMessageBadge("BBSPage", "FavoritePage"))
        assertTrue(shouldPollMessageBadge("MinePage"))
        assertTrue(shouldPollMessageBadge("BBSPage"))
        assertFalse(shouldPollMessageBadge(chat))
        assertFalse(shouldPollMessageBadge(null))
        assertEquals(300_000L, MESSAGE_BADGE_POLL_MS)
        assertFalse(shouldCheckMessageBadge("FavoritePage", "ReaderPage"))
    }
}
