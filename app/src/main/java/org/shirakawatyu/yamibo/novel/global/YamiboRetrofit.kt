package org.shirakawatyu.yamibo.novel.global

import android.os.SystemClock
import android.util.Log
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import org.shirakawatyu.yamibo.novel.YamiboApplication
import org.shirakawatyu.yamibo.novel.constant.RequestConfig
import org.shirakawatyu.yamibo.novel.parser.ProfileApiParser
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import org.shirakawatyu.yamibo.novel.util.Waf405RecoveryManager
import org.shirakawatyu.yamibo.novel.util.Waf405RecoveryPolicy
import org.shirakawatyu.yamibo.novel.util.manga.ImageCheckerUtil
import org.shirakawatyu.yamibo.novel.util.network.ForumImageRedirectSessionGuardInterceptor
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionAppInterceptor
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.util.network.TtlDnsCache
import org.shirakawatyu.yamibo.novel.util.network.WafCookieHandshakeInterceptor
import org.shirakawatyu.yamibo.novel.util.network.WafCookieStore
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class DynamicDns(private val bootstrapClient: OkHttpClient) : okhttp3.Dns {

    private val aliDns by lazy {
        DnsOverHttps.Builder().client(bootstrapClient)
            .url("https://dns.alidns.com/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                listOf(
                    InetAddress.getByName("223.5.5.5"),
                    InetAddress.getByName("223.6.6.6")
                )
            )
            .includeIPv6(false).build()
    }

    private val tencentDns by lazy {
        DnsOverHttps.Builder().client(bootstrapClient)
            .url("https://doh.pub/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                listOf(
                    InetAddress.getByName("1.12.12.12"),
                    InetAddress.getByName("120.53.53.53")
                )
            )
            .includeIPv6(false).build()
    }

    private val systemDns = Dns.SYSTEM

    private val manualDnsCache = ConcurrentHashMap<String, Dns>()

    private val raceExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "DnsRace").apply { isDaemon = true }
    }

    internal companion object {
        /** RFC 2544 Fake-IP 段 198.18.0.0/15，用于识别 Clash/Mihomo/Surge TUN 代理路由。 */
        internal fun isFakeIpAddress(address: InetAddress): Boolean {
            val raw = address.address
            return raw.size == 4 &&
                (raw[0].toInt() and 0xFF) == 198 &&
                (raw[1].toInt() and 0xFF) in 18..19
        }
    }

    private fun getBootstrapHostsForDoHUrl(url: HttpUrl): List<InetAddress> {
        val host = url.host.lowercase()
        return when {
            host.contains("alidns") || host.contains("dns.aliyun") ->
                listOf(InetAddress.getByName("223.5.5.5"), InetAddress.getByName("223.6.6.6"))

            host.contains("doh.pub") || host.contains("dnspod") ->
                listOf(InetAddress.getByName("1.12.12.12"), InetAddress.getByName("120.53.53.53"))

            host.contains("cloudflare") || host.contains("1.1.1.1") ->
                listOf(InetAddress.getByName("1.1.1.1"), InetAddress.getByName("1.0.0.1"))

            host.contains("google") || host.contains("dns.google") ->
                listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("8.8.4.4"))

            else -> listOf(InetAddress.getByName("223.5.5.5"))
        }
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val enabled = GlobalData.isDnsOptimizationEnabled.value
        if (!enabled) return systemDns.lookup(hostname)

        val mode = GlobalData.dnsOptimizationMode.value
        if (mode == "manual") {
            val url = GlobalData.customDnsUrl.value
            if (url.isBlank() || !url.startsWith("https://")) return systemDns.lookup(hostname)

            return try {
                val manualDns = manualDnsCache.getOrPut(url) {
                    DnsOverHttps.Builder().client(bootstrapClient)
                        .url(url.toHttpUrl())
                        .bootstrapDnsHosts(getBootstrapHostsForDoHUrl(url.toHttpUrl()))
                        .includeIPv6(false)
                        .build()
                }
                manualDns.lookup(hostname)
            } catch (_: Exception) {
                systemDns.lookup(hostname)
            }
        }

        val systemResult = runCatching { systemDns.lookup(hostname) }.getOrNull()
        if (systemResult != null && systemResult.any(::isFakeIpAddress)) {
            return systemResult
        }

        val ecs = ExecutorCompletionService<List<InetAddress>>(raceExecutor)
        val futures = listOf(
            ecs.submit { aliDns.lookup(hostname) },
            ecs.submit { tencentDns.lookup(hostname) }
        )
        return try {
            val deadlineNs = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500L)
            var resolved: List<InetAddress>? = null
            repeat(futures.size) {
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime())
                if (remainingMs <= 0L) return@repeat
                val future = ecs.poll(remainingMs, TimeUnit.MILLISECONDS) ?: return@repeat
                val candidate = runCatching { future.get() }.getOrNull()
                if (!candidate.isNullOrEmpty()) {
                    resolved = candidate
                    return@repeat
                }
            }
            resolved ?: systemResult ?: systemDns.lookup(hostname)
        } catch (_: Exception) {
            systemResult ?: systemDns.lookup(hostname)
        } finally {
            futures.forEach { it.cancel(true) }
        }
    }
}

