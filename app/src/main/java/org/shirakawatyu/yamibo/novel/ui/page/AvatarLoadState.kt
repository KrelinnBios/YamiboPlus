package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy

/** Same limited public-avatar fallback and transient retry policy as forum avatars. */
internal fun spaceAvatarCandidates(url: String?): List<String> =
    listOfNotNull(url?.takeIf(String::isNotBlank), ForumImageSessionPolicy.fallbackStaticAvatarUrl(url)).distinct()

internal data class AvatarLoadState(
    val attempt: Int = 0,
    val loaded: Boolean = false,
    val transientFailure: Boolean = false,
    val retried: Boolean = false,
    val blocked: Boolean = false
) {
    fun onFailure(retryable: Boolean, stop: Boolean = false): AvatarLoadState = copy(
        attempt = attempt + 1,
        loaded = false,
        transientFailure = transientFailure || retryable,
        blocked = stop
    )

    fun shouldRetry(candidateCount: Int): Boolean =
        candidateCount > 0 && !loaded && !blocked && attempt >= candidateCount && transientFailure && !retried

    fun onRetry(candidateCount: Int): AvatarLoadState =
        if (shouldRetry(candidateCount)) AvatarLoadState(retried = true) else this

    fun onRefresh(candidateCount: Int): AvatarLoadState =
        if (candidateCount > 0 && !loaded && (blocked || attempt >= candidateCount)) AvatarLoadState() else this
}
