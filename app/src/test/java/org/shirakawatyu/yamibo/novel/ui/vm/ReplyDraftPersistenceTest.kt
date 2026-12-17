package org.shirakawatyu.yamibo.novel.ui.vm

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.network.ForumApi
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import retrofit2.Retrofit
import java.io.File
import java.io.IOException

class ReplyDraftPersistenceTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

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

    private fun fakeProfileJson(): String = """
        {"Variables": {"formhash": "fh_test", "member_uid": "1001", "member_username": "tester"}}
    """.trimIndent()

    private fun sampleQuotePost(threadId: String, postId: String, floor: Int = 2): ForumPost =
        ForumPost(
            id = postId,
            threadId = threadId,
            author = ForumPostAuthor(id = "9001", name = "作者$floor"),
            createdAt = "2026-12-17",
            floor = floor,
            isOriginalPost = false,
            blocks = emptyList()
        )

    @Test
    fun draftSurvivesReenteringThreadAndProcessRestartWithNoCredentialsPersisted() = runBlocking {
        val draftFile = File(tempFolder.root, "reply_drafts.json")
        var currentAccount = "uid:1001"
        val storeProcess1 = ReplyDraftStore(
            accountKeyProvider = { currentAccount },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )

        // 同一进程内退出帖子后再进入相同帖子，草稿应仍在。
        storeProcess1.update("100", "2001", "退出帖子再回来依然保留的草稿内容")
        assertEquals("退出帖子再回来依然保留的草稿内容", storeProcess1.get("100", "2001"))
        storeProcess1.flush()

        // 验证磁盘文件只存必要键值，不含敏感凭证字段。
        assertTrue(draftFile.exists())
        val raw = draftFile.readText(Charsets.UTF_8)
        assertFalse(raw.contains("cookie", ignoreCase = true))
        assertFalse(raw.contains("password", ignoreCase = true))
        assertFalse(raw.contains("formhash", ignoreCase = true))
        assertFalse(raw.contains("token", ignoreCase = true))

        // 模拟进程重建：实例化全新的 ReplyDraftStore 指向同一私有文件。
        val storeProcess2 = ReplyDraftStore(
            accountKeyProvider = { currentAccount },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        assertEquals("退出帖子再回来依然保留的草稿内容", storeProcess2.get("100", "2001"))

        // 切换到另一个账号时不应读到原账号草稿。
        currentAccount = "uid:2002"
        assertEquals("", storeProcess2.get("100", "2001"))
    }

    @Test
    fun draftsAreStrictlyIsolatedAcrossAccountsThreadsAndQuotedFloors() = runBlocking {
        val draftFile = File(tempFolder.root, "reply_drafts_iso.json")
        var currentAccount = "uid:1001"
        val store = ReplyDraftStore(
            accountKeyProvider = { currentAccount },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )

        // 账号 1001：两个主题 × (主题回复 + 两个楼层)
        store.update("100", null, "1001-t100-主题回复")
        store.update("100", "p1", "1001-t100-楼层1")
        store.update("100", "p2", "1001-t100-楼层2")
        store.update("200", "p1", "1001-t200-楼层1")

        // 账号 2002：相同主题/楼层写入独立草稿
        currentAccount = "uid:2002"
        store.update("100", "p1", "2002-t100-楼层1")
        store.update("200", null, "2002-t200-主题回复")

        // 访客态
        currentAccount = "guest"
        assertEquals("", store.get("100", "p1"))
        store.update("100", "p1", "guest-t100-楼层1")
        store.flush()

        // 进程重建后再次全量核对两个账号 × 两个主题 × 两个楼层（及主题回复）互不串扰
        var restoredAccount = "uid:1001"
        val restored = ReplyDraftStore(
            accountKeyProvider = { restoredAccount },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        assertEquals("1001-t100-主题回复", restored.get("100", null))
        assertEquals("1001-t100-楼层1", restored.get("100", "p1"))
        assertEquals("1001-t100-楼层2", restored.get("100", "p2"))
        assertEquals("1001-t200-楼层1", restored.get("200", "p1"))
        assertEquals("", restored.get("200", null))

        restoredAccount = "uid:2002"
        assertEquals("2002-t100-楼层1", restored.get("100", "p1"))
        assertEquals("", restored.get("100", "p2"))
        assertEquals("2002-t200-主题回复", restored.get("200", null))

        restoredAccount = "guest"
        assertEquals("guest-t100-楼层1", restored.get("100", "p1"))
    }

    @Test
    fun discardAndSuccessfulSubmitClearOnlyTargetDraftWhileFailurePreservesIt() = runBlocking {
        val draftFile = File(tempFolder.root, "reply_drafts_ops.json")
        var replyShouldFail = false
        val (forumApi, profileApi) = buildServices { req ->
            when {
                req.url.queryParameter("module") == "profile" -> fakeProfileJson()
                req.method == "POST" && req.url.queryParameter("action") == "reply" -> {
                    if (replyShouldFail) throw IOException("network timeout")
                    """<root><![CDATA[<div id="messagetext"><p>非常感谢，您的回复已经发布</p></div><script>succeedhandle_fastpost('forum.php', '非常感谢，您的回复已经发布', {})</script>]]></root>"""
                }
                else -> ""
            }
        }
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "uid:1001" },
            isLoggedInProvider = { true },
            formHashProvider = { "" },
            onFormHashUpdated = {},
            errorLogger = {}
        )
        val store = ReplyDraftStore(
            accountKeyProvider = { "uid:1001" },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        val p1 = sampleQuotePost("500", "11", floor = 2)
        val p2 = sampleQuotePost("500", "12", floor = 3)
        store.update("500", p1.id, "引用2楼的回复草稿")
        store.update("500", p2.id, "引用3楼待丢弃的草稿")
        store.update("500", null, "主题回复将因失败而保留的完整正文内容测试至少21字以上")
        store.flush()

        // 1. 主动丢弃 3 楼草稿 -> 清空并持久化，不影响 2 楼与主题草稿
        store.clear("500", p2.id)
        store.flush()
        assertEquals("", store.get("500", p2.id))
        assertEquals("引用2楼的回复草稿", store.get("500", p1.id))

        // 2. 主题回复网络失败 -> 绝不清空草稿
        replyShouldFail = true
        val failResult = executeReplySubmission(
            repository = repo,
            draftStore = store,
            threadId = "500",
            forumId = "5",
            message = store.get("500", null),
            quotePost = null
        )
        assertTrue(failResult.isFailure)
        store.flush()
        assertEquals("主题回复将因失败而保留的完整正文内容测试至少21字以上", store.get("500", null))

        // 3. 2 楼引用回复发送成功 -> 仅清空 2 楼草稿，主题草稿完好
        replyShouldFail = false
        val okResult = executeReplySubmission(
            repository = repo,
            draftStore = store,
            threadId = "500",
            forumId = "5",
            message = store.get("500", p1.id),
            quotePost = p1
        )
        assertTrue(okResult.isSuccess)
        store.flush()

        val restarted = ReplyDraftStore(
            accountKeyProvider = { "uid:1001" },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        assertEquals("", restarted.get("500", p1.id))
        assertEquals("", restarted.get("500", p2.id))
        assertEquals("主题回复将因失败而保留的完整正文内容测试至少21字以上", restarted.get("500", null))
    }

    @Test
    fun staleSuccessCallbackAndDelayedDiskLoadDoNotOverwriteNewerUserEdits() = runBlocking {
        val draftFile = File(tempFolder.root, "reply_drafts_race.json")
        // 预写入一条磁盘旧数据，验证未加载完前用户输入的新编辑不会被旧磁盘数据覆盖。
        val seedStore = ReplyDraftStore(
            accountKeyProvider = { "uid:1001" },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        seedStore.update("888", "99", "磁盘里的旧草稿")
        seedStore.flush()

        val freshStore = ReplyDraftStore(
            accountKeyProvider = { "uid:1001" },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        // 在 get/ensureLoaded 前直接编辑：新编辑必须胜过磁盘旧草稿。
        freshStore.update("888", "99", "用户正在输入的新草稿内容")
        assertEquals("用户正在输入的新草稿内容", freshStore.get("888", "99"))

        // 模拟挂起的慢速回复请求（提交内容 A），在请求完成前用户又改写了草稿内容 B。
        val requestEntered = CompletableDeferred<Unit>()
        val allowRequestFinish = CompletableDeferred<Unit>()
        val (forumApi, profileApi) = buildServices { req ->
            when {
                req.url.queryParameter("module") == "profile" -> fakeProfileJson()
                req.method == "POST" && req.url.queryParameter("action") == "reply" -> {
                    requestEntered.complete(Unit)
                    runBlocking { allowRequestFinish.await() }
                    """<root><![CDATA[<div id="messagetext"><p>非常感谢，您的回复已经发布</p></div><script>succeedhandle_fastpost('forum.php', '非常感谢，您的回复已经发布', {})</script>]]></root>"""
                }
                else -> ""
            }
        }
        val repo = ForumRepository(
            api = forumApi,
            profileApi = profileApi,
            accountKeyProvider = { "uid:1001" },
            isLoggedInProvider = { true },
            formHashProvider = { "" },
            onFormHashUpdated = {},
            errorLogger = {}
        )
        val quote = sampleQuotePost("888", "77", floor = 5)
        freshStore.update("888", quote.id, "第一次发送的旧文本A")

        val slowSubmit = async(Dispatchers.IO) {
            executeReplySubmission(
                repository = repo,
                draftStore = freshStore,
                threadId = "888",
                forumId = "5",
                message = "第一次发送的旧文本A",
                quotePost = quote
            )
        }
        requestEntered.await()

        // 请求在途期间用户修改为文本 B。
        freshStore.update("888", quote.id, "用户在发送完成前新编辑的文本B")
        allowRequestFinish.complete(Unit)

        val submitResult = slowSubmit.await()
        assertTrue(submitResult.isSuccess)
        // 旧请求成功回调到达后，不能清空或覆盖用户新编辑的文本 B！
        assertEquals("用户在发送完成前新编辑的文本B", freshStore.get("888", quote.id))
        freshStore.flush()

        val afterRestart = ReplyDraftStore(
            accountKeyProvider = { "uid:1001" },
            storageFileProvider = { draftFile },
            saveDebounceMs = 0L
        )
        assertEquals("用户在发送完成前新编辑的文本B", afterRestart.get("888", quote.id))
    }
}
