package org.shirakawatyu.yamibo.novel.ui.page

import com.alibaba.fastjson2.JSON
import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.HistoryEntry
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail
import org.shirakawatyu.yamibo.novel.network.ForumApi
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.repository.ForumPostPageCache
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.repository.loadThreadStart
import org.shirakawatyu.yamibo.novel.ui.state.ForumThreadState
import org.shirakawatyu.yamibo.novel.util.browser.ForumVerificationRequiredException
import org.shirakawatyu.yamibo.novel.util.history.HistoryUtil
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import org.shirakawatyu.yamibo.novel.util.favorite.FavoriteUtil
import retrofit2.Retrofit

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

    @Test
    fun ratingAndCommentPreviewsDefaultToThreeAndExpandFully() {
        assertEquals(3, RATINGS_PREVIEW_LIMIT)
        assertEquals(3, COMMENTS_PREVIEW_LIMIT)
        val five = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("a", "b", "c"), previewForumItems(five, RATINGS_PREVIEW_LIMIT))
        assertEquals(five, previewForumItems(five, COMMENTS_PREVIEW_LIMIT, expanded = true))
        val two = listOf("a", "b")
        assertEquals(two, previewForumItems(two, COMMENTS_PREVIEW_LIMIT))
    }

    @Test
    fun findPostDirectLoaderSkipsSecondRequestAndRespectsCacheIsolation() = runBlocking {
        var accountKey = "acc1"
        var langMode = "zh-hans"
        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            requestedUrls += req.url.toString()
            if (req.url.queryParameter("goto") == "findpost") {
                val targetUrl = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=500&page=3#pid555"
                val html = """
                    <html><body>
                    <h1 class="ts"><span id="thread_subject">测试帖</span></h1>
                    <div class="pg"><strong>3</strong><a href="forum.php?mod=viewthread&tid=500&page=3">3</a></div>
                    <div id="post_555">
                      <div class="authi"><a href="space-uid-9.html">层主</a><em id="authorposton555">发表于 2026-12-18 01:00</em></div>
                      <em>35楼</em>
                      <div id="postmessage_555">目标楼层正文</div>
                    </div>
                    </body></html>
                """.trimIndent()
                val finalReq = req.newBuilder().url(targetUrl).build()
                Response.Builder().request(finalReq).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(html.toResponseBody()).build()
            } else {
                val html = """
                    <html><body>
                    <h1 class="ts"><span id="thread_subject">测试帖</span></h1>
                    <div class="pg"><strong>3</strong></div>
                    <div id="post_555">
                      <div class="authi"><a href="space-uid-9.html">层主</a><em id="authorposton555">发表于 2026-12-18 01:00</em></div>
                      <div id="postmessage_555">刷新正文</div>
                    </div>
                    </body></html>
                """.trimIndent()
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(html.toResponseBody()).build()
            }
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build()
        val repository = ForumRepository(
            api = retrofit.create(ForumApi::class.java),
            profileApi = retrofit.create(ProfileApi::class.java),
            accountKeyProvider = { accountKey },
            onFormHashUpdated = {},
            languageModeProvider = { langMode },
            postPageCache = ForumPostPageCache(),
            httpClientProvider = { client },
            cookieHeaderProvider = { "" }
        )

        val direct = loadThreadStart(
            postId = "555",
            savedPage = null,
            resolvePage = { error("不应重复 resolve") },
            loadPage = { error("首次 findpost 直出后不应重复请求页面") },
            explicitPage = null,
            loadByPostId = { pid -> repository.loadPostPageByFindPost("500", pid) }
        )
        assertEquals(3, direct.page)
        assertEquals(listOf("555"), direct.posts.map { it.id })
        assertEquals(1, requestedUrls.size)

        val cachedPageNumber = repository.getCachedPostPageNumber("500", "555")
        assertEquals(3, cachedPageNumber)
        val cachedSecondOpen = loadThreadStart(
            postId = "555",
            savedPage = cachedPageNumber,
            resolvePage = { error("命中缓存时不应再 resolve") },
            loadPage = { p -> repository.getPosts("500", p) },
            explicitPage = null,
            loadByPostId = { error("缓存命中时不应再查 findpost") }
        )
        assertEquals(3, cachedSecondOpen.page)
        assertEquals(1, requestedUrls.size)

        // 跨语言 / 跨账号必须隔离缓存
        langMode = "zh-hant"
        assertEquals(3, repository.getCachedPostPageNumber("500", "555"))
        repository.getPosts("500", 3)
        assertEquals(2, requestedUrls.size)

        accountKey = "acc2"
        assertNull(repository.getCachedPostPageNumber("500", "555"))

        // 下拉刷新与写操作使缓存失效
        accountKey = "acc1"
        assertEquals("刷新正文", repository.getCachedPostPage("500", 3)?.posts?.singleOrNull()?.blocks?.let {
            (it.firstOrNull() as? org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock.Text)?.parts?.joinToString("") { p -> p.text }
        })
        repository.invalidateThreadCache("500")
        assertNull(repository.getCachedPostPageNumber("500", "555"))
        assertNull(repository.getCachedPostPage("500", 3))
    }

    @Test
    fun homeDiskCacheIsolatesByAccountAndLanguage() = runBlocking {
        val tempDir = kotlin.io.path.createTempDirectory("yamibo-home-cache-test").toFile()
        try {
            var accountKey = "acc1"
            var langMode = "zh-hans"
            var networkCount = 0
            val json = """
                {
                  "Variables": {
                    "catlist": [{"fid": "1", "name": "分区", "forums": ["30"]}],
                    "forumlist": [{"fid": "30", "name": "中文百合漫画区", "threads": "12", "posts": "34"}]
                  }
                }
            """.trimIndent()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                networkCount++
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(json.toResponseBody()).build()
            }.build()
            val retrofit = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build()
            fun repo() = ForumRepository(
                api = retrofit.create(ForumApi::class.java),
                profileApi = retrofit.create(ProfileApi::class.java),
                accountKeyProvider = { accountKey },
                isLoggedInProvider = { false },
                languageModeProvider = { langMode },
                homeCacheDirProvider = { tempDir }
            )
            val index = repo().getForumIndexCore()
            assertEquals(1, networkCount)
            assertEquals("30", index.categories.single().forums.single().id)

            // 新建 repository 实例可直接从磁盘缓存同步命中
            val restored = repo().getCachedForumIndex()
            assertEquals("30", restored?.categories?.singleOrNull()?.forums?.singleOrNull()?.id)
            assertEquals(1, networkCount)

            // 切语言或切账号后不能误用另一语言/账号的磁盘缓存
            langMode = "zh-hant"
            assertNull(repo().getCachedForumIndex())
            langMode = "zh-hans"
            accountKey = "acc2"
            assertNull(repo().getCachedForumIndex())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun movedPostInLoadThreadStartUsesLoadByPostIdBeforeResolveFallback() = runBlocking {
        val loaded = mutableListOf<Int>()
        val result = loadThreadStart(
            postId = "142",
            savedPage = 2,
            resolvePage = { error("findpost 直出命中时不应再 resolvePage") },
            loadPage = { p -> loaded += p; page(p) },
            explicitPage = null,
            loadByPostId = { page(3) }
        )
        assertEquals(listOf(2), loaded)
        assertEquals(3, result.page)
        assertEquals(2, threadPostIndex(result.posts, "142"))
    }

    @Test
    fun historyUrlResolvesSameThreadRouteParametersAsBoardAndSearch() {
        val normalizedHistoryUrl = FavoriteUtil.normalizeUrl("https://bbs.yamibo.com/thread-123456-2-1.html")
        assertEquals("forum.php?mod=viewthread&tid=123456", normalizedHistoryUrl)
        assertEquals("123456", YamiboPostLinkUtil.extractThreadId(normalizedHistoryUrl))
        assertNull(YamiboPostLinkUtil.extractPostId(normalizedHistoryUrl))
        assertNull(YamiboPostLinkUtil.extractPage(normalizedHistoryUrl))
        assertEquals(0, ForumThreadState().avatarRetryGeneration)
    }
}
