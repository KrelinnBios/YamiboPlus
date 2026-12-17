package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageConversation
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import retrofit2.Retrofit

class SpaceRepositoryTest {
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
        val repository = SpaceRepository(api)
        val conversation = PrivateMessageConversation("42", "测试", "1", "test", emptyList())
        val failure = runCatching { repository.sendPrivateMessage(conversation, "本地模拟") }.exceptionOrNull()
        assertTrue(failure?.message?.contains("避免重复发送") == true)
        val retry = runCatching {
            repository.getPrivateMessageConversation("https://bbs.yamibo.com/home.php?mod=space&do=pm&subop=view&touid=42&mobile=no")
        }
        assertTrue(retry.exceptionOrNull()?.message?.contains("登录") == true)
        assertEquals(listOf("POST", "GET", "GET"), methods)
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
        val repository = SpaceRepository(api)
        val request = SpaceListRequest(SpacePageKind.BLOG, uid = "42", view = "me")
        suspend fun ids() = repository.getList(request, 1).items.map { (it as SpaceListItem.Blog).blogId }
        assertEquals(listOf("1"), ids())
        assertEquals(listOf("1"), ids())
        assertEquals(listOf("2", "1"), ids())
        assertTrue(runCatching { ids() }.exceptionOrNull()?.message?.contains("登录") == true)
        assertEquals(List(4) { "GET/blog/me/42/1/no" }, requests)
    }

    @Test
    fun repeatedCommentsShareTargetPageAndReuseRecoveredTimes() = runBlocking {
        val detailRequests = java.util.concurrent.atomic.AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val html = when (request.url.queryParameter("type")) {
                "reply" -> "<div class='tl'></div>"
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
        val repository = SpaceRepository(api)
        val request = SpaceListRequest(SpacePageKind.USER_THREAD, type = "reply")
        repeat(2) {
            val items = repository.getList(request, 1).items.filterIsInstance<SpaceListItem.UserThread>()
            assertEquals(listOf("另一条内容", "一条点评"), items.map { it.replyExcerpt })
            assertEquals(listOf("2026-8-21 09:00", "2026-8-21 08:00"), items.map { it.time })
        }
        assertEquals(1, detailRequests.get())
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
        val repository = SpaceRepository(api)
        val request = SpaceListRequest(SpacePageKind.USER_THREAD, type = "reply")
        val first = repository.getList(request, 1)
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
        val repository = SpaceRepository(api)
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