/** 只看论坛接口的网络响应，忽略缓存和重定向。 */
internal fun Response.forumMessageBadge(uid: String): Boolean? = forumMessageUnreadStatus(uid)?.anyUnread

internal fun Response.forumMessageUnreadStatus(uid: String): org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus? {
    val url = request.url
    if (uid.isBlank() || uid == "0" || request.method != "GET" || code != 200 ||
        networkResponse?.code != 200 || priorResponse != null ||
        !ForumImageSessionPolicy.isTrustedForumOrigin(url) ||
        url.encodedPath != "/api/mobile/index.php" || body?.contentType()?.subtype != "json" ||
        !YamiboSession.hasAuthenticationCookie(request.header("Cookie").orEmpty())
    ) return null
    val version = url.queryParameter("version")
    when (url.queryParameter("module")) {
        "forumindex", "forumdisplay" -> if (version != "4") return null
        "viewthread" -> if (version != "4" && version != "1") return null
        else -> return null
    }
    return try {
        val limit = 4096
        val prefix = peekBody(limit.toLong()).bytes()
        if (prefix.size < limit) ProfileApiParser.parseMessageUnreadStatus(prefix.decodeToString(), uid)
        else ProfileApiParser.parseForumMessageUnreadStatus(prefix, uid)
    } catch (_: Exception) {
        // 未读字段缺失或超出预读范围不影响原请求。
        null
    }
}

class YamiboRetrofit {

    companion object {
        // 同一 URL 的 WAF 405 日志最少间隔，防止恢复循环刷爆日志文件。
        private const val WAF_LOG_INTERVAL_MS = 5_000L

        private val pcUaList = listOf(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36 Edg/121.0.0.0",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:123.0) Gecko/20100101 Firefox/123.0"
        )

        private val currentPcUa = pcUaList.random()

        private val staticResourceRegex =
            Regex("\\.(jpg|jpeg|png|webp|gif|js|css|woff2?|ttf|eot|svg|ico)(\\?.*)?\$", RegexOption.IGNORE_CASE)

        private fun acceptLanguage(): String {
            return LanguageModeUtil.acceptLanguageHeader(GlobalData.languageMode.value)
        }

        private fun isPublicStaticResource(url: HttpUrl): Boolean =
            ForumImageSessionPolicy.isPublicForumStaticImage(url)

        private fun isYamiboHost(host: String): Boolean =
            host.equals(ForumImageSessionPolicy.FORUM_TRUSTED_HOST, ignoreCase = true)

        private val lastWafLogTimes = ConcurrentHashMap<String, Long>()

        private fun logWafBlock(url: String, statusCode: Int) {
            val now = SystemClock.elapsedRealtime()
            val last = lastWafLogTimes[url] ?: 0L
            if (now - last < WAF_LOG_INTERVAL_MS) return
            lastWafLogTimes[url] = now
            AppErrorLog.record("检测到 WAF $statusCode：$url")
        }

        // keepalive 必须短于论坛服务器的空闲超时（nginx 通常 60~75 秒），
        // 否则切回 App 时会复用已被服务器掐掉的半死连接，
        // 表现为 stream was reset: PROTOCOL_ERROR / 断联需手动刷新。
        private val sharedConnectionPool = ConnectionPool(
            maxIdleConnections = 8,
            keepAliveDuration = 50,
            timeUnit = TimeUnit.SECONDS
        )

        private val sharedBootstrapClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .build()
        }

