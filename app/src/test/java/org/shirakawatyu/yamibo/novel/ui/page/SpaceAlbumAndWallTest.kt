package org.shirakawatyu.yamibo.novel.ui.page

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import java.io.IOException

class SpaceAlbumAndWallTest {

    private suspend fun waitUntil(label: String, predicate: () -> Boolean) {
        repeat(100) {
            if (predicate()) return
            delay(15L)
        }
        assertTrue("Condition timed out: $label", predicate())
    }

    private fun albumListHtml(
        uid: String,
        items: List<Pair<String, String>>,
        page: Int = 1,
        nextPage: Int? = null,
        prevPage: Int? = null
    ): String {
        val li = items.joinToString("\n") { (id, name) ->
            """
            <li>
              <div class="c"><a href="home.php?mod=space&amp;uid=$uid&amp;do=album&amp;id=$id"><img src="/data/attachment/album/$id.jpg"></a></div>
              <p><a href="home.php?mod=space&amp;uid=$uid&amp;do=album&amp;id=$id">$name</a></p>
              <span class="xg1">5 张</span>
            </li>
            """.trimIndent()
        }
        val prev = prevPage?.let { """<a class="prev" href="home.php?mod=space&amp;uid=$uid&amp;do=album&amp;page=$it">上一页</a>""" }.orEmpty()
        val next = nextPage?.let { """<a class="nxt" href="home.php?mod=space&amp;uid=$uid&amp;do=album&amp;page=$it">下一页</a>""" }.orEmpty()
        return """
            <html><body>
              <h1 class="mt">图库</h1>
              <ul class="ml mla">$li</ul>
              <div class="pg">$prev<strong>$page</strong>$next</div>
            </body></html>
        """.trimIndent()
    }

    private fun albumPicsHtml(uid: String, albumId: String, pics: List<String>, page: Int = 1): String {
        val li = pics.mapIndexed { idx, src ->
            """<li><a href="home.php?mod=space&amp;uid=$uid&amp;do=album&amp;picid=${idx + 1}"><img src="$src"></a></li>"""
        }.joinToString("\n")
        return """
            <html><body>
              <h1 class="mt">我的日常相册</h1>
              <ul class="ml mlp">$li</ul>
              <div class="pg"><strong>$page</strong></div>
            </body></html>
        """.trimIndent()
    }

    private fun wallHtml(
        uid: String,
        commentsHtml: String,
        canPost: Boolean = true,
        page: Int = 1,
        nextPage: Int? = null,
        prevPage: Int? = null
    ): String {
        val form = if (canPost) {
            """
            <form id="quickcommentform_$uid" action="home.php?mod=spacecp&amp;ac=comment&amp;inajax=1" method="post">
              <input type="hidden" name="formhash" value="fh_wall" />
              <input type="hidden" name="id" value="$uid" />
              <input type="hidden" name="idtype" value="uid" />
              <textarea name="message"></textarea>
            </form>
            """.trimIndent()
        } else {
            ""
        }
        val prev = prevPage?.let { """<a class="prev" href="home.php?mod=space&amp;uid=$uid&amp;do=wall&amp;page=$it">上一页</a>""" }.orEmpty()
        val next = nextPage?.let { """<a class="nxt" href="home.php?mod=space&amp;uid=$uid&amp;do=wall&amp;page=$it">下一页</a>""" }.orEmpty()
        return """
            <html><body>
              $form
              <div id="comment_ul">$commentsHtml</div>
              <div class="pg">$prev<strong>$page</strong>$next</div>
            </body></html>
        """.trimIndent()
    }

    @Test
    fun parseWallPageExtractsQuoteAndContentSeparatelyAndHandlesSimpleComment() {
        val html = wallHtml(
            uid = "1001",
            commentsHtml = """
                <dl id="comment_901_li">
                  <dd class="avt"><img src="/uc_server/avatar.php?uid=22"></dd>
                  <dt>
                    <a id="author_901" href="space-uid-22.html">发电菠萝</a>
                    <span class="xg1">2024-3-4 23:06</span>
                    <span class="y">
                      <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=reply&amp;cid=901">回复</a>
                      <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=delete&amp;cid=901">删除</a>
                    </span>
                  </dt>
                  <dd id="comment_901">
                    <div class="quote"><blockquote>krelinnbios: 之前弄的太粉了……</blockquote></div>
                    看了...！但是站错cp....
                  </dd>
                </dl>
                <dl id="comment_902_li">
                  <dt>
                    <a id="author_902" href="space-uid-22.html">发电菠萝</a>
                    <span class="xg1">2024-3-4 11:46</span>
                  </dt>
                  <dd id="comment_902">新背景真好看</dd>
                </dl>
            """.trimIndent()
        )

        val page = SpaceAccountParser.parseWallPage(html, "https://bbs.yamibo.com/home.php?mod=space&uid=1001&do=wall")
        assertEquals(2, page.comments.size)
        assertEquals("krelinnbios: 之前弄的太粉了……", page.comments[0].quoteText)
        assertEquals("看了...！但是站错cp....", page.comments[0].content)
        assertTrue(page.comments[0].replyUrl.contains("op=reply"))
        assertTrue(page.comments[0].deleteUrl.contains("op=delete"))
        assertEquals("", page.comments[1].quoteText)
        assertEquals("新背景真好看", page.comments[1].content)
    }

