package org.shirakawatyu.yamibo.novel.util.network

import coil.intercept.Interceptor as CoilInterceptor
import coil.map.Mapper as CoilMapper
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.Options
import java.security.MessageDigest
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.YamiboSession

internal data class ImageRequestPolicyDecision(
    val attachForumReferer: Boolean,
    val attachCookie: Boolean,
    val scopedCacheKey: String?
)

/**
 * 论坛图片与 Coil 下载链路的会话隔离及防跨账号缓存策略：
 * 1. 仅明确受信的 HTTPS 论坛源（`https://bbs.yamibo.com` 默认 443 端口、无 userinfo）才允许携带论坛会话与 Referer。
 * 2. 公开静态资源（头像/表情/common 图标）不携带会话 Cookie，可共用缓存；其余受信论坛受保护图片必须携带会话且按账号隔离缓存。
 * 3. 在 OkHttp 应用层与网络层末端同时守护重定向链每一跳，避免共享拦截器或 30x 跳转把凭证泄露到站外或子域/相似域。
 */
object ForumImageSessionPolicy {
    const val FORUM_TRUSTED_HOST = "bbs.yamibo.com"
    const val FORUM_ORIGIN = "https://bbs.yamibo.com/"

    internal fun isTrustedForumOrigin(url: HttpUrl): Boolean =
        url.isHttps &&
            url.host.equals(FORUM_TRUSTED_HOST, ignoreCase = true) &&
            url.port == 443 &&
            url.username.isEmpty() &&
            url.password.isEmpty()

    internal fun isTrustedForumOrigin(url: String?): Boolean {
        val cleaned = url?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        return cleaned.toHttpUrlOrNull()?.let(::isTrustedForumOrigin) == true
    }

    internal fun isForumAvatarUrl(url: HttpUrl): Boolean =
        isTrustedForumOrigin(url) && url.encodedPath.let { path ->
            path.equals("/uc_server/avatar.php", ignoreCase = true) ||
                path.startsWith("/uc_server/data/avatar/", ignoreCase = true) ||
                path.startsWith("/uc_server/images/noavatar", ignoreCase = true)
        }

    internal fun isForumAvatarUrl(url: String?): Boolean =
        url?.toHttpUrlOrNull()?.let(::isForumAvatarUrl) == true

    internal fun isPublicForumStaticImage(url: HttpUrl): Boolean {
        if (!isTrustedForumOrigin(url)) return false
        val path = url.encodedPath
        return path.contains("/uc_server/avatar.php", ignoreCase = true) ||
            path.contains("/uc_server/data/avatar/", ignoreCase = true) ||
            path.contains("/uc_server/images/noavatar", ignoreCase = true) ||
            path.contains("/static/image/smiley/", ignoreCase = true) ||
            path.contains("/static/image/common/", ignoreCase = true)
    }

    internal fun isPublicForumStaticImage(url: String?): Boolean {
        val cleaned = url?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        return cleaned.toHttpUrlOrNull()?.let(::isPublicForumStaticImage) == true
    }

