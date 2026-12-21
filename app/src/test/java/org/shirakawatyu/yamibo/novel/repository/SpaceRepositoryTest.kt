package org.shirakawatyu.yamibo.novel.repository

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.BlogContentBlock
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageBubble
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageConversation
import org.shirakawatyu.yamibo.novel.bean.space.ReplyCursor
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.parser.SpaceDesktopParser
import retrofit2.Retrofit

class SpaceRepositoryTest {
    @Test
    fun cancellingBlogDetailStopsTheActiveHttpCall() = runBlocking {
        val started = LinkedBlockingQueue<Call>()
        val release = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            started.add(chain.call())
            release.await(5, TimeUnit.SECONDS)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("<div id='blog_article'>正文</div>".toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(
            api, rawHttpClientProvider = { client }, desktopCookieProvider = { "" },
            setCookieRecorder = { _, _ -> }
        )
        val fetch = launch(Dispatchers.IO) {
            repository.getBlogDetail("https://bbs.yamibo.com/blog-42-1.html")
        }
        try {
            val call = checkNotNull(started.poll(5, TimeUnit.SECONDS))
            fetch.cancel()
            assertTrue(call.isCanceled())
        } finally {
            release.countDown()
            fetch.join()
        }
    }

    @Test
    fun fastBlogCategoryArrivesBeforeSlowRequestCompletes() = runBlocking {
        val fastDelivered = CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(60_000, chain.readTimeoutMillis())
            val longHeader = request.url.encodedPath.contains("blog-42-1.html")
            if (longHeader) {
                assertTrue(fastDelivered.await(5, TimeUnit.SECONDS))
            }
            // 超过预读上限时，仍需从完整响应中解析分类。
            val prefix = if (longHeader) " ".repeat(20 * 1024) else ""
            val html = prefix + """
                <div class="vw"><div class="h"><h1 class="ph">日志</h1>
                <p class="xg2"><a href="home.php?classid=3">随笔</a></p></div>
                <div id="blog_article">正文</div></div>
            """.trimIndent()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(
            api, rawHttpClientProvider = { client }, desktopCookieProvider = { "" },
            setCookieRecorder = { _, _ -> }
        )
        val blogs = listOf("1", "2").map { id ->
            SpaceListItem.Blog(id, "", "日志", "", "", "作者", "https://bbs.yamibo.com/blog-42-$id.html")
        }
        val delivered = mutableListOf<Pair<String, String>>()
        repository.getMissingBlogCategories(blogs) { id, category ->
            synchronized(delivered) { delivered.add(id to category) }
            if (id == "2") fastDelivered.countDown()
        }
        assertEquals(listOf("2" to "随笔", "1" to "随笔"), delivered)
    }

    @Test
    fun failedConversationRefreshDoesNotRepeatPrivateMessageSubmission() = runBlocking {
        val methods = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            methods += request.method
            val body = if (request.method == "POST") """<root reload="1"/>"""
                else """<form id="loginform" action="member.php?mod=logging">请先登录</form>"""
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "acc" })
        val conversation = PrivateMessageConversation("42", "测试", "1", "test", emptyList())
        val pending = repository.sendPrivateMessage(conversation, "本地模拟")
        val submitted = conversation.copy(messages = listOf(pending))
        assertTrue(submitted.messages.single().pending)
        val failure = runCatching { repository.refreshSubmittedMessages(submitted) }.exceptionOrNull()
        assertTrue(failure?.message?.contains("避免重复发送") == true)
        val retry = runCatching { repository.refreshSubmittedMessages(submitted) }
        assertTrue(retry.exceptionOrNull()?.cause?.message?.contains("登录") == true)
        assertEquals(listOf("POST", "GET", "GET"), methods)
    }

    @Test
    fun staleConversationKeepsPendingUntilNewSelfMessageAppears() = runBlocking {
        val methods = mutableListOf<String>()
        val cacheHeaders = mutableListOf<String?>()
        fun bubble(id: Int, author: String = "您") =
            """<dl id="pmlist_$id"><dd class="ptm"><span class="xw1">$author</span><br>你好</dd></dl>"""
        fun page(extra: String) = """
            <div id="pm_ul">${bubble(1)}$extra</div>
            <form id="pmform"><input name="topmuid" value="42"><input name="formhash" value="test"></form>
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            methods += request.method
            val body = if (request.method == "POST") """<root reload="1"/>""" else {
                cacheHeaders += request.header("Cache-Control")
                page(bubble(2, "对方") + if (cacheHeaders.size > 1) bubble(3) else "")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache())
        val conversation = SpaceDesktopParser
            .parsePrivateMessageConversation(page(""), "https://bbs.yamibo.com/home.php?touid=42")
        val pending = repository.sendPrivateMessage(conversation, "你好")
        val submitted = conversation.copy(messages = conversation.messages + pending)
        assertEquals(listOf("POST"), methods)
        assertTrue(submitted.messages.last().pending)
        assertEquals("你好", submitted.messages.last().content)
        val confirmed = repository.refreshSubmittedMessages(submitted)
        assertEquals(listOf("POST", "GET", "GET"), methods)
        assertEquals(List(2) { "no-cache, no-store" }, cacheHeaders)
        assertEquals(listOf("pmlist_1", "pmlist_2", "pmlist_3"), confirmed.messages.map { it.messageId })
        assertFalse(confirmed.messages.any { it.pending })
    }

    @Test
    fun incomingMessagesKeepHistoryAndCountIdenticalRepliesOnlyOnce() {
        val first = PrivateMessageBubble(false, "对方", null, "好", "10:00", "pmlist_1")
        val second = first.copy(messageId = "pmlist_2")
        val third = first.copy(messageId = "pmlist_3")
        val fourth = first.copy(messageId = "pmlist_4")
        val history = PrivateMessageConversation("42", "测试", "1", "test", listOf(first, second))
        val page = history.copy(messages = listOf(second, third, fourth))
        val updated = history.appendLatestPage(page)
        assertEquals(listOf(first, second, third, fourth), updated.messages)
        assertEquals(updated, updated.appendLatestPage(page))
        assertEquals(updated, updated.appendLatestPage(history))
        assertEquals(updated, updated.appendLatestPage(page.copy(touid = "99")))
    }

    @Test
    fun incomingMessageCanArriveOnNewPageAlongsidePendingConfirmation() {
        val first = PrivateMessageBubble(false, "对方", null, "早上好", "10:00", "pmlist_1")
        val pending = PrivateMessageBubble(true, "您", null, "好", "", pending = true)
        val current = PrivateMessageConversation("42", "测试", "1", "test", listOf(first, pending))
        val page = current.copy(messages = listOf(first), nextUrl = "page2")
        val beforeTurn = current.appendLatestPage(page)
        assertEquals("page2", beforeTurn.nextUrl)
        assertEquals(current.messages, beforeTurn.messages)
        val reply = first.copy(content = "好", messageId = "pmlist_2")
        val confirmed = pending.copy(pending = false, messageId = "pmlist_3", time = "10:01")
        val next = current.copy(messages = listOf(reply, confirmed))
        val updated = beforeTurn.appendLatestPage(next)
        assertEquals(listOf(first, reply, confirmed), updated.messages)
        assertEquals(null, updated.nextUrl)
        assertEquals(updated, updated.appendLatestPage(next))
    }

    @Test
    fun mobileConversationUsesOverlappingBubblesWithoutDroppingRepeatedText() {
        val first = PrivateMessageBubble(false, "", null, "在吗", "10:00")
        val second = first.copy(content = "好")
        val current = PrivateMessageConversation("42", "测试", "1", "test", listOf(first, second))
        val page = current.copy(messages = listOf(second, second))
        val updated = current.appendLatestPage(page)
        assertEquals(listOf(first, second, second), updated.messages)
        assertEquals(updated, updated.appendLatestPage(page))
    }

    @Test
    fun identicalMessagesAreConfirmedOneAtATimeAcrossPages() {
        val old = PrivateMessageBubble(true, "您", null, "收到", "10:00", "pmlist_1")
        val pending = PrivateMessageBubble(true, "您", null, "收到", "", pending = true)
        val submitted = PrivateMessageConversation("42", "测试", "1", "test", listOf(old, pending, pending))
        val new = old.copy(messageId = "pmlist_2")
        val page = submitted.copy(messages = listOf(new))
        val partial = page.reconcilePending(submitted)
        assertEquals(listOf(new, pending), partial.messages)
        assertEquals(partial, page.reconcilePending(partial))
        val next = new.copy(messageId = "pmlist_3")
        val complete = page.copy(messages = listOf(new, next))
        assertEquals(complete, complete.reconcilePending(partial))
    }

    @Test
    fun messagesWithoutIdsMatchByOccurrenceAndIgnoreFormattingWhitespace() {
        val old = PrivateMessageBubble(true, "", null, "第一行 第二行", "")
        val pending = old.copy(content = "第一行\n  第二行", pending = true)
        val submitted = PrivateMessageConversation("42", "测试", "1", "test", listOf(old, pending))
        val stale = submitted.copy(messages = listOf(old))
        assertEquals(submitted, stale.reconcilePending(submitted))
        val updated = submitted.copy(messages = listOf(old, old))
        assertEquals(updated, updated.reconcilePending(submitted))
    }

    @Test
    fun ownBlogRefreshReadsFirstPageWithoutPublishingAndDetectsExpiredLogin() = runBlocking {
        val requests = mutableListOf<String>()
        fun blog(id: Int) = """<dl class="bbda"><dt><a href="blog-42-$id.html">日志$id</a></dt></dl>"""
        val unchanged = """<div class="xld">${blog(1)}</div>"""
        val responses = listOf(unchanged, unchanged,
            """<div class="xld">${blog(2)}${blog(1)}</div>""",
            """<form id="loginform" action="member.php?mod=logging">请先登录</form>""")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            requests += listOf(request.method, url.queryParameter("do"), url.queryParameter("view"),
                url.queryParameter("uid"), url.queryParameter("page"), url.queryParameter("mobile")).joinToString("/")
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(responses[requests.lastIndex].toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "acc42" })
        val request = SpaceListRequest(SpacePageKind.BLOG, uid = "42", view = "me")
        suspend fun ids() = repository.getList(request, 1, forceRefresh = true).items.map { (it as SpaceListItem.Blog).blogId }
        assertEquals(listOf("1"), ids())
        assertEquals(listOf("1"), ids())
        assertEquals(listOf("2", "1"), ids())
        assertTrue(runCatching { ids() }.exceptionOrNull()?.message?.contains("登录") == true)
        assertEquals(List(4) { "GET/blog/me/42/1/no" }, requests)
    }

    @Test
    fun replyAndPostcommentTabsAreSeparateAndPostcommentDoesNotBlockInitialLoad() = runBlocking {
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val detailRequests = java.util.concurrent.atomic.AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val type = request.url.queryParameter("type")
            requests += (type ?: request.url.encodedPath)
            val html = when (type) {
                "reply" -> """
                    <a class="a" href="home.php?type=reply">回复</a>
                    <div class="tl"><table><tbody>
                        <tr><th><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=11&amp;pid=101">我的回复贴</a></th>
                            <td class="by"><em>2026-8-22 10:00</em></td></tr>
                        <tr><td colspan="2" class="xg1">纯回复摘要</td></tr>
                    </tbody></table></div>
                """.trimIndent()
                "postcomment" -> {
                    val rows = listOf("一条点评", "另一条内容").joinToString("") { message ->
                        """<tr><th><a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=55&amp;pid=42">标题</a></th></tr>
                            <tr><td colspan="2" class="xg1">$message</td></tr>"""
                    }
                    """<a class="a" href="home.php?type=postcomment">点评</a>
                        <div class="tl"><table><tbody>$rows</tbody></table></div>"""
                }
                else -> {
                    detailRequests.incrementAndGet()
                    """<div id="comment_42">
                        <div class="pstl"><div class="psta"><a class="xw1">甲</a></div>
                        <div class="psti">一条点评<span class="xg1">发表于 2026-8-21 08:00</span></div></div>
                        <div class="pstl"><div class="psta"><a class="xw1">乙</a></div>
                        <div class="psti">另一条内容<span class="xg1">发表于 2026-8-21 09:00</span></div></div></div>"""
                }
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "accA" })

        val replyPage = repository.getList(SpaceListRequest(SpacePageKind.USER_THREAD, type = "reply"), 1)
        val replies = replyPage.items.filterIsInstance<SpaceListItem.UserThread>()
        assertEquals(listOf("reply"), requests.toList())
        assertEquals(listOf("回复"), replies.map { it.entryType })
        assertEquals(listOf("2026-8-22 10:00"), replies.map { it.time })

        val commentRequest = SpaceListRequest(SpacePageKind.USER_THREAD, type = "postcomment")
        val initialComments = repository.getList(commentRequest, 1).items.filterIsInstance<SpaceListItem.UserThread>()
        assertEquals(listOf("点评", "点评"), initialComments.map { it.entryType })
        assertEquals(listOf("", ""), initialComments.map { it.time })
        assertEquals(0, detailRequests.get())

        val enriched = repository.enrichMissingUserThreadTimes(initialComments).filterIsInstance<SpaceListItem.UserThread>()
        assertEquals(listOf("2026-8-21 08:00", "2026-8-21 09:00"), enriched.map { it.time })
        assertEquals(1, detailRequests.get())

        val refreshed = repository.getList(commentRequest, 1, forceRefresh = true).items.filterIsInstance<SpaceListItem.UserThread>()
        assertEquals(listOf("2026-8-21 08:00", "2026-8-21 09:00"), refreshed.map { it.time })
        assertEquals(1, detailRequests.get())
    }

    @Test
    fun spaceListCacheHitsWithinAccountAndInvalidatesOnWrite() = runBlocking {
        var account = "accA"
        var networkCalls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            networkCalls++
            val html = """<div class="xld xlda"><dl id="dl100"><dd class="ptm xs2"><a href="home.php?mod=space&amp;uid=1">用户</a>：<span>第${networkCalls}次</span></dd></dl></div>"""
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { account })
        val req = SpaceListRequest(SpacePageKind.DOING, view = "me")

        assertEquals("第1次", (repository.getList(req, 1).items.single() as SpaceListItem.Doing).content)
        assertEquals("第1次", (repository.getCachedList(req, 1)?.items?.single() as SpaceListItem.Doing).content)
        assertEquals("第1次", (repository.getList(req, 1).items.single() as SpaceListItem.Doing).content)
        assertEquals(1, networkCalls)

        account = "accB"
        org.junit.Assert.assertNull(repository.getCachedList(req, 1))
        assertEquals("第2次", (repository.getList(req, 1).items.single() as SpaceListItem.Doing).content)
        assertEquals(2, networkCalls)

        repository.invalidateListCache(SpacePageKind.DOING)
        assertEquals("第3次", (repository.getList(req, 1).items.single() as SpaceListItem.Doing).content)
        assertEquals(3, networkCalls)
    }

    @Test
    fun refreshedBlogListAndDetailReadNewContentInsteadOfCachedContent() = runBlocking {
        var edited = false
        val headers = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            headers += req.header("Cache-Control")
            val title = if (edited && req.header("Cache-Control") == "no-cache") "Edited entry" else "Original entry"
            val html = if (req.url.queryParameter("id") == "88" || req.url.encodedPath.startsWith("/blog-")) {
                """<div class="vw"><div class="h"><h1 class="ph">$title</h1></div><div id="blog_article">$title</div></div>"""
            } else {
                """<div class="xld"><dl class="bbda"><dt><a href="blog-1-88.html">$title</a></dt><dd id="blog_article_88">Excerpt</dd></dl></div>"""
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(
            api = api, listCache = SpaceListPageCache(), accountKeyProvider = { "edit-fixture" },
            rawHttpClientProvider = { client }, desktopCookieProvider = { "" }, setCookieRecorder = { _, _ -> }
        )
        val req = SpaceListRequest(SpacePageKind.BLOG, view = "me")
        val url = "https://bbs.yamibo.com/blog-1-88.html"
        assertEquals("Original entry", (repository.getList(req, 1).items.single() as SpaceListItem.Blog).title)
        assertEquals("Original entry", repository.getBlogDetailWithReactions(url).first.title)
        edited = true
        assertEquals("Original entry", (repository.getList(req, 1).items.single() as SpaceListItem.Blog).title)
        assertEquals("Edited entry", (repository.getList(req, 1, forceRefresh = true).items.single() as SpaceListItem.Blog).title)
        assertEquals("Edited entry", repository.getBlogDetailWithReactions(url).first.title)
        assertEquals(listOf(null, "no-cache", "no-cache", "no-cache"), headers)
    }

    @Test
    fun blogDetailParsesInlineReactionsWithoutExtraRequest() = runBlocking {
        var requests = 0
        val html = """
            <div id="pcd"><div class="hm"><a href="home.php?mod=space&uid=1">作者</a></div></div>
            <div class="vw">
              <div class="h"><h1 class="ph">测试日志</h1><p class="xg2">2026-12-18 01:00 | 已有 5 次阅读</p></div>
              <div id="blog_article" class="d">正文<img src="data:image/png;base64,${"A".repeat(20000)}">后文</div>
              <div id="click_div">
                <div class="atd">
                  <a id="click_4" href="home.php?mod=spacecp&ac=click&op=add&clickid=4&idtype=blogid&id=88"><em>3</em>鲜花</a>
                </div>
                <ul id="trace_ul">
                  <li><div class="avt"><a title="鲜花"></a></div><p><a href="home.php?mod=space&uid=9">坛友甲</a></p></li>
                </ul>
              </div>
            </div>
        """.trimIndent()
        val rawClient = OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(rawClient).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(
            api = api,
            listCache = SpaceListPageCache(),
            accountKeyProvider = { "accA" },
            rawHttpClientProvider = { rawClient },
            desktopCookieProvider = { "" },
            setCookieRecorder = { _, _ -> }
        )

        var firstText: String? = null
        val (detail, snapshot) = repository.getBlogDetailWithReactions("https://bbs.yamibo.com/blog-1-88.html") {
            firstText = (it.blocks.first() as BlogContentBlock.Text).value
        }
        assertEquals("正文", firstText)
        assertEquals("正文后文", (detail.blocks.first() as BlogContentBlock.Text).value)
        assertEquals(1, requests)
        assertEquals("测试日志", detail.title)
        assertEquals(3, snapshot?.options?.single()?.count)
        assertEquals("9" to "坛友甲", snapshot?.reactors?.single()?.let { it.uid to it.name })
    }

    @Test
    fun exhaustedSourceIsNotRequestedAgainAndPendingItemsNeedNoNetwork() = runBlocking {
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val type = request.url.queryParameter("type")
            val page = request.url.queryParameter("page")
            requests += "$type/$page"
            val range = when ("$type/$page") {
                "reply/1" -> 41..60
                "reply/2" -> 21..40
                "postcomment/1" -> 1..20
                else -> error("意外请求 ${request.url}")
            }
            val rows = range.joinToString("") { id ->
                """<tr><th><a href="thread-$id-1-1.html">标题</a></th>
                    <td class="by"><em>2026-8-24 ${(id - 1) / 20 + 1}:00</em></td></tr>"""
            }
            val next = if (range.first == 41) """<a class="nxt" href="home.php?page=2">下一页</a>""" else ""
            val html = """<a class="a" href="home.php?type=$type">当前</a>
                <div class="tl"><table><tbody>$rows</tbody></table></div>$next"""
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "acc" })
        val request = SpaceListRequest(SpacePageKind.USER_THREAD, type = "reply")
        val first = repository.getRepliesWithPostComments(request, ReplyCursor())
        val second = repository.getRepliesWithPostComments(request, requireNotNull(first.replyCursor))
        val third = repository.getRepliesWithPostComments(request, requireNotNull(second.replyCursor))
        assertEquals(listOf("postcomment/1", "reply/1", "reply/2"), requests.sorted())
        assertEquals("reply/2", requests.last())
        assertEquals(listOf(20, 20, 20), listOf(first, second, third).map { it.items.size })
        assertEquals(
            (41..60).toList() + (21..40) + (1..20),
            (first.items + second.items + third.items).map { (it as SpaceListItem.UserThread).tid.toInt() }
        )
        assertFalse(third.hasMore)
    }

    @Test
    fun mergedRepliesAndCommentsAreLimitedToTwentyItems() {
        val replies = (1..20).map { index -> item("回复", index, "2026-8-24 03:${index.toString().padStart(2, '0')}") }
        val comments = (21..30).map { index -> item("点评", index, "2026-8-23 03:00") }

        val first = mergeUserReplyItems(replies, comments)
        assertEquals(20, first.items.size)
        assertTrue(first.hasMore)
        val second = mergeUserReplyItems(emptyList(), emptyList(), requireNotNull(first.replyCursor))
        assertEquals(comments, second.items)
        assertFalse(second.hasMore)
        assertEquals((replies + comments).toSet(), (first.items + second.items).toSet())
    }

    @Test
    fun doingListRequestForwardsNonBlankUidAndOmitsBlankUid() = runBlocking {
        val requests = mutableListOf<Pair<String?, String?>>()
        val html = """
            <div class="xld xlda">
                <dl id="dl100">
                    <dd class="ptm xs2"><a href="home.php?mod=space&amp;uid=665362">用户</a>：<span>测试记录</span></dd>
                </dl>
            </div>
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            requests += url.queryParameter("uid") to url.queryParameter("view")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(html.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client)
            .build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "acc" })
        repository.getList(SpaceListRequest(SpacePageKind.DOING, uid = "665362", view = "me"), 1)
        repository.getList(SpaceListRequest(SpacePageKind.DOING, uid = "", view = "we"), 1)
        assertEquals(listOf("665362" to "me", null to "we"), requests)
    }

    @Test
    fun differentCommentsOnTheSamePostAreKeptButDuplicateRowsAreRemoved() {
        val one = item("点评", 1, "2026-8-24 03:00").copy(replyExcerpt = "第一条")
        val two = one.copy(replyExcerpt = "第二条")
        val page = mergeUserReplyItems(emptyList(), listOf(one, two, one))
        assertEquals(listOf(one, two), page.items)
        assertFalse(page.hasMore)
    }

    private fun item(type: String, index: Int, time: String) =
        SpaceListItem.UserThread(
            tid = index.toString(),
            title = "title-$index",
            time = time,
            forumName = "forum",
            viewCount = "0",
            replyCount = "0",
            isClosed = false,
            url = "https://bbs.yamibo.com/thread-$index-1-1.html",
            entryType = type,
            postId = index.toString()
        )
}
