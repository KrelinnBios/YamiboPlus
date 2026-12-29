package org.shirakawatyu.yamibo.novel.ui.page

import org.junit.Assert.*
import org.junit.Test

class AvatarLoadStateTest {
    @Test fun accessDenialStopsChainEvenAfterPriorTransientFailure() {
        val blocked = AvatarLoadState().onFailure(true).onFailure(false, stop = true)
        assertTrue(blocked.blocked)
        assertFalse(blocked.shouldRetry(2))
        assertEquals(AvatarLoadState(), blocked.onRefresh(2))
    }

    @Test fun dynamicSmallAvatarHasOnlySameOriginMiddleFallback() {
        val url = "https://bbs.yamibo.com/uc_server/avatar.php?uid=456&size=small"
        assertEquals(
            listOf(url, "https://bbs.yamibo.com/uc_server/data/avatar/000/00/04/56_avatar_middle.jpg"),
            spaceAvatarCandidates(url)
        )
        val external = "https://example.com/uc_server/avatar.php?uid=456&size=small"
        assertEquals(listOf(external), spaceAvatarCandidates(external))
        assertTrue(spaceAvatarCandidates(null).isEmpty())
    }

    @Test fun missingSmallAvatarMovesToMiddleWithoutTransientRetry() {
        val next = AvatarLoadState().onFailure(false)
        assertEquals(1, next.attempt)
        assertFalse(next.shouldRetry(2))
        val exhausted = next.onFailure(false)
        assertFalse(exhausted.shouldRetry(2))
        assertEquals(exhausted, exhausted.onRetry(2))
        assertEquals(AvatarLoadState(), exhausted.onRefresh(2))
    }

    @Test fun transientFailureGetsOneDelayedRetryOnly() {
        val exhausted = AvatarLoadState().onFailure(true).onFailure(false)
        assertTrue(exhausted.shouldRetry(2))
        val retry = exhausted.onRetry(2)
        assertTrue(retry.retried)
        assertEquals(0, retry.attempt)
        val secondFailure = retry.onFailure(true).onFailure(true)
        assertFalse(secondFailure.shouldRetry(2))
        assertEquals(secondFailure, secondFailure.onRetry(2))
    }

    @Test fun refreshDoesNotRestartSuccessfulOrInProgressAvatar() {
        val loaded = AvatarLoadState(attempt = 1, loaded = true)
        assertEquals(loaded, loaded.onRefresh(2))
        assertEquals(loaded, loaded.onRefresh(1))
        val loading = AvatarLoadState(attempt = 1)
        assertEquals(loading, loading.onRefresh(2))
        assertFalse(AvatarLoadState().shouldRetry(0))
    }

    @Test fun singleCandidateExhaustedOrBlockedAvatarResetsOnRefresh() {
        val missing = AvatarLoadState().onFailure(retryable = false)
        assertFalse(missing.shouldRetry(1))
        assertEquals(AvatarLoadState(), missing.onRefresh(1))

        val blocked = AvatarLoadState().onFailure(retryable = false, stop = true)
        assertTrue(blocked.blocked)
        assertFalse(blocked.shouldRetry(1))
        assertEquals(AvatarLoadState(), blocked.onRefresh(1))

        val inProgress = AvatarLoadState()
        assertEquals(inProgress, inProgress.onRefresh(1))
    }
}
