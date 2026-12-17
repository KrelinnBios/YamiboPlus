package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaHomeSignInRefreshTest {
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
