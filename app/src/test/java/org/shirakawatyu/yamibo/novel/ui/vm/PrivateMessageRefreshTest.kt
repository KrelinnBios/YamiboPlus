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
    fun badgeChecksUseForegroundAndMessageTransitionsOnly() {
        val chat = "NativePrivateMessagePage/{url}"
        val messages = "NativeMessageCenterPage"
        assertTrue(shouldCheckMessageBadge(null, "BBSPage"))
        assertTrue(shouldCheckMessageBadge("MinePage", messages))
        assertTrue(shouldCheckMessageBadge(chat, messages))
        assertTrue(shouldCheckMessageBadge(chat, "NativeUserProfilePage/{uid}"))
        assertFalse(shouldCheckMessageBadge(messages, chat))
        assertFalse(shouldCheckMessageBadge("BBSPage", "MinePage"))
        assertFalse(shouldCheckMessageBadge("BBSPage", "FavoritePage"))
        assertFalse(shouldCheckMessageBadge("FavoritePage", "ReaderPage"))
    }
}
