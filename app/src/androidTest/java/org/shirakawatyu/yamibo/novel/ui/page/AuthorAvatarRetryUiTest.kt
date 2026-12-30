package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.network.HttpException
import coil.request.ImageResult
import coil.request.SuccessResult
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.ui.vm.ForumVM
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock
import org.shirakawatyu.yamibo.novel.network.ForumApi
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.repository.ForumPostPageCache
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import org.shirakawatyu.yamibo.novel.ui.vm.ForumThreadVM
import retrofit2.Retrofit

class AuthorAvatarRetryUiTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var originalLoader: ImageLoader

    @Before fun saveImageLoader() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        originalLoader = Coil.imageLoader(context)
    }

    @After fun restoreImageLoader() {
        Coil.setImageLoader(originalLoader)
    }

    private fun solidBitmap(color: Int): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun httpError(url: String, code: Int): HttpException = HttpException(
        Response.Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .build()
    )

    @Test fun avatarRetriesBlockedChainOnRefreshWithoutRefetchingLoadedOrLooping404() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val blockedUrl = "https://example.test/avatar-blocked.png"
        val loadedUrl = "https://example.test/avatar-ok.png"
        val missingUrl = "https://example.test/avatar-404.png"

        val counts = ConcurrentHashMap<String, AtomicInteger>()
        fun count(url: String) = counts.getOrPut(url) { AtomicInteger(0) }

        val customLoader = ImageLoader.Builder(context)
            .components {
                add(Interceptor { chain ->
                    val url = chain.request.data.toString()
                    val n = count(url).incrementAndGet()
                    when (url) {
                        blockedUrl -> {
                            if (n == 1) throw httpError(url, 403)
                            SuccessResult(
                                drawable = BitmapDrawable(context.resources, solidBitmap(AndroidColor.rgb(78, 161, 255))),
                                request = chain.request,
                                dataSource = DataSource.NETWORK
                            )
                        }
                        loadedUrl -> SuccessResult(
                            drawable = BitmapDrawable(context.resources, solidBitmap(AndroidColor.rgb(72, 187, 120))),
                            request = chain.request,
                            dataSource = DataSource.MEMORY_CACHE
                        )
                        missingUrl -> throw httpError(url, 404)
                        else -> chain.proceed(chain.request)
                    }
                })
            }
            .build()
        Coil.setImageLoader(customLoader)

        val retryGen = mutableIntStateOf(0)
        compose.setContent {
            _300文学Theme {
                Row(
                    Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp)
                        .testTag("avatar-row"),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AuthorAvatarV2("甲", blockedUrl, 40, retryGeneration = retryGen.intValue)
                        Text("403→恢复", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AuthorAvatarV2("乙", loadedUrl, 40, retryGeneration = retryGen.intValue)
                        Text("已加载", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AuthorAvatarV2("丙", missingUrl, 40, retryGeneration = retryGen.intValue)
                        Text("404占位", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 首次进入：403 和 404 显示占位字母，已加载显示图片
        compose.waitUntil(5000) { count(blockedUrl).get() == 1 && count(loadedUrl).get() == 1 && count(missingUrl).get() == 1 }
        compose.onNodeWithText("甲", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("丙", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("乙", useUnmergedTree = true).assertDoesNotExist()
        // 验证未自动重试 403 或 404
        Thread.sleep(1700)
        assertEquals(1, count(blockedUrl).get())
        assertEquals(1, count(missingUrl).get())

        // 触发刷新：递增 retryGeneration
        compose.runOnIdle { retryGen.intValue = 1 }
        compose.waitUntil(5000) { count(blockedUrl).get() == 2 && count(missingUrl).get() == 2 }
        compose.waitForIdle()
        // 403 恢复后占位文字消失，已加载头像不重复发起请求，404 仍保持占位
        compose.onNodeWithText("甲", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("丙", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(1, count(loadedUrl).get())

        val image = compose.onNodeWithTag("avatar-row").captureToImage()
        val pixels = image.toPixelMap()
        assertTrue(pixels.width > 0 && pixels.height > 0)
        File(context.filesDir, "avatar-retry-states.png").outputStream().use {
            assertTrue(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun refreshRecoversUndecodableAvatarAndUnavailableSignature() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val stamp = System.nanoTime()
        val avatar = "https://bbs.yamibo.com/uc_server/data/avatar/test-$stamp.jpg"
        val signature = "https://bbs.yamibo.com/data/attachment/album/sign-$stamp.png"
        val post = ForumPost(
            "5", "1", ForumPostAuthor(name = "测试用户"), "", floor = 5, isOriginalPost = false,
            blocks = emptyList(), signatureBlocks = listOf(ForumPostBlock.Image(signature, "签名图片"))
        )
        val png = java.io.ByteArrayOutputStream().apply {
            solidBitmap(AndroidColor.rgb(72, 187, 120)).compress(Bitmap.CompressFormat.PNG, 100, this)
        }.toByteArray()
        val avatarCalls = AtomicInteger()
        val signatureCalls = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val first = when (request.url.toString()) {
                avatar -> avatarCalls.incrementAndGet() == 1
                signature -> signatureCalls.incrementAndGet() == 1
                else -> error("unexpected request")
            }
            val now = System.currentTimeMillis()
            val headers = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .sentRequestAtMillis(now).receivedResponseAtMillis(now)
                .code(if (first && request.url.toString() == signature) 503 else 200)
                .message("fixture")
                .header("Cache-Control", "max-age=86400")
                .header("Content-Type", if (first) "text/html" else "image/png")
                .build()
            headers.newBuilder().networkResponse(headers)
                .body(if (first) "<html>error</html>".toResponseBody() else png.toResponseBody())
                .build()
        }.build()
        Coil.setImageLoader(originalLoader.newBuilder().callFactory(client).build())
        val generation = mutableIntStateOf(0)
        val showAvatar = androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            _300文学Theme {
                Column(Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).testTag("images")) {
                    if (showAvatar.value) AuthorAvatarV2("甲", avatar, 40, retryGeneration = generation.intValue)
                    ForumPostContentV2(post, "", {}, {}, retryGeneration = generation.intValue)
                }
            }
        }
        compose.waitUntil(5000) {
            compose.onAllNodesWithText("图片加载失败").fetchSemanticsNodes().isNotEmpty() && avatarCalls.get() == 1
        }
        compose.onNodeWithText("甲").assertIsDisplayed()
        fun capture(name: String) {
            val image = compose.onNodeWithTag("images").captureToImage().asAndroidBitmap()
            File(context.filesDir, name).outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        capture("signature-failed.png")
        compose.runOnIdle { generation.intValue++ }
        compose.waitUntil(5000) {
            signatureCalls.get() == 2 && avatarCalls.get() == 2 &&
                compose.onAllNodesWithText("甲").fetchSemanticsNodes().isEmpty() &&
                compose.onNodeWithTag("images").captureToImage().toPixelMap().let { pixels ->
                    pixels[pixels.width / 2, pixels.height / 2].green > 0.65f &&
                        pixels[pixels.width / 2, pixels.height / 2].red < 0.35f
                }
        }
        capture("signature-restored.png")
        compose.onNodeWithText("图片加载失败").assertDoesNotExist()
        compose.onNodeWithText("甲").assertDoesNotExist()
        // 同一头像离开列表再进入，应命中刚恢复的缓存。
        compose.runOnIdle { showAvatar.value = false }
        compose.waitForIdle()
        compose.runOnIdle { showAvatar.value = true }
        compose.onNodeWithText("甲").assertDoesNotExist()
        compose.runOnIdle { generation.intValue++ }
        compose.waitForIdle()
        assertEquals(2, avatarCalls.get())
        assertEquals(2, signatureCalls.get())
    }

    @Test fun boardRetriesOnlyAfterSuccessfulExplicitRefresh() {
        val failures = AtomicInteger()
        val html = """<table id="threadlisttableid"><tbody id="normalthread_1"><tr>
            <th><a class="xst" href="thread-1-1-1.html">测试帖子</a></th>
            <td class="by"><cite><a href="space-uid-123.html">作者</a></cite></td>
        </tr></tbody></table>"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val board = request.url.queryParameter("mod") == "forumdisplay"
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (board && failures.get() > 0) 503 else 200)
                .message("fixture").body((if (board) html else "{}").toResponseBody()).build()
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build()
        val repo = ForumRepository(
            api = retrofit.create(ForumApi::class.java), profileApi = retrofit.create(ProfileApi::class.java),
            isLoggedInProvider = { false }, languageModeProvider = { "test-board" }
        )
        val vm = compose.runOnIdle { ForumVM(repo).apply { openForum(ForumBoard("5", "动漫区")) } }
        compose.waitUntil(5000) { vm.uiState.value.threads.isNotEmpty() }
        assertEquals("123", vm.uiState.value.threads.single().authorId)
        assertEquals(0, vm.uiState.value.avatarRetryGeneration)
        failures.set(1)
        compose.runOnIdle { vm.refresh() }
        compose.waitUntil(5000) { vm.uiState.value.error != null }
        assertEquals(0, vm.uiState.value.avatarRetryGeneration)
        failures.set(0)
        compose.runOnIdle { vm.refresh() }
        compose.waitUntil(5000) { !vm.uiState.value.isLoading }
        assertEquals(1, vm.uiState.value.avatarRetryGeneration)
    }

    @Test fun threadVmIncrementsAvatarRetryGenerationOnlyOnSuccessfulRefresh() {
        var shouldFail = false
        var requestCount = 0
        val html = """
            <html><body>
              <h1 class="ts"><span id="thread_subject">测试主题</span></h1>
              <div id="post_101">
                <div class="authi"><a href="space-uid-9.html">楼主</a><em id="authorposton101">发表于 2026-12-28 12:00</em></div>
                <div class="pi"><strong><a><em>1</em></a></strong></div>
                <div id="postmessage_101">正文内容</div>
              </div>
            </body></html>
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requestCount++
            if (shouldFail) {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("ERR")
                    .body("".toResponseBody())
                    .build()
            } else {
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody())
                    .build()
            }
        }.build()
        val retrofit = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build()
        val cache = ForumPostPageCache()
        val repo = ForumRepository(
            api = retrofit.create(ForumApi::class.java),
            profileApi = retrofit.create(ProfileApi::class.java),
            accountKeyProvider = { "tester" },
            languageModeProvider = { "zh-hans" },
            onFormHashUpdated = {},
            postPageCache = cache
        )

        // 1. 先预热缓存
        runBlocking { repo.getPosts("900", 1) }
        assertEquals(1, requestCount)

        // 2. 从显式页码命中缓存打开：快速显示，不增加 avatarRetryGeneration，不发额外请求
        val vm = ForumThreadVM(threadId = "900", initialPage = 1, repository = repo)
        assertEquals(0, vm.uiState.value.avatarRetryGeneration)
        assertEquals(1, vm.uiState.value.posts.size)
        assertEquals(1, requestCount)

        // 3. 主动刷新成功：递增 avatarRetryGeneration
        vm.refresh()
        compose.waitUntil(5000) { !vm.uiState.value.isLoading && vm.uiState.value.avatarRetryGeneration == 1 }
        assertEquals(2, requestCount)

        // 4. 主动刷新失败：不递增 avatarRetryGeneration
        shouldFail = true
        vm.refresh()
        compose.waitUntil(5000) { !vm.uiState.value.isLoading && vm.uiState.value.error != null }
        assertEquals(1, vm.uiState.value.avatarRetryGeneration)

        // 5. reloadEditedPage 成功：再次递增 avatarRetryGeneration
        shouldFail = false
        vm.reloadEditedPage()
        compose.waitUntil(5000) { !vm.uiState.value.isLoading && vm.uiState.value.avatarRetryGeneration == 2 }
        assertNotEquals(0, vm.uiState.value.avatarRetryGeneration)
    }
}
