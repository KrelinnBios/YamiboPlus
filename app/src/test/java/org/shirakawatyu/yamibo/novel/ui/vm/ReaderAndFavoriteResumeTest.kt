package org.shirakawatyu.yamibo.novel.ui.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.Content
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.bean.Favorite

class ReaderAndFavoriteResumeTest {

    @Test
    fun matchesMangaFavoriteSupportsNormalizedUrlAndSameMangaTidAcrossChapters() {
        val favorite = Favorite(
            url = "forum.php?mod=viewthread&tid=510001",
            title = "某百合漫画",
            lastChapter = "读至第 1 话 - 3页",
            lastMangaUrl = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=510002&mobile=no",
            type = 2
        )

        assertTrue(
            matchesMangaFavorite(
                favorite,
                "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=510001&extra=page%3D1"
            )
        )
        assertTrue(
            matchesMangaFavorite(
                favorite,
                "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=510002&mobile=no"
            )
        )
        assertFalse(
            matchesMangaFavorite(
                favorite,
                "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=999999"
            )
        )
    }

    @Test
    fun silentRefreshPreservesCachedNovelContentWhenContentAlreadyDisplayed() {
        val cachedPassages = listOf(
            Content("第一章正文", ContentType.TEXT, "第一章", chapterStart = true),
            Content("正在加载...", ContentType.TEXT, "footer")
        )
        val footerOnly = listOf(Content("正在加载...", ContentType.TEXT, "footer"))

        assertTrue(
            shouldPreserveExistingContentOnRefreshFailure(
                silentIfContentPresent = true,
                htmlList = cachedPassages
            )
        )
        assertFalse(
            shouldPreserveExistingContentOnRefreshFailure(
                silentIfContentPresent = false,
                htmlList = cachedPassages
            )
        )
        assertFalse(
            shouldPreserveExistingContentOnRefreshFailure(
                silentIfContentPresent = true,
                htmlList = footerOnly
            )
        )
    }

    @Test
    fun retryLoadRestoresSavedPageInsteadOfResettingToFirstPage() {
        assertEquals(
            7,
            resolveReaderSuccessInitPage(
                isFromCache = false,
                cacheTargetIndex = 0,
                pendingRetryPage = 7,
                initialized = true,
                currentInitPage = 0
            )
        )
        assertEquals(
            0,
            resolveReaderSuccessInitPage(
                isFromCache = false,
                cacheTargetIndex = 0,
                pendingRetryPage = null,
                initialized = true,
                currentInitPage = 3
            )
        )
        assertEquals(
            5,
            resolveReaderSuccessInitPage(
                isFromCache = true,
                cacheTargetIndex = 5,
                pendingRetryPage = 9,
                initialized = true,
                currentInitPage = 0
            )
        )
    }
}
