package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.network.ForumApi
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.ui.vm.ReplyDraftStore
import retrofit2.Retrofit

class ForumReplyAndCacheMockTest {

    private fun buildServices(
        handler: (okhttp3.Request) -> String
    ): Pair<ForumApi, ProfileApi> {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(handler(request).toResponseBody())
                .build()
        }.build()
        val retrofit = Retrofit.Builder()
            .baseUrl("https://bbs.yamibo.com/")
            .client(client)
            .build()
        return retrofit.create(ForumApi::class.java) to retrofit.create(ProfileApi::class.java)
    }

    private fun fakeProfileJson(formHash: String = "hash123"): String = """
        {
          "Variables": {
            "formhash": "$formHash",
            "member_uid": "1001",
            "member_username": "tester"
          }
        }
    """.trimIndent()

    private fun fakeIndexJson(): String = """
        {
          "Variables": {
            "catlist": [
              {"fid": "1", "name": "江湖", "forums": ["5"]}
            ],
            "forumlist": [
              {"fid": "5", "name": "动漫区", "description": "desc", "todayposts": "10", "threads": "100", "posts": "200"}
            ]
          }
        }
    """.trimIndent()

    private fun fakeFavoriteForumsJson(): String = """
        {
          "Variables": {
            "list": [
              {"id": "5", "title": "动漫区"}
            ]
          }
        }
    """.trimIndent()

    @Test
    fun commentRequiresLoginAndConfirmationBeforeInvalidatingCache() = runBlocking {
        var loggedIn = false
        var hash = ""
        var response = ""
        var requests = 0
        val (api, profile) = buildServices { request ->
            requests++
            assertEquals("POST", request.method)
            assertEquals("yes", request.url.queryParameter("commentsubmit"))
            assertEquals("7", request.url.queryParameter("pid"))
            response
        }
        val cache = ForumPostPageCache()
        val repo = ForumRepository(api = api, profileApi = profile, postPageCache = cache,
            isLoggedInProvider = { loggedIn }, formHashProvider = { hash })
        suspend fun submit() = repo.commentPost("9", "7", "点评[em:2:]")
        assertTrue(runCatching { submit() }.exceptionOrNull()?.message.orEmpty().contains("登录"))
        loggedIn = true
        assertTrue(runCatching { submit() }.exceptionOrNull()?.message.orEmpty().contains("校验"))
        assertEquals(0, requests)
        hash = "hash123"
        cache.putPostPageNumber("tester", "9", "7", 3)
        val failures = listOf(
            """<root reload="1"><![CDATA[<script>errorhandle_commentform('权限不足，请刷新', {});</script>]]></root>""",
            """<div id="messagetext"><p>请刷新页面后重试</p></div>""",
            """<form id="loginform"></form><root reload="1"/>""",
            """<html>Just a moment</html><root reload="1"/>""",
            """<div class="alert_error">权限不足</div><root reload="1"/>""",
            """<root reload="1"><![CDATA[权限不足，请刷新后重试]]></root>""",
            """<root><![CDATA[<script>parent.show_error('', '权限不足');</script>]]></root>""",
            ""
        )
        failures.forEachIndexed { index, body ->
            response = body
            val failure = runCatching { submit() }.exceptionOrNull()
            assertTrue(body, failure is IllegalStateException)
            if (index == 0) assertEquals("权限不足，请刷新", failure?.message)
            assertEquals(3, cache.getPostPageNumber("tester", "9", "7"))
        }
        val successes = listOf(
            """<root><![CDATA[<script>succeedhandle_commentform('', '点评成功', {});</script>]]></root>""",
            """<root reload="1"/>""",
            """<div id="messagetext">点评发表成功</div>"""
        )
        successes.forEach { body ->
            response = body
            cache.putPostPageNumber("tester", "9", "7", 3)
            submit()
            assertNull(cache.getPostPageNumber("tester", "9", "7"))
        }
        assertEquals(failures.size + successes.size, requests)
    }

    @Test
    fun editedFirstPostAndReplyReloadTheirOwnPageWithoutUsingOldResponse() = runBlocking {
        for (isFirstPost in listOf(true, false)) {
            val threadId = "99157"
            val postId = if (isFirstPost) "1001" else "1002"
            val page = if (isFirstPost) 1 else 2
            val oldTitle = "Original topic"
            val newTitle = if (isFirstPost) "Edited topic" else oldTitle
            val topicRoot = "https://bbs.yamibo.com/forum.php"
            val editAction = "$topicRoot?mod=post&action=edit&fid=5&tid=$threadId&pid=$postId"
            val destination = "$topicRoot?mod=viewthread&tid=$threadId&page=$page"
            var saved = false
            val refreshHeaders = mutableListOf<String?>()
            val (forumApi, profileApi) = buildServices { req ->
                assertEquals(page.toString(), req.url.queryParameter("page"))
                refreshHeaders += req.header("Cache-Control")
                val fresh = saved && req.header("Cache-Control") == "no-cache"
                val narrative = if (fresh) "Edited body" else "Original body"
                val subject = if (fresh) newTitle else oldTitle
                """
                    <h1><span id="thread_subject">$subject</span></h1>
                    <div class="pg"><strong>$page</strong></div>
                    <div id="post_$postId">
                      <div class="authi"><a class="xw1" href="space-uid-77.html">Author</a></div>
                      <div class="pi"><strong><a><em>${if (isFirstPost) 1 else 21}</em></a></strong></div>
                      <table><tr><td class="t_f" id="postmessage_$postId">$narrative</td></tr></table>
                    </div>
                """.trimIndent()
            }
            val repo = ForumRepository(
                api = forumApi,
                profileApi = profileApi,
                accountKeyProvider = { "edit-fixture" },
                languageModeProvider = { "simplified" },
                postPageCache = ForumPostPageCache(),
                editFormSubmitter = { action, fields, _ ->
                    assertEquals(editAction, action)
                    assertEquals("Edited body", fields.toMap()["message"])
                    assertEquals("true", fields.toMap()["editsubmit"])
                    assertEquals(newTitle.takeIf { isFirstPost }, fields.toMap()["subject"])
                    saved = true
                    "<div id=post_$postId>Edited body</div>" to destination
                }
            )
            val initial = repo.getPosts(threadId, page)
            assertEquals(oldTitle, initial.thread.subject)
            assertTrue(initial.posts.single().blocks.toString().contains("Original body"))
            repo.editPost(
                forumId = "5", threadId = threadId, postId = postId,
                subject = newTitle.takeIf { isFirstPost }, message = "Edited body",
                loadedForm = org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm(editAction, emptyList())
            )
            assertNull(repo.getCachedPostPage(threadId, page))
            val refreshed = repo.getPosts(threadId, page, forceRefresh = true)
            assertEquals(page, refreshed.page)
            assertEquals(newTitle, refreshed.thread.subject)
            assertTrue(refreshed.posts.single().blocks.toString().contains("Edited body"))
            assertEquals(listOf(null, "no-cache"), refreshHeaders)
        }
    }

    @Test
    fun replySubmitSuccessSendsRepquoteAndClearsDraftOnlyOnSuccess() = runBlocking {
        var capturedQueryRepquote: String? = null
        var capturedBody: String = ""
        val (forumApi, profileApi) = buildServices { req ->
            when {
                req.url.queryParameter("module") == "profile" -> fakeProfileJson("fh_ok")
                req.method == "POST" && req.url.queryParameter("action") == "reply" -> {
                    capturedQueryRepquote = req.url.queryParameter("repquote")
                    val buf = okio.Buffer()
                    req.body?.writeTo(buf)
                    capturedBody = buf.readUtf8()
                    """<root><![CDATA[<div id="messagetext"><p>非常感谢，您的回复已经发布</p></div><script>succeedhandle_fastpost('forum.php', '非常感谢，您的回复已经发布', {})</script>]]></root>"""
                }
                else -> ""
            }
        }
        var storedFormHash = ""
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "1:1001" },
            isLoggedInProvider = { true },
            formHashProvider = { storedFormHash },
            onFormHashUpdated = { storedFormHash = it },
            errorLogger = {}
        )
        val drafts = ReplyDraftStore(accountKeyProvider = { "uid:1001" }, storageFileProvider = { null })
        val quotePost = ForumPost(
            id = "9988",
            threadId = "777",
            author = ForumPostAuthor(id = "2002", name = "被引用作者"),
            createdAt = "2026-12-17",
            floor = 2,
            isOriginalPost = false,
            blocks = emptyList()
        )
        drafts.update("777", quotePost.id, "取消再打开也保留的测试回复")
        assertEquals("取消再打开也保留的测试回复", drafts.get("777", quotePost.id))

        val message = repo.replyThread("777", "5", drafts.get("777", quotePost.id), quotePost)
        drafts.clear("777", quotePost.id)

        assertEquals("9988", capturedQueryRepquote)
        assertTrue(capturedBody.contains("formhash=fh_ok"))
        assertTrue(message.contains("回复已经发布"))
        assertEquals("", drafts.get("777", quotePost.id))
    }

    @Test
    fun replyWithImageUsesVerifiedForumFormAndAttachmentFields() = runBlocking {
        val (forumApi, profileApi) = buildServices { error("Unexpected mobile request") }
        val action = "https://bbs.yamibo.com/forum.php?mod=post&action=reply&fid=5&tid=777&mobile=no"
        var destination = action
        var sentFields: Map<String, String> = emptyMap()
        var sends = 0
        val repository = ForumRepository(
            api = forumApi, profileApi = profileApi, errorLogger = {},
            replyAccountUidProvider = { "1001" },
            replyFormFetcher = { url, _ ->
                """
                <form method="post" action="$destination">
                    <input type="hidden" name="formhash" value="replyhash">
                    <textarea name="message"></textarea>
                </form>
                <script>const ticket = {uid: '1001', hash: 'fixtureHash'};</script>
                """.trimIndent() to url
            },
            replyFormSubmitter = { _, fields, _ ->
                sends++
                sentFields = fields.toMap()
                "<script>succeedhandle_reply()</script>" to action
            }
        )
        assertEquals("1001", repository.loadReplyImageTicket("777", "5", null).uid)
        val message = "Reply body with a selected picture\n\n[attachimg]42[/attachimg]"
        val fields = mapOf("attachnew[42][description]" to "")
        repository.replyThread("777", "5", message, attachmentFields = fields)
        assertEquals(message, sentFields["message"])
        assertEquals("replyhash", sentFields["formhash"])
        assertEquals("", sentFields["attachnew[42][description]"])
        destination = action.replace("tid=777", "tid=123")
        assertTrue(runCatching { repository.replyThread("777", "5", message, attachmentFields = fields) }.isFailure)
        assertEquals(1, sends)
    }

    @Test
    fun replySubmitFailurePreservesDraftAndPropagatesError() = runBlocking {
        val (forumApi, profileApi) = buildServices { req ->
            when {
                req.url.queryParameter("module") == "profile" -> fakeProfileJson("fh_err")
                req.method == "POST" -> """<root><![CDATA[抱歉，您的帖子小于 21 个字符的限制]]></root>"""
                else -> ""
            }
        }
        var storedFormHash = ""
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "1:1001" },
            isLoggedInProvider = { true },
            formHashProvider = { storedFormHash },
            onFormHashUpdated = { storedFormHash = it },
            errorLogger = {}
        )
        val drafts = ReplyDraftStore(accountKeyProvider = { "uid:1001" }, storageFileProvider = { null })
        drafts.update("777", "55", "太短")

        val err = runCatching {
            repo.replyThread("777", "5", drafts.get("777", "55"), null)
        }.exceptionOrNull()

        assertNotNull(err)
        assertTrue(err!!.message!!.contains("至少需要 21 个字符"))
        // Failure must NOT discard draft.
        assertEquals("太短", drafts.get("777", "55"))
    }

    @Test
    fun replySubmitLoginExpiredThrowsLoginPromptAndPreservesDraft() = runBlocking {
        val (forumApi, profileApi) = buildServices { req ->
            when {
                req.url.queryParameter("module") == "profile" -> fakeProfileJson("fh_exp")
                req.method == "POST" -> """<html><form id="loginform" action="member.php?mod=logging">请先登录</form></html>"""
                else -> ""
            }
        }
        var storedFormHash = ""
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "1:1001" },
            isLoggedInProvider = { true },
            formHashProvider = { storedFormHash },
            onFormHashUpdated = { storedFormHash = it },
            errorLogger = {}
        )
        val drafts = ReplyDraftStore(accountKeyProvider = { "uid:1001" }, storageFileProvider = { null })
        drafts.update("777", null, "这是一条登录过期后仍应保留的长回复测试内容，确保不会丢失")

        val err = runCatching {
            repo.replyThread("777", "5", drafts.get("777", null), null)
        }.exceptionOrNull()

        assertNotNull(err)
        assertTrue(err!!.message!!.contains("登录"))
        assertEquals("这是一条登录过期后仍应保留的长回复测试内容，确保不会丢失", drafts.get("777", null))
    }

    @Test
    fun forumIndexCacheAndDraftsAreIsolatedByAccountAndCoreDoesNotWaitForFavorites() = runBlocking {
        var currentAccount = "1:1001"
        var favoritesShouldFail = true
        val (forumApi, profileApi) = buildServices { req ->
            when (req.url.queryParameter("module")) {
                "forumindex" -> fakeIndexJson()
                "myfavforum" -> {
                    if (favoritesShouldFail) throw java.io.IOException("slow/failed favorites")
                    fakeFavoriteForumsJson()
                }
                else -> ""
            }
        }
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { currentAccount },
            isLoggedInProvider = { true },
            formHashProvider = { "" },
            onFormHashUpdated = {},
            errorLogger = {}
        )

        // Core index succeeds even when favorite forums fail.
        val core = repo.getForumIndexCore()
        assertEquals(listOf("江湖"), core.categories.map { it.name })
        assertNotNull(repo.getCachedForumIndex())

        // Merging favorites adds favorite category cleanly.
        favoritesShouldFail = false
        val favs = repo.getFavoriteForums()
        val merged = repo.mergeFavoriteForums(core, favs)
        repo.cacheForumIndex(merged)
        assertEquals(listOf("我收藏的版块", "江湖"), repo.getCachedForumIndex()!!.categories.map { it.name })

        // Switching account isolates both forum index cache and reply drafts.
        val drafts = ReplyDraftStore(accountKeyProvider = { currentAccount }, storageFileProvider = { null })
        drafts.update("777", "123", "账号A的草稿")
        currentAccount = "2:2002"
        assertNull(repo.getCachedForumIndex())
        assertEquals("", drafts.get("777", "123"))
    }

    @Test
    fun threadCacheIsolatesByLanguageAndDigestAndSendsExpectedQueryParams() = runBlocking {
        val capturedUrls = mutableListOf<String>()
        var currentLanguage = "zh-hans"
        val (forumApi, profileApi) = buildServices { req ->
            capturedUrls += req.url.toString()
            when {
                req.url.queryParameter("mod") == "forumdisplay" -> """
                    <html><head><title>动漫区</title></head><body>
                      <div class="bm_h"><h1><a href="forum-5-1.html">动漫区</a></h1></div>
                      <table id="threadlisttableid">
                        <tbody id="normalthread_101">
                          <tr>
                            <th class="new"><a href="thread-101-1-1.html" class="xst">精华主题</a></th>
                            <td class="by"><cite><a href="space-uid-10.html">作者</a></cite><em>2026-12-17</em></td>
                            <td class="num"><a href="thread-101-1-1.html">5</a><em>88</em></td>
                            <td class="by"><cite><a href="space-uid-11.html">回帖人</a></cite><em>2026-12-17</em></td>
                          </tr>
                        </tbody>
                      </table>
                    </body></html>
                """.trimIndent()
                req.url.queryParameter("action") == "viewratings" -> """
                    <root><![CDATA[
                      <table class="list">
                        <tr><th>积分</th><th>用户名</th><th>时间</th><th>理由</th></tr>
                        <tr><td>积分 +2 点</td><td><a href="space-uid-5.html">alice</a></td><td>2026-12-17 12:00</td><td>赞</td></tr>
                      </table>
                    ]]></root>
                """.trimIndent()
                else -> ""
            }
        }
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "1:1001" },
            isLoggedInProvider = { true },
            languageModeProvider = { currentLanguage },
            errorLogger = {}
        )

        repo.getThreads(forumId = "5", page = 1, orderBy = "lastpost", filter = "digest", digest = 1)
        assertTrue(capturedUrls.last().contains("filter=digest"))
        assertTrue(capturedUrls.last().contains("digest=1"))
        assertNotNull(repo.getCachedThreads("5", 1, "lastpost", "digest", null, 1))
        assertNull(repo.getCachedThreads("5", 1, "lastpost", null, null, null))

        currentLanguage = "zh-hant"
        assertNull(repo.getCachedThreads("5", 1, "lastpost", "digest", null, 1))

        val ratings = repo.getAllRatings("101", "555")
        assertEquals(1, ratings.size)
        assertTrue(capturedUrls.last().contains("mobile=no"))
    }

    private fun testPollForm(special: Int = 1) =
        org.shirakawatyu.yamibo.novel.util.forum.DiscuzFormClient.parseForm(
            """
            <form action="/forum.php?mod=post&amp;action=newthread&amp;fid=5&amp;topicsubmit=yes" method="post">
              <input type="hidden" name="formhash" value="example">
              <input type="hidden" name="special" value="$special">
              <input name="subject"><textarea name="message"></textarea>
              <input type="hidden" name="tpolloption" value="1">
              <input name="polloption[]"><textarea name="polloptions"></textarea>
              <input name="maxchoices" value="1"><input name="expiration">
            </form>
            """.trimIndent(),
            "https://bbs.yamibo.com/forum.php?mod=post&action=newthread&fid=5&special=$special",
            "textarea[name=message]"
        )

    @Test
    fun createsPollUsingServerFormAndConfirmsRedirect() = runBlocking {
        val (api, profileApi) = buildServices { error("Unexpected real network path") }
        var posted: List<Pair<String, String>>? = null
        val repository = ForumRepository(api = api, profileApi = profileApi,
            createThreadFormSubmitter = { action, fields, referer ->
                assertTrue(action.contains("fid=5"))
                assertTrue(referer.contains("special=1"))
                posted = fields
                "<html><body>posted</body></html>" to "https://bbs.yamibo.com/thread-123-1-1.html"
            })
        repository.createThread("5", "投票测试", "测试正文", pollOptions = listOf(" 第一项 ", "第二项"),
            maxChoices = 2, expirationDays = 7, loadedForm = testPollForm())
        val fields = requireNotNull(posted)
        assertEquals(listOf("第一项", "第二项"), fields.filter { it.first == "polloption[]" }.map { it.second })
        assertEquals("1", fields.toMap()["special"])
        assertEquals("1", fields.toMap()["tpolloption"])
        assertEquals("2", fields.toMap()["maxchoices"])
        assertEquals("7", fields.toMap()["expiration"])
        assertNull(fields.toMap()["polloptions"])
    }

    @Test
    fun rejectsInvalidPollBeforeSendingAndSurfacesForumRejection() = runBlocking {
        val (api, profileApi) = buildServices { error("Unexpected real network path") }
        var sent = 0
        val repository = ForumRepository(api = api, profileApi = profileApi,
            createThreadFormSubmitter = { action, _, _ ->
                sent++
                "<div id='messagetext'><p>权限不足</p></div>" to action
            })
        suspend fun fails(form: org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm, options: List<String>) =
            runCatching {
                repository.createThread("5", "测试", "正文", pollOptions = options, loadedForm = form)
            }.isFailure
        assertTrue(fails(testPollForm(), listOf("重复", "重复")))
        assertTrue(fails(testPollForm(special = 0), listOf("a", "b")))
        assertEquals(0, sent)
        assertTrue(fails(testPollForm(), listOf("a", "b")))
        assertEquals(1, sent)
    }
}
