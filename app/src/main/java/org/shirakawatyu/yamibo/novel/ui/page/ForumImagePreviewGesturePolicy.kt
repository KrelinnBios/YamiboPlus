package org.shirakawatyu.yamibo.novel.ui.page

/** A single-image pager and an active pinch should never take horizontal scroll away from zooming. */
internal fun canSwipeForumImages(imageCount: Int, isMultiTouch: Boolean, isZoomed: Boolean = false): Boolean =
    imageCount > 1 && !isMultiTouch && !isZoomed

internal enum class ForumImageTapAction { ToggleChrome, Previous, Next }

/** Like manga: tap while controls are shown to hide them, then use the outer 15% for turning pages. */
internal fun forumImagePreviewTap(
    showChrome: Boolean,
    isZoomed: Boolean,
    imageCount: Int,
    x: Float,
    viewportWidth: Int
): ForumImageTapAction {
    if (showChrome || isZoomed || imageCount <= 1 || viewportWidth <= 0 || !x.isFinite()) {
        return ForumImageTapAction.ToggleChrome
    }
    return when {
        x < viewportWidth * 0.15f -> ForumImageTapAction.Previous
        x > viewportWidth * 0.85f -> ForumImageTapAction.Next
        else -> ForumImageTapAction.ToggleChrome
    }
}

internal enum class ForumImageDisplayState { DISPLAYED, LOADING, ERROR }

/** A completed transport does not mean Telephoto has actually drawn an image. */
internal fun forumImageDisplayState(
    displayed: Boolean,
    loadFailed: Boolean,
    timedOut: Boolean,
    waitingForFallback: Boolean
): ForumImageDisplayState = when {
    displayed -> ForumImageDisplayState.DISPLAYED
    waitingForFallback -> ForumImageDisplayState.LOADING
    loadFailed || timedOut -> ForumImageDisplayState.ERROR
    else -> ForumImageDisplayState.LOADING
}