    internal fun directStaticAvatarUrl(url: String?): String? {
        val cleaned = url?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val parsed = cleaned.toHttpUrlOrNull() ?: return null
        if (!isTrustedForumOrigin(parsed)) return null
        if (!parsed.encodedPath.contains("/uc_server/avatar.php", ignoreCase = true)) return null
        val uid = parsed.queryParameter("uid")?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= 9 && it.all(Char::isDigit) }
            ?: return null
        val size = parsed.queryParameter("size")?.trim()?.lowercase()
            ?.takeIf { it in setOf("small", "middle", "big") }
            ?: "middle"
        val padded = uid.padStart(9, '0')
        return "https://$FORUM_TRUSTED_HOST/uc_server/data/avatar/" +
            "${padded.substring(0, 3)}/${padded.substring(3, 5)}/${padded.substring(5, 7)}/" +
            "${padded.substring(7, 9)}_avatar_${size}.jpg"
    }

    internal fun fallbackStaticAvatarUrl(url: String?): String? {
        val primary = directStaticAvatarUrl(url) ?: return null
        val suffix = "_avatar_small.jpg"
        return primary.takeIf { it.endsWith(suffix) }
            ?.removeSuffix(suffix)
            ?.plus("_avatar_middle.jpg")
    }

    /** A missing avatar is a genuine placeholder; retry only transient network failures. */
    internal fun isRetryableAvatarFailure(error: Throwable): Boolean = when (error) {
        is coil.network.HttpException -> error.response.code.let { it == 408 || it in 500..599 }
        is java.io.IOException -> true
        else -> false
    }

    /** A refusal/rate limit is not a missing avatar. Do not try another URL automatically. */
    internal fun shouldStopImageFallback(error: Throwable): Boolean =
        (error as? coil.network.HttpException)?.response?.code?.let {
            it in 400..499 && it !in setOf(404, 408, 410)
        } ?: false

    private val avatarFailureLogTimes = mutableMapOf<String, Long>()

    /** Keep diagnostics local and bounded; never log a user id, cookie, or image link. */
    @Synchronized
    internal fun recordAvatarFailure(url: String?, error: Throwable) {
        if (!isForumAvatarUrl(url)) return
        val code = (error as? coil.network.HttpException)?.response?.code
        if (code == 404 || code == 410) return
        val reason = when {
            code != null -> "HTTP $code"
            error is java.io.IOException -> "网络异常"
            else -> "图片加载异常"
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (avatarFailureLogTimes[reason]?.let { now - it < 60_000L } == true) return
        avatarFailureLogTimes[reason] = now
        org.shirakawatyu.yamibo.novel.util.AppErrorLog.record("论坛头像获取失败：$reason")
    }

    internal fun shouldAttachForumSession(url: HttpUrl): Boolean =
        isTrustedForumOrigin(url) && !isPublicForumStaticImage(url)

    internal fun shouldAttachForumSession(url: String?): Boolean {
        val cleaned = url?.trim().orEmpty()
        if (cleaned.isEmpty()) return false
        return cleaned.toHttpUrlOrNull()?.let(::shouldAttachForumSession) == true
    }

    internal fun isProtectedForumImage(url: HttpUrl): Boolean = shouldAttachForumSession(url)

    internal fun isProtectedForumImage(url: String?): Boolean = shouldAttachForumSession(url)

    /**
     * 基于账号 UID、登录代数与认证 Cookie 摘要生成隔离作用域，不在缓存键或日志中暴露明文凭证。
     */
    internal fun accountCacheScope(
        uid: String = GlobalData.currentUid,
        sessionGeneration: Long = GlobalData.sessionGeneration,
        cookie: String = GlobalData.currentCookie
    ): String {
        val cleanUid = uid.trim()
        val authToken = YamiboSession.authenticationCookieValue(cookie)
        val digestSource = authToken ?: cookie.trim().takeIf(String::isNotEmpty)
        val digest = if (digestSource != null) sha256HexPrefix(digestSource) else "none"
        return if (cleanUid.isNotEmpty() || digest != "none") {
            "acct:$sessionGeneration:${cleanUid.ifBlank { "uid" }}:$digest"
        } else {
            "guest:$sessionGeneration"
        }
    }

    internal fun protectedCacheKey(url: String, accountScope: String): String? {
        val trimmedUrl = url.trim()
        if (!isProtectedForumImage(trimmedUrl)) return null
        return "$accountScope|$trimmedUrl"
    }

    internal fun resolveImageRequestPolicy(
        url: String,
        cookie: String,
        accountScope: String
    ): ImageRequestPolicyDecision {
        val trimmedUrl = url.trim()
        val parsed = trimmedUrl.toHttpUrlOrNull() ?: return ImageRequestPolicyDecision(
            attachForumReferer = false,
            attachCookie = false,
            scopedCacheKey = null
        )
        val trusted = isTrustedForumOrigin(parsed)
        val allowSession = trusted && !isPublicForumStaticImage(parsed)
        return ImageRequestPolicyDecision(
            attachForumReferer = trusted,
            attachCookie = allowSession && cookie.isNotBlank(),
            scopedCacheKey = if (allowSession) "$accountScope|$trimmedUrl" else null
        )
    }

    internal fun applyImageRequestPolicy(
        builder: ImageRequest.Builder,
        url: String,
        cookie: String,
        accountScope: String,
        forceNetworkRefresh: Boolean = false
    ): ImageRequest.Builder {
        val decision = resolveImageRequestPolicy(url, cookie, accountScope)
        if (decision.attachForumReferer) {
            builder.addHeader("Referer", FORUM_ORIGIN)
        }
        if (decision.attachCookie) {
            builder.addHeader("Cookie", cookie)
        }
        decision.scopedCacheKey?.let { scopedKey ->
            builder.memoryCacheKey(MemoryCache.Key(scopedKey))
            builder.diskCacheKey(scopedKey)
        }
        if (forceNetworkRefresh) {
            builder.memoryCachePolicy(CachePolicy.WRITE_ONLY)
            builder.diskCachePolicy(CachePolicy.WRITE_ONLY)
        }
        return builder
    }

    internal fun isForumRefererHeader(referer: String?): Boolean {
        val host = referer?.trim()?.toHttpUrlOrNull()?.host?.lowercase() ?: return false
        return host == "yamibo.com" || host.endsWith(".yamibo.com")
    }

    private fun sha256HexPrefix(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                val hex = (bytes[i].toInt() and 0xFF).toString(16)
                if (hex.length == 1) append('0')
                append(hex)
            }
        }
    }
}