        private val sharedDns by lazy {
            TtlDnsCache(delegate = DynamicDns(sharedBootstrapClient))
        }

        // 两个 OkHttp 客户端及其 Coil 派生客户端共享同一个进程内 WAF Cookie。
        internal val sharedWafCookieStore = WafCookieStore()

        // 基础客户端
        val okHttpClient: OkHttpClient by lazy {
            createOkHttpClient(
                "http_cache_default",
                128L * 1024 * 1024,
                enableCache = true,
                enableImageChecker = false
            )
        }

        val threadOkHttpClient: OkHttpClient by lazy {
            createOkHttpClient(
                "http_cache_thread",
                0L,
                enableCache = false,
                enableImageChecker = true,
                maxRequestsPerHost = 8
            )
        }

        private val YamiboInstance: Retrofit by lazy {
            Retrofit.Builder()
                .baseUrl(RequestConfig.BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .client(okHttpClient)
                .build()
        }

        fun configureCoilClient(
            base: OkHttpClient,
            maxRequestsPerHost: Int,
            extraInterceptors: List<okhttp3.Interceptor> = emptyList()
        ): OkHttpClient {
            val builder = base.newBuilder()
                .dispatcher(okhttp3.Dispatcher().apply { this.maxRequestsPerHost = maxRequestsPerHost })
                // 头像/图片使用独立连接池，避免与论坛/空间 HTML 接口共用 HTTP/2 连接队列造成队头阻塞。
                .connectionPool(ConnectionPool(maxIdleConnections = 8, keepAliveDuration = 50, timeUnit = TimeUnit.SECONDS))
                .cache(null)
            builder.interceptors().add(0, ForumImageSessionAppInterceptor())
            extraInterceptors.forEach { builder.addInterceptor(it) }
            builder.addNetworkInterceptor(ForumImageRedirectSessionGuardInterceptor())
            return builder.build()
        }

        fun getInstance(): Retrofit {
            return YamiboInstance
        }

        private fun createOkHttpClient(
            cacheDirName: String,
            cacheSize: Long,
            enableCache: Boolean,
            enableImageChecker: Boolean,
            maxRequestsPerHost: Int = 12
        ): OkHttpClient {
            val customDispatcher = okhttp3.Dispatcher().apply {
                this.maxRequestsPerHost = maxRequestsPerHost
            }
            val builder = OkHttpClient.Builder()
                .dispatcher(customDispatcher)
                .dns(sharedDns)
                .connectionPool(sharedConnectionPool)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .pingInterval(20, TimeUnit.SECONDS)

            if (enableCache) {
                val cacheDir = File(YamiboApplication.globalCacheDir, cacheDirName)
                builder.cache(okhttp3.Cache(cacheDir, cacheSize))
            }

            // 1. 应用拦截器
            builder.addInterceptor { chain ->
                val original = chain.request()
                if (!ForumImageSessionPolicy.isTrustedForumOrigin(original.url)) {
                    val hasCookie = !original.header("Cookie").isNullOrEmpty()
                    val hasForumReferer = ForumImageSessionPolicy.isForumRefererHeader(original.header("Referer"))
                    val sanitized = if (hasCookie || hasForumReferer) {
                        original.newBuilder().apply {
                            if (hasCookie) removeHeader("Cookie")
                            if (hasForumReferer) removeHeader("Referer")
                        }.build()
                    } else {
                        original
                    }
                    return@addInterceptor chain.proceed(sanitized)
                }

                val existingUa = original.header("User-Agent")
                val isPcPseudoRequest =
                    existingUa?.contains("Windows NT") == true || existingUa?.contains("Macintosh") == true

                val finalUa = if (isPcPseudoRequest) {
                    currentPcUa
                } else {
                    YamiboApplication.systemUserAgent.ifEmpty { RequestConfig.UA }
                }

                // WAF 凭证在 405 后由 Waf405RecoveryManager 集中刷新；本拦截器只
                // 关心请求/响应头与重试，不再做静默预热。

                val requestBuilder = original.newBuilder()
                    .header("User-Agent", finalUa)
                    .header("Accept", RequestConfig.ACCEPT)
                    .header("Accept-Language", acceptLanguage())

                // 公开静态资源（头像、表情、论坛图标）无需登录 Cookie，避免并发加载时反复抢 Chromium CookieManager 锁。
                if (!isPublicStaticResource(original.url)) {
                    // 显式 Cookie（如电脑版模板）保持优先，同时补上 CookieManager 中仅运行期存在的
                    // nox_* 等 WAF Cookie；持久化快照只兜底缺失的登录/会话字段。
                    val cookie = YamiboSession.mergeCookieHeaders(
                        listOf(
                            original.header("Cookie").orEmpty(),
                            YamiboSession.cookieFor(original.url.toString())
                        )
                    )
                    requestBuilder.header("Cookie", cookie)
                } else {
                    requestBuilder.removeHeader("Cookie")
                }

                if (original.header("Referer").isNullOrBlank()) {
                    requestBuilder.header("Referer", "https://bbs.yamibo.com/")
                }

                val request = requestBuilder
                    .method(original.method, original.body)
                    .build()

                if (request.url.encodedPath != "/api/mobile/index.php") {
                    return@addInterceptor proceedWithDnsRecovery(chain, request)
                }
                val uid = GlobalData.currentUid
                val generation = GlobalData.sessionGeneration
                val requestedAt = System.nanoTime()
                proceedWithDnsRecovery(chain, request).also { response ->
                    response.forumMessageUnreadStatus(uid)?.let { unread ->
                        GlobalData.updateMessageBadge(uid, unread.positiveEvidence(), generation, requestedAt)
                    }
                }
            }
            // 2. 网络拦截器
            builder.addNetworkInterceptor { chain ->
                val request = chain.request()
                val rawResponse = chain.proceed(request)
                val urlStr = request.url.toString()

                val checkedResponse = if (enableImageChecker) {
                    try {
                        ImageCheckerUtil.interceptAndCheckImageStream(rawResponse, urlStr)
                    } catch (e: Exception) {
                        throw IOException("Blocked by ImageChecker: ${e.message}", e)
                    }
                } else {
                    rawResponse
                }

                val isForumImage = urlStr.contains("attachment/forum", ignoreCase = true)

                if (checkedResponse.isSuccessful) {
                    val isStaticResource = urlStr.contains(staticResourceRegex)
                    val isPublicStatic = isPublicStaticResource(request.url)

                    if (isStaticResource || isPublicStatic) {
                        val isProtectedOrAuthed =
                            ForumImageSessionPolicy.isProtectedForumImage(request.url) ||
                                !request.header("Cookie").isNullOrBlank()
                        if (isProtectedOrAuthed) {
                            return@addNetworkInterceptor checkedResponse.newBuilder()
                                .header("Cache-Control", "private, no-store")
                                .removeHeader("Pragma")
                                .removeHeader("Expires")
                                .build()
                        } else if (isForumImage) {
                            val maxAge = 60 * 60 * 24 * 7
                            return@addNetworkInterceptor checkedResponse.newBuilder()
                                .header("Cache-Control", "public, max-age=$maxAge")
                                .removeHeader("Pragma")
                                .removeHeader("Expires")
                                .build()
                        } else if (isPublicStatic) {
                            return@addNetworkInterceptor checkedResponse.newBuilder()
                                .header("Cache-Control", "public, max-age=86400")
                                .removeHeader("Pragma")
                                .removeHeader("Expires")
                                .build()
                        } else {
                            val baseMaxAge = 60 * 60 * 24 * 7
                            val maxAge = baseMaxAge + kotlin.random.Random.nextInt(-86400, 86400)
                            val swr = 60 * 60 * 24 * 1
                            return@addNetworkInterceptor checkedResponse.newBuilder()
                                .header(
                                    "Cache-Control",
                                    "public, max-age=$maxAge, stale-while-revalidate=$swr"
                                )
                                .removeHeader("Pragma")
                                .build()
                        }
                    }
                }
                checkedResponse
            }

            // 必须放在图片校验拦截器内侧：先从 302 响应保存 abymg_id，再由 OkHttp 自动跟随；
            // 下一次网络请求会在保留登录 Cookie 的同时补上该 WAF Cookie。
            builder.addNetworkInterceptor(WafCookieHandshakeInterceptor(sharedWafCookieStore))

            return builder.build()
        }

        /**
         * 瞬时故障：HTTP/2 流被服务器重置（stream was reset: PROTOCOL_ERROR 等），
         * 或连接被对端在收发途中掐断（unexpected end of stream / connection reset 等）。
         * 这类错误重试一次通常即可恢复。
         */
        private fun isTransientStreamReset(e: IOException): Boolean {
            val msg = e.message ?: return false
            return msg.contains("stream was reset", ignoreCase = true) ||
                    msg.contains("PROTOCOL_ERROR", ignoreCase = true) ||
                    msg.contains("REFUSED_STREAM", ignoreCase = true) ||
                    msg.contains("unexpected end of stream", ignoreCase = true) ||
                    msg.contains("Connection reset", ignoreCase = true) ||
                    msg.contains("connection abort", ignoreCase = true) ||
                    msg.contains("connection closed", ignoreCase = true)
        }

        /**
         * nginx/WAF 反爬限流时会直接回 444（关闭连接、无正常响应体）。
         * 这是“请求被拒/限流”的临时信号，退避后换一条新连接重试通常即可放行。
         */
        private fun isRateLimitedResponse(response: okhttp3.Response): Boolean {
            return response.code == 444
        }

        /**
         * 建连失败：DNS 解析不到、连接超时/被拒、TLS 握手失败等。这类失败往往是当前缓存的解析结果
         * （见 TtlDnsCache，30 分钟 TTL，与「DNS 优化」开关无关——开关只决定用哪个解析器，
         * 解析完的 IP 一样会被这层缓存复用半小时）指向的地址暂时不可达，仅换连接（evictAll）
         * 解决不了地址本身的问题，必须让下一次重试重新走一次 DNS 解析。
         */
        private fun isConnectFailure(e: IOException): Boolean {
            return e is java.net.UnknownHostException ||
                    e is java.net.ConnectException ||
                    e is java.net.SocketTimeoutException ||
                    e is javax.net.ssl.SSLException
        }

        private fun proceedWithDnsRecovery(
            chain: okhttp3.Interceptor.Chain,
            request: Request
        ): okhttp3.Response {
            var lastError: IOException? = null
            // GET 请求遇到瞬时流重置或建连失败最多重试 3 次（稍弱网络下 stream was reset 偶发更频繁，
            // 多给一次重试明显提升头像/表情/封面这类小图的成活率）；444 WAF 限流仍只重试 2 次，
            // 避免反复打它加剧限流。每次重试前清空空闲连接换新连接，并做递增退避。
            repeat(4) { attempt ->
                try {
                    val response = chain.proceed(request)
                    val canRetryResponse = attempt < 2 &&
                            request.method == "GET" &&
                            isRateLimitedResponse(response)
                    if (!canRetryResponse) {
                        val isSignPage = Waf405RecoveryPolicy.isSignPageUrl(request.url.toString())
                        val isChallenge = Waf405RecoveryPolicy.shouldRefreshForResponse(
                            response.code,
                            request.method,
                            isSignPage = isSignPage
                        )
                        if (isChallenge) {
                            logWafBlock(request.url.toString(), response.code)
                        }
                        val refreshed = isChallenge && Waf405RecoveryManager.refreshAndWait(
                            challengeUrl = request.url.toString(),
                            userAgent = request.header("User-Agent").orEmpty().ifBlank {
                                YamiboApplication.systemUserAgent.ifBlank { RequestConfig.UA }
                            }
                        )
                        if (!refreshed) return response

                        // 与 YamiboReaderLite 一致：挑战后直接重放一次，不做额外的探测/重试。
                        response.close()
                        sharedConnectionPool.evictAll()
                        val refreshedCookie = YamiboSession.cookieFor(request.url.toString())
                        val wafCookie = sharedWafCookieStore.cookieHeaderFor(request.url)
                        val finalCookie = if (wafCookie != null) {
                            WafCookieStore.mergeCookieHeader(refreshedCookie, wafCookie)
                        } else {
                            refreshedCookie
                        }
                        val retriedRequest = request.newBuilder()
                            .header(
                                "Cookie",
                                YamiboSession.cookieForRequestUserAgent(
                                    finalCookie,
                                    request.header("User-Agent").orEmpty()
                                )
                            )
                            .build()
                        val replay = try {
                            chain.proceed(retriedRequest)
                        } catch (error: IOException) {
                            Waf405RecoveryManager.recordReplayResult(succeeded = false)
                            throw error
                        }
                        Waf405RecoveryManager.recordReplayResult(replay.isSuccessful, replay.code)
                        return replay
                    }
                    // 444 没有可用响应体，丢弃后退避换连接重试。
                    response.close()
                    sharedConnectionPool.evictAll()
                    backoff(attempt)
                } catch (e: IOException) {
                    // 页面主动取消不代表连接异常，保留其他请求正在复用的 DNS 和连接池。
                    if (chain.call().isCanceled()) throw e
                    lastError = e
                    val isConnectIssue = isConnectFailure(e)
                    val canRetry = attempt < 3 &&
                            request.method == "GET" &&
                            (isTransientStreamReset(e) || isConnectIssue)
                    if (!canRetry) {
                        request.url.host.takeIf { it.contains("yamibo.com") }
                            ?.let(sharedDns::invalidate)
                        throw e
                    }
                    // 建连失败提前失效缓存 IP，让下一次重试换新解析；流重置不动 DNS，只换连接即可。
                    if (isConnectIssue) {
                        request.url.host.takeIf { it.contains("yamibo.com") }
                            ?.let(sharedDns::invalidate)
                    }
                    sharedConnectionPool.evictAll()
                    backoff(attempt)
                }
            }
            throw lastError ?: IOException("request failed after retries")
        }

        /** 递增退避：第 1 次重试 ~300ms，第 2 次 ~600ms（带少量抖动，避免与并发请求同时重试）。 */
        private fun backoff(attempt: Int) {
            try {
                val base = 300L * (attempt + 1)
                Thread.sleep(base + kotlin.random.Random.nextLong(0, 150))
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        fun proxyWebViewResource(request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
            val url = request.url.toString()
            if (request.method != "GET" || url.startsWith("data:")) return null
            val isForumImage = url.contains("attachment/forum", ignoreCase = true)
            val client = if (isForumImage) threadOkHttpClient else okHttpClient

            try {
                val reqBuilder = okhttp3.Request.Builder().url(url)
                request.requestHeaders?.forEach { (key, value) -> reqBuilder.header(key, value) }

                if (
                    url.contains("yamibo.com", ignoreCase = true) &&
                    request.requestHeaders?.keys?.none {
                        it.equals("Referer", ignoreCase = true)
                    } != false
                ) {
                    reqBuilder.header("Referer", "https://bbs.yamibo.com/")
                }

                val response = client.newCall(reqBuilder.build()).execute()
                if (response.isSuccessful) {
                    val contentType = response.header("Content-Type", "") ?: ""
                    val mimeType =
                        contentType.substringBefore(";").trim().takeIf { it.isNotEmpty() }
                            ?: "application/octet-stream"
                    val encoding = if (contentType.contains("charset=")) {
                        contentType.substringAfter("charset=").replace("\"", "").trim()
                    } else null

                    val inputStream = response.body?.byteStream()
                    if (inputStream != null) {
                        val webResourceResponse =
                            android.webkit.WebResourceResponse(mimeType, encoding, inputStream)
                        webResourceResponse.setStatusCodeAndReasonPhrase(
                            response.code,
                            response.message.ifBlank { "OK" })
                        val responseHeaders = mutableMapOf<String, String>()
                        response.headers.forEach { (name, value) ->
                            responseHeaders[name] = value
                        }
                        webResourceResponse.responseHeaders = responseHeaders
                        return webResourceResponse
                    }
                }
            } catch (e: IOException) {
                request.url.host?.let { sharedDns.invalidate(it) }
                return null
            } catch (_: Exception) {
                return null
            }
            return null
        }

        @OptIn(ExperimentalCoilApi::class)
        fun isImageCachedInCoilDisk(cacheKey: String): Boolean {
            return try {
                val diskCache = YamiboApplication.application.imageLoader.diskCache ?: return false
                diskCache.openSnapshot(cacheKey)?.use {
                    true
                } ?: false
            } catch (_: Exception) {
                false
            }
        }

        fun getPcUserAgent(): String = pcUaList.random()
    }
}