    @Test
    fun albumsControllerSupportsSelfDefaultViewTabsEmptyPagingErrorRetryAndAccountIsolation() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        var failNext = false
        var currentAccount = "1:1001"
        val slowGate = CompletableDeferred<Unit>()
        var blockNext1001 = false

        val repo = SpaceAccountRepository(
            fetchHtml = { url, _ ->
                requestedUrls += url
                if (failNext) throw IOException("network error")
                if (blockNext1001 && "uid=1001" in url) {
                    slowGate.await()
                }
                val html = when {
                    "id=88" in url -> albumPicsHtml("1001", "88", listOf("/data/attachment/album/p1.jpg.thumb.jpg"))
                    "view=we" in url -> albumListHtml("1001", emptyList())
                    "view=all" in url -> albumListHtml("0", listOf("99" to "全站图集"), page = 1, nextPage = 2)
                    "uid=2002" in url -> albumListHtml("2002", listOf("201" to "账号B相册"))
                    "&page=2" in url -> albumListHtml("1001", listOf("89" to "第二页相册"), page = 2, prevPage = 1)
                    else -> albumListHtml("1001", listOf("88" to "我的第一本相册"), page = 1, nextPage = 2)
                }
                html to url
            }
        )

        val scope = CoroutineScope(Dispatchers.Default + Job())
        try {
            val holder = SpaceAlbumsStateHolder(
                repo = repo,
                accountKeyProvider = { currentAccount },
                scope = scope,
                ioDispatcher = Dispatchers.IO
            )

            // 1. 未登录且无 UID 必须报错而非空白页。
            holder.load(uid = "", albumId = "")
            assertFalse(holder.loading)
            assertNull(holder.page)
            assertNotNull(holder.error)

            // 2. 自己相册默认使用 view=me & from=space，加载列表并支持分页。
            holder.ensureLoaded(uid = "1001", albumId = "")
            waitUntil("album step 2 load, err=${holder.error}") { !holder.loading && holder.page != null }
            assertTrue(requestedUrls.last().contains("do=album&view=me&from=space"))
            assertEquals(listOf("我的第一本相册"), holder.page!!.albums.map { it.name })

            // 分页失败保留旧数据，重试后成功翻页。
            failNext = true
            holder.openPageUrl(uid = "1001", albumId = "", url = holder.page!!.nextUrl)
            waitUntil("album step 2 page fail") { !holder.loading && holder.error != null }
            assertEquals(listOf("我的第一本相册"), holder.page!!.albums.map { it.name })

            failNext = false
            holder.refresh(uid = "1001", albumId = "")
            waitUntil("album step 2 retry page 2, page=${holder.page?.page}, err=${holder.error}") { !holder.loading && holder.page?.page == 2 }
            assertEquals(listOf("第二页相册"), holder.page!!.albums.map { it.name })

            // 3. 切换「好友的相册」验证空列表清晰呈现。
            holder.selectView(uid = "1001", albumId = "", view = "we")
            waitUntil("album step 3 we, err=${holder.error}") { !holder.loading && holder.page != null && holder.selectedView == "we" }
            assertTrue(holder.page!!.albums.isEmpty())

            // 4. 打开具体相册照片列表。
            holder.load(uid = "1001", albumId = "88")
            waitUntil("album step 4 pics, err=${holder.error}") { !holder.loading && holder.page?.pictures?.isNotEmpty() == true }
            assertEquals(listOf("https://bbs.yamibo.com/data/attachment/album/p1.jpg"), holder.page!!.pictures)

            // 5. 账号切换隔离：慢请求回包不覆盖新账号数据。
            blockNext1001 = true
            holder.load(uid = "1001", albumId = "", view = "me")
            currentAccount = "2:2002"
            holder.ensureLoaded(uid = "2002", albumId = "")
            waitUntil("album step 5 isolation, err=${holder.error}, name=${holder.page?.albums?.firstOrNull()?.name}") { !holder.loading && holder.page?.albums?.firstOrNull()?.name == "账号B相册" }

            // 释放旧账号 1001 慢请求，不应覆盖 2002 的画面。
            slowGate.complete(Unit)
            delay(50L)
            assertEquals("账号B相册", holder.page?.albums?.firstOrNull()?.name)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun wallControllerSupportsMockWriteReplyDeleteEmptyPagingAndAccountIsolation() = runBlocking {
        val postedFields = mutableListOf<List<Pair<String, String>>>()
        var wallComments = listOf(
            """
            <dl id="comment_501_li">
              <dt>
                <a id="author_501" href="space-uid-33.html">好友甲</a>
                <span class="xg1">2026-12-17 04:00</span>
                <span class="y">
                  <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=reply&amp;cid=501">回复</a>
                  <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=delete&amp;cid=501">删除</a>
                </span>
              </dt>
              <dd id="comment_501">早安！</dd>
            </dl>
            """.trimIndent()
        )
        var currentAccount = "1:1001"
        var failRead = false
        val toasts = mutableListOf<String>()

        val repo = SpaceAccountRepository(
            fetchHtml = { url, _ ->
                if (failRead) throw IOException("timeout")
                when {
                    "ac=comment&op=reply" in url -> {
                        """
                        <form action="home.php?mod=spacecp&amp;ac=comment&amp;op=reply&amp;inajax=1" method="post">
                          <input type="hidden" name="formhash" value="fh_r" />
                          <textarea name="message"></textarea>
                        </form>
                        """.trimIndent() to url
                    }
                    "ac=comment&op=delete" in url -> {
                        """
                        <form action="home.php?mod=spacecp&amp;ac=comment&amp;op=delete&amp;inajax=1" method="post">
                          <input type="hidden" name="formhash" value="fh_d" />
                        </form>
                        """.trimIndent() to url
                    }
                    "uid=2002" in url -> wallHtml("2002", "") to url
                    "&page=2" in url -> wallHtml("1001", "", page = 2, prevPage = 1) to url
                    else -> wallHtml("1001", wallComments.joinToString("\n"), page = 1, nextPage = 2) to url
                }
            },
            submitForm = { action, fields, _ ->
                postedFields += fields
                when {
                    "op=delete" in action -> {
                        wallComments = emptyList()
                        """<root><![CDATA[<script>succeedhandle_delete('home.php', '删除成功', {})</script>]]></root>""" to action
                    }
                    "op=reply" in action -> {
                        """<root><![CDATA[<script>succeedhandle_reply('home.php', '回复成功', {})</script>]]></root>""" to action
                    }
                    else -> {
                        """<root><![CDATA[<script>succeedhandle_qc('home.php', '评论成功', {})</script>]]></root>""" to action
                    }
                }
            }
        )

        val scope = CoroutineScope(Dispatchers.Default + Job())
        try {
            val holder = SpaceWallStateHolder(
                repo = repo,
                accountKeyProvider = { currentAccount },
                scope = scope,
                ioDispatcher = Dispatchers.IO,
                onToast = { toasts += it }
            )

            // 1. 失败与重试。
            failRead = true
            holder.ensureLoaded("1001")
            waitUntil("wall step 1 fail") { !holder.loading && holder.error != null }
            assertNull(holder.page)

            failRead = false
            holder.read("1001")
            waitUntil("wall step 1 retry, err=${holder.error}") { !holder.loading && holder.page != null }
            assertEquals("早安！", holder.page!!.comments.single().content)

            // 2. Mock 发表留言。
            holder.send("1001", "这是一条模拟留言")
            waitUntil("wall step 2 send, toasts=$toasts") { !holder.sending && !holder.loading && "留言已提交" in toasts }
            assertTrue(postedFields.last().any { it.first == "commentsubmit" && it.second == "true" })
            assertTrue(postedFields.last().any { it.first == "message" && it.second == "这是一条模拟留言" })

            // 3. Mock 回复留言。
            val target = holder.page!!.comments.single()
            holder.replyComment("1001", target, "模拟回复")
            waitUntil("wall step 3 reply, toasts=$toasts") { !holder.sending && !holder.loading && "回复已提交" in toasts }
            assertTrue(postedFields.last().any { it.first == "commentsubmit" && it.second == "true" })
            assertTrue(postedFields.last().any { it.first == "message" && it.second == "模拟回复" })

            // 4. Mock 删除留言并刷新为空列表。
            holder.deleteComment("1001", target)
            waitUntil("wall step 4 delete, toasts=$toasts, size=${holder.page?.comments?.size}") { !holder.sending && !holder.loading && holder.page?.comments?.isEmpty() == true }
            assertTrue(postedFields.last().any { it.first == "deletesubmit" && it.second == "true" })
            assertTrue("留言已删除" in toasts)

            // 5. 账号切换后清空旧列表并重新加载新账号。
            currentAccount = "2:2002"
            holder.ensureLoaded("2002")
            waitUntil("wall step 5 isolation, err=${holder.error}") { !holder.loading && holder.page != null }
            assertTrue(holder.page!!.comments.isEmpty())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun albumTileCandidateFallbackAndInvalidStateWorkAsExpected() {
        assertTrue(albumImageCandidates("").isEmpty())
        val candidates = albumImageCandidates(
            primaryUrl = "https://bbs.yamibo.com/data/attachment/album/sample.jpg.thumb.jpg",
            fallbackUrl = "https://bbs.yamibo.com/data/attachment/album/sample.jpg"
        )
        assertEquals(2, candidates.size)
        assertEquals(1, nextAlbumImageCandidateIndex(candidates, 0))
        assertNull(nextAlbumImageCandidateIndex(candidates, 1))

        val singleCandidate = albumImageCandidates(
            primaryUrl = "https://bbs.yamibo.com/data/attachment/album/sample.jpg",
            fallbackUrl = "https://bbs.yamibo.com/data/attachment/album/sample.jpg"
        )
        assertEquals(1, singleCandidate.size)
        assertNull(nextAlbumImageCandidateIndex(singleCandidate, 0))
    }
}
