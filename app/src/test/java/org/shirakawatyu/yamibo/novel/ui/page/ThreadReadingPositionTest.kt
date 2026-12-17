package org.shirakawatyu.yamibo.novel.ui.page

import com.alibaba.fastjson2.JSON
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.HistoryEntry
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail
import org.shirakawatyu.yamibo.novel.repository.loadThreadStart
import org.shirakawatyu.yamibo.novel.ui.state.ForumThreadState
import org.shirakawatyu.yamibo.novel.util.browser.ForumVerificationRequiredException
import org.shirakawatyu.yamibo.novel.util.history.HistoryUtil

class ThreadReadingPositionTest {
    private val author = ForumPostAuthor("7", "楼主")
    private val thread = ForumThreadDetail("123", "30", "主题", author, 80, 200, false)

    private fun page(number: Int): ForumPostPage {
        val posts = (1..3).map { index ->
            val floor = (number - 1) * 20 + index
            ForumPost(
                id = (100 + floor).toString(), threadId = thread.id, author = author,
                createdAt = "", floor = floor, isOriginalPost = floor == 1, blocks = emptyList()
            )
        }
        return ForumPostPage(thread, posts, number, 5, number < 5)
    }

    @Test
    fun progressSurvivesHistoryJsonRoundTrip() {
        val key = "forum.php?mod=viewthread&tid=123"
        val entry = HistoryEntry(key, "主题", "楼主", "漫画", 12345L, 3, "142")
        val data = JSON.toJSONString(mapOf(key to entry))
        assertEquals(entry, HistoryUtil.jsonToHashMap(data)[key])
    }

    @Test
    fun oldHistoryAndInvalidPositionsStillOpenOnPageOne() = runBlocking {
        val entries = HistoryUtil.jsonToHashMap(
            """{"a":{"url":"a","title":"旧历史"},"b":{"url":"b","lastPage":-1,"lastPostId":"bad"}}"""
        )
        assertEquals(2, entries.size)
        entries.values.forEach { entry ->
            val result = loadThreadStart(entry.lastPostId, entry.lastPage, { error("无需查询") }, ::page)
            assertEquals(1, result.page)
            assertEquals(0, threadPostIndex(result.posts, entry.lastPostId))
        }
    }

    @Test
    fun onlyNormalOrderAndAllPostsUpdateProgress() {
        val state = ForumThreadState()
        assertTrue(state.canSavePosition)
        assertFalse(state.copy(reverseOrder = true).canSavePosition)
        assertFalse(state.copy(onlyOriginalPoster = true).canSavePosition)
        assertFalse(state.copy(onlyOriginalPoster = true, reverseOrder = true).canSavePosition)
    }

    @Test
    fun explicitPostLinkUsesFindPost() = runBlocking {
        val result = loadThreadStart("142", null, { assertEquals("142", it); 3 }, ::page)
        assertEquals(3, result.page)
        assertEquals(2, threadPostIndex(result.posts, "142"))
    }

    @Test
    fun savedPageHitNeedsOnlyOneRequest() = runBlocking {
        val pages = mutableListOf<Int>()
        val result = loadThreadStart("102", 1, { error("无需查询") }) { pages += it; page(it) }
        assertEquals(listOf(1), pages)
        assertEquals(1, threadPostIndex(result.posts, "102"))
    }

    @Test
    fun movedPostIsLocatedOnNewPage() = runBlocking {
        val pages = mutableListOf<Int>()
        val result = loadThreadStart("142", 2, { 3 }) { pages += it; page(it) }
        assertEquals(listOf(2, 3), pages)
        assertEquals(2, threadPostIndex(result.posts, "142"))
    }

    @Test
    fun missingPostOrBlockedRowsNeverSelectAnUnrelatedIndex() {
        val visible = page(3).posts.drop(1)
        assertEquals(0, threadPostIndex(visible, "141"))
        assertEquals(1, threadPostIndex(visible, "142"))
        assertEquals(0, threadPostIndex(emptyList(), "142"))
    }

    @Test
    fun unavailableSavedPageFallsBackToFirstPage() = runBlocking {
        val result = loadThreadStart("201", 6, { 1 }) {
            if (it == 6) throw IOException("页码失效")
            page(it)
        }
        assertEquals(1, result.page)
        assertEquals(0, threadPostIndex(result.posts, "201"))
    }

    @Test(expected = ForumVerificationRequiredException::class)
    fun verificationStillUsesTheExistingVerificationFlow() {
        runBlocking {
            loadThreadStart("142", 3, { error("不应跳转") }) {
                throw ForumVerificationRequiredException("https://bbs.yamibo.com/")
            }
        }
    }

    @Test
    fun explicitPageInThreadLinkIsPreservedWithAndWithoutPostId() = runBlocking {
        val pagesNoPid = mutableListOf<Int>()
        val noPid = loadThreadStart(
            postId = "",
            savedPage = 1,
            resolvePage = { error("无 pid 不应查 findpost") },
            loadPage = { pagesNoPid += it; page(it) },
            explicitPage = 4
        )
        assertEquals(listOf(4), pagesNoPid)
        assertEquals(4, noPid.page)

        val pagesHit = mutableListOf<Int>()
        val withPidHit = loadThreadStart(
            postId = "142",
            savedPage = 1,
            resolvePage = { error("命中显式页码时不应再请求 findpost") },
            loadPage = { pagesHit += it; page(it) },
            explicitPage = 3
        )
        assertEquals(listOf(3), pagesHit)
        assertEquals(3, withPidHit.page)
        assertEquals(2, threadPostIndex(withPidHit.posts, "142"))

        val pagesFallback = mutableListOf<Int>()
        val withPidMoved = loadThreadStart(
            postId = "142",
            savedPage = 1,
            resolvePage = { 3 },
            loadPage = { pagesFallback += it; page(it) },
            explicitPage = 2
        )
        assertEquals(listOf(2, 3), pagesFallback)
        assertEquals(3, withPidMoved.page)
    }
}
