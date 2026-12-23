package org.shirakawatyu.yamibo.novel.util.network

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit

class ForumImageSessionPolicyTest {
    @Test fun onlyTrustedPublicAvatarsUseTheLimitedRequestQueue() {
        fun check(url: String) = ForumImageSessionPolicy.isForumAvatarUrl(Request.Builder().url(url).build().url)
        assertTrue(check("https://bbs.yamibo.com/uc_server/avatar.php?uid=10&size=small"))
        assertTrue(check("https://bbs.yamibo.com/uc_server/data/avatar/000/00/00/10_avatar_small.jpg"))
        assertFalse(check("https://bbs.yamibo.com/attachment/forum/test.jpg"))
        assertFalse(check("https://example.com/uc_server/avatar.php"))
        assertFalse(check("https://bbs.yamibo.com:8443/uc_server/avatar.php"))
    }

    @Test
    fun avatarRetryDistinguishesTemporaryErrorsFromMissingOrForbiddenImages() {
        fun http(code: Int): Throwable = coil.network.HttpException(
            okhttp3.Response.Builder()
                .request(Request.Builder().url("https://bbs.yamibo.com/uc_server/data/avatar/test.jpg").build())
                .protocol(okhttp3.Protocol.HTTP_1_1).code(code).message("test").build()
        )
        assertTrue(ForumImageSessionPolicy.isRetryableAvatarFailure(java.net.SocketTimeoutException()))
        assertTrue(ForumImageSessionPolicy.isRetryableAvatarFailure(java.net.UnknownHostException()))
        listOf(408, 500, 503).forEach { assertTrue(ForumImageSessionPolicy.isRetryableAvatarFailure(http(it))) }
        listOf(400, 401, 403, 404, 405, 410, 429).forEach { assertFalse(ForumImageSessionPolicy.isRetryableAvatarFailure(http(it))) }
        assertFalse(ForumImageSessionPolicy.isRetryableAvatarFailure(IllegalArgumentException("bad image")))
        listOf(401, 403, 405, 429).forEach { assertTrue(ForumImageSessionPolicy.shouldStopImageFallback(http(it))) }
        listOf(404, 408, 410, 500).forEach { assertFalse(ForumImageSessionPolicy.shouldStopImageFallback(http(it))) }
    }
    private val fakeAuthA = "${org.shirakawatyu.yamibo.novel.util.YamiboSession.AUTHENTICATION_COOKIE_NAME}=mockA; abymg_id=waf1"
    private val fakeAuthB = "${org.shirakawatyu.yamibo.novel.util.YamiboSession.AUTHENTICATION_COOKIE_NAME}=mockB; abymg_id=waf1"

    private data class StubResponse(
        val code: Int,
        val location: String? = null,
        val body: String = ""
    )

    private class LoopbackHttpServer(
        private val handler: (path: String, headers: Map<String, String>) -> StubResponse
    ) : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        private val executor = Executors.newCachedThreadPool()
        val port: Int = socket.localPort

