package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaHomeSignInRefreshTest {
    @Test
    fun forumAccessDenialRetainsOnlyPreviouslyLoadedBoardContent() {
        val denied = IllegalStateException("HTTP 405")
        assertTrue(isForumAccessDenied(denied))
        assertTrue(shouldKeepMangaListOnRefreshFailure(denied, false, null))
        assertFalse(shouldKeepMangaListOnRefreshFailure(denied, true, null))
        assertFalse(shouldKeepMangaListOnRefreshFailure(denied, false, "old search"))
        assertFalse(isForumAccessDenied(IllegalStateException("HTTP 404")))
    }

    @Test
    fun theEmptyHomeRetriesWhenSignInCompletes() {
        assertTrue(shouldRefreshMangaAfterSignIn(null, 42, hasItems = false))
    }

    @Test
    fun anExistingListAndUnchangedSessionDoNotTriggerAnExtraRequest() {
        assertFalse(shouldRefreshMangaAfterSignIn(null, 42, hasItems = true))
        assertFalse(shouldRefreshMangaAfterSignIn(42, 42, hasItems = false))
        assertFalse(shouldRefreshMangaAfterSignIn(42, null, hasItems = false))
        assertFalse(shouldRefreshMangaAfterSignIn(null, null, hasItems = false))
    }
}