/**
 * Coil 请求应用层防护：非受信源或公开静态图片剥离 Cookie，且不向站外透传论坛 Referer。
 */
internal class ForumImageSessionAppInterceptor(
    private val isTrustedOrigin: (HttpUrl) -> Boolean = ForumImageSessionPolicy::isTrustedForumOrigin,
    private val isPublicStatic: (HttpUrl) -> Boolean = ForumImageSessionPolicy::isPublicForumStaticImage
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        val trusted = isTrustedOrigin(url)
        val allowSession = trusted && !isPublicStatic(url)
        if (allowSession) {
            return chain.proceed(request)
        }
        val hasCookie = !request.header("Cookie").isNullOrEmpty()
        val shouldStripReferer = !trusted && ForumImageSessionPolicy.isForumRefererHeader(request.header("Referer"))
        if (!hasCookie && !shouldStripReferer) {
            return chain.proceed(request)
        }
        val cleaned = request.newBuilder().apply {
            if (hasCookie) removeHeader("Cookie")
            if (shouldStripReferer) removeHeader("Referer")
        }.build()
        return chain.proceed(cleaned)
    }
}

/**
 * Coil 请求网络层末端防护：位于 OkHttp RetryAndFollowUpInterceptor 与共享拦截器之后，
 * 在重定向链每一跳发往网络前再次校验目标源，防止 30x 跳转到非受信源或公开静态资源时泄漏论坛凭证。
 */
internal class ForumImageRedirectSessionGuardInterceptor(
    private val isTrustedOrigin: (HttpUrl) -> Boolean = ForumImageSessionPolicy::isTrustedForumOrigin,
    private val isPublicStatic: (HttpUrl) -> Boolean = ForumImageSessionPolicy::isPublicForumStaticImage
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        val trusted = isTrustedOrigin(url)
        val allowSession = trusted && !isPublicStatic(url)
        if (allowSession) {
            return chain.proceed(request)
        }
        val hasCookie = !request.header("Cookie").isNullOrEmpty()
        val shouldStripReferer = !trusted && ForumImageSessionPolicy.isForumRefererHeader(request.header("Referer"))
        if (!hasCookie && !shouldStripReferer) {
            return chain.proceed(request)
        }
        val cleaned = request.newBuilder().apply {
            if (hasCookie) removeHeader("Cookie")
            if (shouldStripReferer) removeHeader("Referer")
        }.build()
        return chain.proceed(cleaned)
    }
}

/**
 * Coil 级兜底隔离：确保应用内任何受保护论坛图片请求的记忆体/磁盘缓存键均按当前账号隔离，
 * 并清理意外附带在非受信或公开请求上的会话头。
 */
internal class ForumProtectedImageCacheScopeInterceptor(
    private val accountScopeProvider: () -> String = { ForumImageSessionPolicy.accountCacheScope() }
) : CoilInterceptor {
    override suspend fun intercept(chain: CoilInterceptor.Chain): ImageResult {
        val request = chain.request
        val url = when (val data = request.data) {
            is HttpUrl -> data.toString()
            is String -> data.trim()
            else -> null
        } ?: return chain.proceed(request)

        val parsed = url.toHttpUrlOrNull() ?: return chain.proceed(request)
        val trusted = ForumImageSessionPolicy.isTrustedForumOrigin(parsed)
        val isProtected = trusted && !ForumImageSessionPolicy.isPublicForumStaticImage(parsed)

        var builder: ImageRequest.Builder? = null
        fun ensureBuilder(): ImageRequest.Builder = builder ?: request.newBuilder().also { builder = it }

        if (!isProtected && request.headers["Cookie"] != null) {
            ensureBuilder().removeHeader("Cookie")
        }
        if (!trusted && ForumImageSessionPolicy.isForumRefererHeader(request.headers["Referer"])) {
            ensureBuilder().removeHeader("Referer")
        }
        if (isProtected) {
            val scope = accountScopeProvider()
            val expectedPrefix = "$scope|"
            val scopedKey = ForumImageSessionPolicy.protectedCacheKey(url, scope)
            if (scopedKey != null) {
                if (request.memoryCacheKey?.key?.startsWith(expectedPrefix) != true) {
                    ensureBuilder().memoryCacheKey(MemoryCache.Key(scopedKey))
                }
                if (request.diskCacheKey?.startsWith(expectedPrefix) != true) {
                    ensureBuilder().diskCacheKey(scopedKey)
                }
            }
        }
        return chain.proceed(builder?.build() ?: request)
    }
}

/**
 * 把动态 `uc_server/avatar.php?uid=...` 映射为 nginx 静态头像 `.jpg`，绕过 PHP-FPM 与 302 排队。
 */
internal class ForumAvatarStaticUrlMapper : CoilMapper<String, String> {
    override fun map(data: String, options: Options): String? =
        ForumImageSessionPolicy.directStaticAvatarUrl(data)
}
