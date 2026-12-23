package org.shirakawatyu.yamibo.novel.ui.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumImagePreviewGesturePolicyTest {
    @Test
    fun singleImageDoesNotCompeteWithHorizontalZoomPan() {
        assertFalse(canSwipeForumImages(1, false))
        assertFalse(canSwipeForumImages(1, true))
        assertFalse(canSwipeForumImages(0, false))
    }

    @Test
    fun multipleImagesKeepSwipeButNeverWhilePinching() {
        assertTrue(canSwipeForumImages(3, false))
        assertFalse(canSwipeForumImages(3, true))
        assertFalse(canSwipeForumImages(3, false, isZoomed = true))
    }

    @Test
    fun hiddenChromeUsesMangaLeftToRightTapZones() {
        assertEquals(ForumImageTapAction.Previous, forumImagePreviewTap(false, false, 3, 100f, 1000))
        assertEquals(ForumImageTapAction.Next, forumImagePreviewTap(false, false, 3, 900f, 1000))
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(false, false, 3, 500f, 1000))
    }

    @Test
    fun tapsWhileZoomedOrShowingChromeNeverTurnPage() {
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(false, true, 3, 900f, 1000))
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(true, false, 3, 100f, 1000))
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(false, false, 1, 900f, 1000))
    }

    @Test
    fun unmeasuredViewportCannotTriggerPageTurn() {
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(false, false, 3, 1f, 0))
        assertEquals(ForumImageTapAction.ToggleChrome, forumImagePreviewTap(false, false, 3, Float.NaN, 1000))
    }
    @Test fun blackImageAreaNeverLosesItsLoadingOrRetryState() {
        assertEquals(ForumImageDisplayState.LOADING, forumImageDisplayState(false, false, false, false))
        assertEquals(ForumImageDisplayState.LOADING, forumImageDisplayState(false, true, false, true))
        assertEquals(ForumImageDisplayState.ERROR, forumImageDisplayState(false, true, false, false))
        assertEquals(ForumImageDisplayState.ERROR, forumImageDisplayState(false, false, true, false))
        assertEquals(ForumImageDisplayState.DISPLAYED, forumImageDisplayState(true, false, false, false))
        assertEquals(ForumImageDisplayState.DISPLAYED, forumImageDisplayState(true, true, true, false))
    }
}