        init {
            executor.submit {
                while (!socket.isClosed) {
                    val conn = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.submit {
                        conn.use { clientSocket ->
                            val reader = BufferedReader(InputStreamReader(clientSocket.getInputStream(), Charsets.ISO_8859_1))
                            val requestLine = reader.readLine() ?: return@use
                            val path = requestLine.split(" ").getOrNull(1).orEmpty()
                            val headers = linkedMapOf<String, String>()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                val idx = line.indexOf(':')
                                if (idx > 0) {
                                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                                }
                            }
                            val resp = handler(path, headers)
                            val bodyBytes = resp.body.toByteArray(Charsets.UTF_8)
                            val statusText = when (resp.code) {
                                302 -> "Found"
                                else -> "OK"
                            }
                            val rawHeader = buildString {
                                append("HTTP/1.1 ${resp.code} $statusText\r\n")
                                append("Connection: close\r\n")
                                if (resp.location != null) {
                                    append("Location: ${resp.location}\r\n")
                                }
                                append("Content-Length: ${bodyBytes.size}\r\n")
                                append("\r\n")
                            }.toByteArray(Charsets.ISO_8859_1)
                            clientSocket.getOutputStream().apply {
                                write(rawHeader)
                                if (bodyBytes.isNotEmpty()) write(bodyBytes)
                                flush()
                            }
                        }
                    }
                }
            }
        }

        override fun close() {
            runCatching { socket.close() }
            executor.shutdownNow()
        }
    }

    @Test
    fun trustedOriginAcceptsOnlyStrictHttpsBbsOriginAndRejectsSubdomainsAndLookalikes() {
        assertTrue(ForumImageSessionPolicy.isTrustedForumOrigin("https://bbs.yamibo.com/data/attachment/album/a.jpg.thumb.jpg"))
        assertTrue(ForumImageSessionPolicy.isTrustedForumOrigin("https://bbs.yamibo.com:443/data/attachment/forum/b.jpg"))

        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("http://bbs.yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://m.yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://www.yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://sub.yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://evil.bbs.yamibo.com/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://bbs.yamibo.com.evil.example/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://evil-bbs.yamibo.com/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://bbs.yamibo.com:8443/data/attachment/album/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://bbs.yamibo.com@evil.example/a.jpg"))
        assertFalse(ForumImageSessionPolicy.isTrustedForumOrigin("https://cdn.example.org/pic.jpg"))
    }

    @Test
    fun changedSessionGetsANewCacheScopeBeforeProfileChanges() {
        val first = ForumImageSessionPolicy.accountCacheScope(uid = "1001", sessionGeneration = 1L, cookie = fakeAuthA)
        val next = ForumImageSessionPolicy.accountCacheScope(uid = "1001", sessionGeneration = 1L, cookie = fakeAuthB)
        assertNotEquals(first, next)
        assertFalse(next.contains("mockB"))
    }

    @Test
    fun requestPolicyAndCacheIsolationHandleThumbOriginalFallbackPublicAndAccounts() {
        val scopeA = ForumImageSessionPolicy.accountCacheScope(uid = "1001", sessionGeneration = 1L, cookie = fakeAuthA)
        val scopeB = ForumImageSessionPolicy.accountCacheScope(uid = "1002", sessionGeneration = 1L, cookie = fakeAuthB)
        val scopeA2 = ForumImageSessionPolicy.accountCacheScope(uid = "1001", sessionGeneration = 2L, cookie = fakeAuthA)
        val guestScope = ForumImageSessionPolicy.accountCacheScope(uid = "", sessionGeneration = 1L, cookie = "")

        assertFalse(scopeA.contains("mockA"))
        assertFalse(scopeB.contains("mockB"))
        assertNotEquals(scopeA, scopeB)
        assertNotEquals(scopeA, scopeA2)
        assertNotEquals(scopeA, guestScope)

        val thumbUrl = "https://bbs.yamibo.com/data/attachment/album/photo.jpg.thumb.jpg"
        val origUrl = "https://bbs.yamibo.com/data/attachment/album/photo.jpg"
        val forumAttachmentUrl = "https://bbs.yamibo.com/data/attachment/forum/202612/17/demo.jpg"
        val extFallbackUrl = "https://cdn.example.org/photo.jpg"
        val subFallbackUrl = "https://m.yamibo.com/data/attachment/album/photo.jpg"
        val publicAvatar = "https://bbs.yamibo.com/uc_server/avatar.php?uid=1001&size=small"
        val publicAvatarRedirectTarget = "https://bbs.yamibo.com/uc_server/data/avatar/000/00/10/01_avatar_small.jpg"
        val publicNoAvatar = "https://bbs.yamibo.com/uc_server/images/noavatar_small.gif"
        val publicSmiley = "https://bbs.yamibo.com/static/image/smiley/comcom/1.gif"

        val thumbDecisionA = ForumImageSessionPolicy.resolveImageRequestPolicy(thumbUrl, fakeAuthA, scopeA)
        val thumbDecisionB = ForumImageSessionPolicy.resolveImageRequestPolicy(thumbUrl, fakeAuthB, scopeB)
        val origDecisionA = ForumImageSessionPolicy.resolveImageRequestPolicy(origUrl, fakeAuthA, scopeA)
        val forumDecisionA = ForumImageSessionPolicy.resolveImageRequestPolicy(forumAttachmentUrl, fakeAuthA, scopeA)
        val forumDecisionB = ForumImageSessionPolicy.resolveImageRequestPolicy(forumAttachmentUrl, fakeAuthB, scopeB)
        assertTrue(thumbDecisionA.attachCookie)
        assertTrue(thumbDecisionA.attachForumReferer)
        assertTrue(origDecisionA.attachCookie)
        assertTrue(forumDecisionA.attachCookie)
        assertNotEquals(thumbDecisionA.scopedCacheKey, thumbDecisionB.scopedCacheKey)
        assertNotEquals(forumDecisionA.scopedCacheKey, forumDecisionB.scopedCacheKey)

        // 站外或子域即使出现在 fallback 中也绝不带会话与论坛 Referer，也不写跨账号受保护键
        for (untrusted in listOf(extFallbackUrl, subFallbackUrl)) {
            val d = ForumImageSessionPolicy.resolveImageRequestPolicy(untrusted, fakeAuthA, scopeA)
            assertFalse(d.attachCookie)
            assertFalse(d.attachForumReferer)
            assertNull(d.scopedCacheKey)
        }

        // 公开静态图（含头像 302 跳转后的真实静态图和默认头像）不带 Cookie 且可共用缓存
        for (pub in listOf(publicAvatar, publicAvatarRedirectTarget, publicNoAvatar, publicSmiley)) {
            val d = ForumImageSessionPolicy.resolveImageRequestPolicy(pub, fakeAuthA, scopeA)
            assertFalse(d.attachCookie)
            assertTrue(d.attachForumReferer)
            assertNull(d.scopedCacheKey)
        }
    }

    @Test
    fun okHttpGuardsStripSessionAcrossRedirectHopsAndUntrustedInterceptors() {
        val trustedSeenCookies = java.util.Collections.synchronizedList(mutableListOf<String?>())
        val externalSeenCookies = java.util.Collections.synchronizedList(mutableListOf<String?>())
        val externalSeenReferers = java.util.Collections.synchronizedList(mutableListOf<String?>())

        var trustedPort = 0
        var externalPort = 0
        val trustedServer = LoopbackHttpServer { path, headers ->
            trustedSeenCookies += headers["cookie"]
            when (path) {
                "/data/attachment/album/ok.jpg" -> StubResponse(200, body = "ok")
                "/static/image/smiley/s.gif" -> StubResponse(200, body = "smiley")
                "/data/attachment/album/bounce-ext" -> StubResponse(302, location = "http://127.0.0.1:$externalPort/cdn/pic.jpg")
                "/data/attachment/album/bounce-same" -> StubResponse(302, location = "http://127.0.0.1:$trustedPort/data/attachment/album/ok.jpg")
                "/data/attachment/album/bounce-ext-back" -> StubResponse(302, location = "http://127.0.0.1:$externalPort/cdn/back")
                else -> StubResponse(200, body = "other")
            }
        }
        val externalServer = LoopbackHttpServer { path, headers ->
            externalSeenCookies += headers["cookie"]
            externalSeenReferers += headers["referer"]
            when (path) {
                "/cdn/back" -> StubResponse(302, location = "http://127.0.0.1:$trustedPort/data/attachment/album/ok.jpg")
                else -> StubResponse(200, body = "ext")
            }
        }
        trustedPort = trustedServer.port
        externalPort = externalServer.port

        try {
            val isTrustedLoopback: (okhttp3.HttpUrl) -> Boolean = { it.port == trustedPort }
            val isPublicLoopback: (okhttp3.HttpUrl) -> Boolean = {
                it.port == trustedPort && it.encodedPath.contains("/static/image/smiley/")
            }

            // 模拟共享拦截器（如误放宽域名的网关/WAF 拦截器）对所有请求尝试附带/合并 Cookie 与论坛 Referer，
            // 验证外层 App/Network 末尾守护会在不损伤正常同源鉴权的同时彻底剥离站外与公开请求上的会话。
            val rogueSharedAppInjector = Interceptor { chain ->
                val existing = chain.request().header("Cookie")
                val combined = listOfNotNull(existing, "rogue_leak=1").joinToString("; ")
                val req = chain.request().newBuilder()
                    .header("Cookie", combined)
                    .header("Referer", ForumImageSessionPolicy.FORUM_ORIGIN)
                    .build()
                chain.proceed(req)
            }
            val rogueSharedNetworkInjector = Interceptor { chain ->
                val existing = chain.request().header("Cookie")
                val combined = listOfNotNull(existing, "rogue_network_leak=1").joinToString("; ")
                val req = chain.request().newBuilder()
                    .header("Cookie", combined)
                    .build()
                chain.proceed(req)
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(rogueSharedAppInjector)
                .addInterceptor(ForumImageSessionAppInterceptor(isTrustedLoopback, isPublicLoopback))
                .addNetworkInterceptor(rogueSharedNetworkInjector)
                .addNetworkInterceptor(ForumImageRedirectSessionGuardInterceptor(isTrustedLoopback, isPublicLoopback))
                .build()

            // 1. 合法同源受保护图直连：携带用户会话
            trustedSeenCookies.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$trustedPort/data/attachment/album/ok.jpg")
                    .header("Cookie", fakeAuthA)
                    .header("Referer", ForumImageSessionPolicy.FORUM_ORIGIN)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(1, trustedSeenCookies.size)
            assertTrue(trustedSeenCookies.single().orEmpty().contains("mockA"))

            // 2. 公开静态图直连：不发 Cookie
            trustedSeenCookies.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$trustedPort/static/image/smiley/s.gif")
                    .header("Cookie", fakeAuthA)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(listOf<String?>(null), trustedSeenCookies)

            // 3. 站外直连：无 Cookie、无论坛 Referer
            externalSeenCookies.clear()
            externalSeenReferers.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$externalPort/cdn/pic.jpg")
                    .header("Cookie", fakeAuthA)
                    .header("Referer", ForumImageSessionPolicy.FORUM_ORIGIN)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(listOf<String?>(null), externalSeenCookies)
            assertEquals(listOf<String?>(null), externalSeenReferers)

            // 4. 受信源 302 重定向到站外：第 1 跳有 Cookie，第 2 跳站外绝无 Cookie 与论坛 Referer
            trustedSeenCookies.clear()
            externalSeenCookies.clear()
            externalSeenReferers.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$trustedPort/data/attachment/album/bounce-ext")
                    .header("Cookie", fakeAuthA)
                    .header("Referer", ForumImageSessionPolicy.FORUM_ORIGIN)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(1, trustedSeenCookies.size)
            assertTrue(trustedSeenCookies.single().orEmpty().contains("mockA"))
            assertEquals(listOf<String?>(null), externalSeenCookies)
            assertEquals(listOf<String?>(null), externalSeenReferers)

            // 5. 同源 302 重定向：两跳均保留同源 Cookie
            trustedSeenCookies.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$trustedPort/data/attachment/album/bounce-same")
                    .header("Cookie", fakeAuthA)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(2, trustedSeenCookies.size)
            assertTrue(trustedSeenCookies.all { it?.contains("mockA") == true })

            // 6. 三跳重定向（受信 -> 站外 -> 回受信）：站外中间跳绝不携带 Cookie 与论坛 Referer
            trustedSeenCookies.clear()
            externalSeenCookies.clear()
            externalSeenReferers.clear()
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$trustedPort/data/attachment/album/bounce-ext-back")
                    .header("Cookie", fakeAuthA)
                    .header("Referer", ForumImageSessionPolicy.FORUM_ORIGIN)
                    .build()
            ).execute().use { assertEquals(200, it.code) }
            assertEquals(listOf<String?>(null), externalSeenCookies)
            assertEquals(listOf<String?>(null), externalSeenReferers)
            assertTrue(trustedSeenCookies.first().orEmpty().contains("mockA"))
        } finally {
            trustedServer.close()
            externalServer.close()
        }
    }

    @Test
    fun wafHandshakeAndCoilBuilderEnforceStrictOriginAndNoSharedOkHttpCache() {
        val store = WafCookieStore()
        val trustedUrl = "https://bbs.yamibo.com/data/attachment/album/a.jpg".toHttpUrl()
        store.capture(trustedUrl, listOf("abymg_id=waf-ok; Max-Age=86400; Domain=.yamibo.com; Path=/"))

        val interceptor = WafCookieHandshakeInterceptor(store)
        fun sendHeaderFor(url: String): String? {
            var seen: String? = null
            val chain = object : Interceptor.Chain {
                private val req = Request.Builder().url(url).build()
                override fun request(): Request = req
                override fun proceed(request: Request): okhttp3.Response {
                    seen = request.header("Cookie")
                    return okhttp3.Response.Builder()
                        .request(request)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                }
                override fun call() = throw UnsupportedOperationException()
                override fun connection() = null
                override fun connectTimeoutMillis() = 1000
                override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
                override fun readTimeoutMillis() = 1000
                override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
                override fun writeTimeoutMillis() = 1000
                override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
            }
            interceptor.intercept(chain)
            return seen
        }

        assertEquals("abymg_id=waf-ok", sendHeaderFor("https://bbs.yamibo.com/data/attachment/album/a.jpg"))
        assertNull(sendHeaderFor("http://bbs.yamibo.com/data/attachment/album/a.jpg"))
        assertNull(sendHeaderFor("https://m.yamibo.com/data/attachment/album/a.jpg"))
        assertNull(sendHeaderFor("https://bbs.yamibo.com.evil.example/a.jpg"))

        val baseWithCache = OkHttpClient.Builder()
            .cache(okhttp3.Cache(java.io.File(System.getProperty("java.io.tmpdir"), "coil_guard_test_dummy"), 1024L * 1024L))
            .build()
        val configured = YamiboRetrofit.configureCoilClient(baseWithCache, maxRequestsPerHost = 10)
        assertNull(configured.cache)
        assertTrue(configured.interceptors.first() is ForumImageSessionAppInterceptor)
        assertTrue(configured.networkInterceptors.last() is ForumImageRedirectSessionGuardInterceptor)
    }

    @Test
    fun fallbackStaticAvatarUrlUsesSameTrustedUidAndOnlyFallsBackFromSmall() {
        assertEquals(
            "https://bbs.yamibo.com/uc_server/data/avatar/000/50/99/57_avatar_middle.jpg",
            ForumImageSessionPolicy.fallbackStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=509957&size=small")
        )
        assertNull(ForumImageSessionPolicy.fallbackStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=509957&size=middle"))
        assertNull(ForumImageSessionPolicy.fallbackStaticAvatarUrl("https://example.org/uc_server/avatar.php?uid=509957&size=small"))
    }

    @Test
    fun directStaticAvatarUrlMapsTrustedNumericAvatarPhpAndRejectsOthers() {
        assertEquals(
            "https://bbs.yamibo.com/uc_server/data/avatar/000/66/53/62_avatar_small.jpg",
            ForumImageSessionPolicy.directStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=665362&size=small")
        )
        assertEquals(
            "https://bbs.yamibo.com/uc_server/data/avatar/000/00/00/07_avatar_middle.jpg",
            ForumImageSessionPolicy.directStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=7")
        )
        assertEquals(
            "https://bbs.yamibo.com/uc_server/data/avatar/001/23/45/67_avatar_big.jpg",
            ForumImageSessionPolicy.directStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=1234567&size=big")
        )
        assertNull(ForumImageSessionPolicy.directStaticAvatarUrl("http://bbs.yamibo.com/uc_server/avatar.php?uid=7&size=small"))
        assertNull(ForumImageSessionPolicy.directStaticAvatarUrl("https://m.yamibo.com/uc_server/avatar.php?uid=7&size=small"))
        assertNull(ForumImageSessionPolicy.directStaticAvatarUrl("https://bbs.yamibo.com/uc_server/avatar.php?uid=abc&size=small"))
        assertNull(ForumImageSessionPolicy.directStaticAvatarUrl("https://bbs.yamibo.com/data/attachment/album/a.jpg"))
    }
}
