package org.shirakawatyu.yamibo.novel.repository

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.FormElement
import org.shirakawatyu.yamibo.novel.bean.space.ReplyCursor
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListPage
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.bean.space.BlogBatchActionResult
import org.shirakawatyu.yamibo.novel.bean.space.BlogBatchOperation
import org.shirakawatyu.yamibo.novel.bean.space.BlogDetail
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageBubble
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageConversation
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.parser.SpaceDesktopParser
import org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import org.shirakawatyu.yamibo.novel.util.PrivateMessageLinks
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionRemoteClient
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionSnapshot

private const val SPACE_PAGE_SIZE = 20

internal fun mergeUserReplyItems(
    replies: List<SpaceListItem>,
    comments: List<SpaceListItem>,
    cursor: ReplyCursor = ReplyCursor(replyPage = null, commentPage = null)
): SpaceListPage {
    val sorted = (cursor.pending + replies + comments)
        .distinctBy { item ->
            val thread = item as? SpaceListItem.UserThread
            if (thread == null) item.toString()
            else "${thread.entryType}:${thread.postId}:${thread.url}:${thread.replyExcerpt}"
        }
        .sortedByDescending { item ->
            val time = (item as? SpaceListItem.UserThread)?.time.orEmpty()
            Regex("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})\\s+(\\d{1,2}):(\\d{2})")
                .find(time)
                ?.groupValues
                ?.drop(1)
                ?.mapNotNull(String::toLongOrNull)
                ?.fold(0L) { value, part -> value * 100L + part }
                ?: Long.MIN_VALUE
        }
    val remaining = sorted.drop(SPACE_PAGE_SIZE)
    return SpaceListPage(
        items = sorted.take(SPACE_PAGE_SIZE),
        replyCursor = cursor.copy(pending = remaining).takeIf {
            remaining.isNotEmpty() || it.replyPage != null || it.commentPage != null
        }
    )
}

class SpaceListPageCache internal constructor(
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    internal constructor() : this(System::currentTimeMillis)
    private data class Entry(
        val kind: SpacePageKind,
        val page: SpaceListPage,
        val fetchedAtMillis: Long
    )

    private val entries = LinkedHashMap<String, Entry>()

    private fun keyOf(accountKey: String, request: SpaceListRequest, page: Int): String =
        "$accountKey|${request.kind}:${request.uid}:${request.view}:${request.type}:" +
            "${request.categoryId}:${request.fuid}:${request.doId}:$page"

    @Synchronized
    fun get(accountKey: String, request: SpaceListRequest, page: Int): SpaceListPage? {
        val key = keyOf(accountKey, request, page)
        val entry = entries[key] ?: return null
        if (nowMillis() - entry.fetchedAtMillis > CACHE_TTL_MILLIS) {
            entries.remove(key)
            return null
        }
        return entry.page
    }

    @Synchronized
    fun put(accountKey: String, request: SpaceListRequest, page: Int, value: SpaceListPage) {
        val key = keyOf(accountKey, request, page)
        entries.remove(key)
        entries[key] = Entry(request.kind, value, nowMillis())
        while (entries.size > MAX_ENTRIES) {
            val eldest = entries.entries.firstOrNull()?.key ?: break
            entries.remove(eldest)
        }
    }

    @Synchronized
    fun invalidateKind(kind: SpacePageKind) {
        entries.entries.removeAll { it.value.kind == kind }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        val shared = SpaceListPageCache()
        private const val CACHE_TTL_MILLIS = 120_000L
        private const val MAX_ENTRIES = 24
    }
}

class SpaceRepository(
    private val api: SpaceApi = YamiboRetrofit.getInstance().create(SpaceApi::class.java),
    private val listCache: SpaceListPageCache = SpaceListPageCache.shared,
    private val accountKeyProvider: () -> String = { ForumImageSessionPolicy.accountCacheScope() },
    private val rawHttpClientProvider: () -> OkHttpClient = { YamiboRetrofit.okHttpClient },
    private val desktopCookieProvider: (String) -> String = { url ->
        YamiboSession.desktopCookie(YamiboSession.cookieFor(url))
    },
    private val setCookieRecorder: (String, List<String>) -> Unit = { url, headers ->
        YamiboSession.storeSetCookies(url, headers, flush = false)
    },
    private val postCookieRecorder: (String, List<String>) -> Unit = { url, headers ->
        YamiboSession.storeSetCookies(url, headers, flush = true)
    }
) {
    // 部分长日志返回页头后，正文还会停顿数十秒。只放宽日志详情的读取时限。
    private val blogDetailClient by lazy {
        rawHttpClientProvider().newBuilder().readTimeout(60, TimeUnit.SECONDS).build()
    }
    private val blogCategoryCache = ConcurrentHashMap<String, String>()
    private val userThreadTimeCache = ConcurrentHashMap<String, String>()

    private companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    }

    fun getCachedList(request: SpaceListRequest, page: Int = 1): SpaceListPage? {
        val cached = listCache.get(accountKeyProvider(), request, page) ?: return null
        return if (request.kind == SpacePageKind.USER_THREAD) {
            cached.copy(items = applyCachedUserThreadTimes(cached.items))
        } else cached
    }

    fun invalidateListCache(kind: SpacePageKind) {
        listCache.invalidateKind(kind)
    }

    suspend fun getList(
        request: SpaceListRequest,
        page: Int,
        forceRefresh: Boolean = false
    ): SpaceListPage {
        val accountKey = accountKeyProvider()
        if (!forceRefresh) {
            listCache.get(accountKey, request, page)?.let { cached ->
                return if (request.kind == SpacePageKind.USER_THREAD) {
                    cached.copy(items = applyCachedUserThreadTimes(cached.items))
                } else cached
            }
        }
        val html = when (request.kind) {
            SpacePageKind.PRIVATE_MESSAGE -> api.getSpacePage(
                doParam = "pm",
                page = page,
                perPage = SPACE_PAGE_SIZE,
                cacheControl = "no-cache".takeIf { forceRefresh }
            ).string()
            SpacePageKind.NOTICE -> api.getSpacePage(
                doParam = "notice",
                page = page,
                perPage = SPACE_PAGE_SIZE,
                cacheControl = "no-cache".takeIf { forceRefresh }
            ).string()
            SpacePageKind.FRIEND -> api.getSpacePage(
                doParam = "friend",
                view = request.view.ifBlank { null },
                type = request.type.ifBlank { null },
                page = page,
                perPage = SPACE_PAGE_SIZE
            ).string()
            SpacePageKind.DOING -> api.getSpacePage(
                uid = request.uid.ifBlank { null },
                doParam = "doing",
                doId = request.doId.ifBlank { null },
                view = if (request.doId.isNotBlank()) request.view.ifBlank { null } else request.view,
                page = page,
                perPage = SPACE_PAGE_SIZE
            ).string()
            SpacePageKind.BLOG -> api.getSpacePage(
                uid = request.uid.ifBlank { null },
                doParam = "blog",
                view = request.view,
                classId = request.categoryId.ifBlank { null },
                friendUid = request.fuid.ifBlank { null },
                page = page,
                perPage = SPACE_PAGE_SIZE,
                cacheControl = "no-cache".takeIf { forceRefresh }
            ).string()
            SpacePageKind.USER_THREAD -> api.getSpacePage(
                uid = request.uid,
                doParam = "thread",
                view = "me",
                type = request.type.ifBlank { null },
                page = page,
                perPage = SPACE_PAGE_SIZE
            ).string()
        }
        val parsed = withContext(Dispatchers.Default) {
            SpaceDesktopParser.parseListPage(request.kind, html)
        }
        val result = if (request.kind == SpacePageKind.USER_THREAD) {
            parsed.copy(items = applyCachedUserThreadTimes(parsed.items))
        } else parsed
        if (result.items.isEmpty()) {
            if (SpaceMobileParser.isLoginRequired(html)) {
                throw IllegalStateException("需要登录后才能查看此页面")
            }
            if (SpaceDesktopParser.isPrivateSpace(html)) {
                throw IllegalStateException("对方的隐私设置不允许查看这里")
            }
            AppErrorLog.record(
                "空间页解析为空 kind=${request.kind} view=${request.view} page=$page"
            )
        } else if (accountKey == accountKeyProvider()) {
            listCache.put(accountKey, request, page, result)
        }
        return result
    }

    suspend fun getRepliesWithPostComments(
        request: SpaceListRequest,
        cursor: ReplyCursor
    ): SpaceListPage = coroutineScope {
        suspend fun load(type: String, page: Int): SpaceListPage {
            val html = api.getSpacePage(
                uid = request.uid,
                doParam = "thread",
                view = "me",
                type = type,
                page = page,
                perPage = SPACE_PAGE_SIZE
            ).string()
            val result = SpaceDesktopParser.parseListPage(SpacePageKind.USER_THREAD, html)
            if (result.items.isEmpty() && SpaceMobileParser.isLoginRequired(html)) {
                throw IllegalStateException("需要登录后才能查看此页面")
            }
            return result
        }

        val pendingComments = cursor.pending.count {
            (it as? SpaceListItem.UserThread)?.entryType == "点评"
        }
        val replyTask = cursor.replyPage?.takeIf {
            cursor.pending.size - pendingComments < SPACE_PAGE_SIZE
        }?.let { page -> async { load("reply", page) } }
        val comments = cursor.commentPage?.takeIf { pendingComments < SPACE_PAGE_SIZE }?.let {
            try {
                load("postcomment", it)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (replyTask?.await()?.items.isNullOrEmpty() && cursor.pending.isEmpty()) throw e
                AppErrorLog.record("点评列表加载失败：${e.message}")
                null
            }
        }
        fun nextPage(page: Int?, result: SpaceListPage?): Int? = when {
            result == null -> page
            result.nextUrl == null -> null
            else -> page?.plus(1)
        }
        val replies = replyTask?.await()
        val replyItems = replies?.items.orEmpty()
        val enriched = enrichMissingUserThreadTimes(replyItems + comments?.items.orEmpty())
        mergeUserReplyItems(
            enriched.take(replyItems.size),
            enriched.drop(replyItems.size),
            cursor.copy(
                replyPage = nextPage(cursor.replyPage, replies),
                commentPage = nextPage(cursor.commentPage, comments)
            )
        )
    }

    suspend fun enrichMissingUserThreadTimes(
        items: List<SpaceListItem>
    ): List<SpaceListItem> = coroutineScope {
        val threads = items.filterIsInstance<SpaceListItem.UserThread>()
        val unresolvedGroups = threads
            .filter { thread ->
                thread.time.isBlank() && thread.postId.isNotBlank() &&
                    thread.url.isNotBlank() &&
                    userThreadTimeCache["${thread.postId}:${thread.replyExcerpt}"] == null
            }
            .groupBy { thread -> "${thread.tid}:${thread.postId}" }
        val semaphore = Semaphore(1)
        unresolvedGroups.values.map { group ->
            async {
                val target = group.first()
                semaphore.withPermit {
                    val html = try {
                        api.getPageByUrl(
                            target.url,
                            "https://bbs.yamibo.com/home.php?mod=space&do=thread&view=me&mobile=no"
                        ).string()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppErrorLog.record("我的回复发布时间补全失败 pid=${target.postId}：${e.message}")
                        return@withPermit
                    }
                    val times = SpaceDesktopParser.parseUserThreadTargetTimes(
                        html, target.postId, group.map { it.replyExcerpt }
                    )
                    times.forEach { (excerpt, time) ->
                        if (time.isNotBlank()) userThreadTimeCache.putIfAbsent("${target.postId}:$excerpt", time)
                    }
                }
            }
        }.awaitAll()

        applyCachedUserThreadTimes(items)
    }

    private fun applyCachedUserThreadTimes(items: List<SpaceListItem>): List<SpaceListItem> =
        items.map { item ->
            val thread = item as? SpaceListItem.UserThread ?: return@map item
            if (thread.time.isNotBlank()) return@map thread
            val cacheKey = "${thread.postId}:${thread.replyExcerpt}"
            thread.copy(time = userThreadTimeCache[cacheKey].orEmpty())
        }

    suspend fun getListByUrl(request: SpaceListRequest, url: String): SpaceListPage {
        val html = api.getPageByUrl(url).string()
        val parsed = withContext(Dispatchers.Default) {
            SpaceDesktopParser.parseListPage(request.kind, html)
        }
        val result = if (request.kind == SpacePageKind.USER_THREAD) {
            parsed.copy(items = applyCachedUserThreadTimes(parsed.items))
        } else parsed
        if (result.items.isEmpty()) {
            if (SpaceMobileParser.isLoginRequired(html)) {
                throw IllegalStateException("需要登录后才能查看此页面")
            }
            if (SpaceDesktopParser.isPrivateSpace(html)) {
                throw IllegalStateException("对方的隐私设置不允许查看这里")
            }
            AppErrorLog.record("空间页解析为空 kind=${request.kind} url=$url")
        }
        return result
    }

    /** 原生发表一条个人记录，提交后重新拉取记录列表。 */
    suspend fun createDoing(
        request: SpaceListRequest,
        message: String
    ): SpaceListPage {
        require(request.kind == SpacePageKind.DOING) { "仅记录页面支持此操作" }
        val text = message.trim()
        if (text.isBlank()) throw IllegalArgumentException("请输入记录内容")

        val referer = doingReferer(request, 1)
        val formPageUrl = "https://bbs.yamibo.com/home.php?mod=space&do=doing&view=me&mobile=no"
        val html = executeDesktopGet(formPageUrl, referer)
        if (SpaceMobileParser.isLoginRequired(html)) {
            throw IllegalStateException("请先登录后再发表记录")
        }
        val form = parseForm(html, formPageUrl, "form[action*='ac=doing']")
        val fields = form.fields.toMutableMap()
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        fields["message"] = text
        fields.putIfAbsent("addsubmit", "true")
        verifyActionResponse(executeDesktopPost(form.action, fields, formPageUrl))
        listCache.invalidateKind(SpacePageKind.DOING)

        val refreshedHtml = executeDesktopGet(referer, referer)
        if (SpaceMobileParser.isLoginRequired(refreshedHtml)) {
            throw IllegalStateException("请先登录后再操作")
        }
        return SpaceDesktopParser.parseListPage(SpacePageKind.DOING, refreshedHtml)
    }

    /** 使用电脑版 doing 弹窗表单执行回复或删除，并重新加载当前页。 */
    suspend fun submitDoingAction(
        request: SpaceListRequest,
        page: Int,
        actionUrl: String,
        message: String? = null
    ): SpaceListPage {
        require(request.kind == SpacePageKind.DOING) { "仅记录页面支持此操作" }
        if (actionUrl.isBlank()) throw IllegalStateException("记录操作入口不可用，请刷新后重试")
        val text = message?.trim()
        if (message != null && text.isNullOrBlank()) throw IllegalArgumentException("请输入回复内容")

        val referer = doingReferer(request, page)
        val lowerUrl = actionUrl.lowercase()
        // Discuz 的 docomment 入口由 ajaxget 加载；不带 inajax 时可能返回整张空间页，
        // 此时直接取第一个 form 会误拿到搜索/发布记录表单。
        val actionPageUrl = desktopAjaxUrl(actionUrl)
        val formSelector = if ("op=delete" in lowerUrl) {
            "form[action*='ac=doing'][action*='op=delete']"
        } else {
            "form[action*='ac=doing'][action*='op=comment']"
        }
        val form = parseForm(
            executeDesktopGet(actionPageUrl, referer),
            actionPageUrl,
            formSelector
        )
        val fields = form.fields.toMutableMap()
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        if (text != null) fields["message"] = text

        when {
            "op=delete" in lowerUrl -> fields.putIfAbsent("deletesubmit", "true")
            "op=docomment" in lowerUrl -> fields.putIfAbsent("commentsubmit", "true")
        }
        verifyActionResponse(executeDesktopPost(desktopAjaxUrl(form.action), fields, referer))
        listCache.invalidateKind(SpacePageKind.DOING)

        // 提交后必须绕过 Retrofit/HTTP 缓存重新抓取当前电脑版页面，否则 UI 会继续显示旧评论。
        val refreshedHtml = executeDesktopGet(referer, referer)
        if (SpaceMobileParser.isLoginRequired(refreshedHtml)) {
            throw IllegalStateException("请先登录后再操作")
        }
        return SpaceDesktopParser.parseListPage(SpacePageKind.DOING, refreshedHtml)
    }

    private fun doingReferer(request: SpaceListRequest, page: Int): String = buildString {
        append("https://bbs.yamibo.com/home.php?mod=space&do=doing")
        request.uid.takeIf(String::isNotBlank)?.let { append("&uid=").append(it) }
        request.view.takeIf(String::isNotBlank)?.let { append("&view=").append(it) }
        append("&page=").append(page.coerceAtLeast(1))
        append("&perpage=").append(SPACE_PAGE_SIZE)
        append("&mobile=no")
    }

    suspend fun getBlogDetail(url: String): BlogDetail =
        getBlogDetailWithReactions(url).first

    internal suspend fun getBlogDetailWithReactions(
        url: String,
        onPreview: ((BlogDetail) -> Unit)? = null
    ): Pair<BlogDetail, BlogReactionSnapshot?> {
        val desktopUrl = desktopUrl(url)
        val html = readBlogPage(url) { response ->
            // 内嵌图片可能占据数 MB。预读不消耗原响应，完整页面仍沿用同一次请求。
            if (onPreview != null) {
                val limit = 16 * 1024L
                val head = response.peekBody(limit)
                if (head.contentLength() == limit) {
                    val prefix = head.string().trimEnd('\uFFFD')
                    if ("blog_article" in prefix && !prefix.contains("</html>", ignoreCase = true)) {
                        val preview = try {
                            SpaceDesktopParser.parseBlogDetail(prefix, desktopUrl)
                        } catch (_: IllegalStateException) {
                            null // 正文起点尚未读全，等待完整响应。
                        }
                        if (preview != null && preview.blocks.isNotEmpty()) onPreview(preview)
                    }
                }
            }
            response.body?.string().orEmpty()
        }
        if (!html.contains("blog_article") && SpaceMobileParser.isLoginRequired(html)) {
            throw IllegalStateException("请先登录后再查看日志")
        }
        return withContext(Dispatchers.Default) {
            val detail = SpaceDesktopParser.parseBlogDetail(html, desktopUrl)
            val reactions = BlogReactionRemoteClient.parseSnapshot(html, desktopUrl)
            detail to reactions
        }
    }

    suspend fun performBlogBatchAction(
        items: List<SpaceListItem.Blog>,
        operation: BlogBatchOperation
    ): BlogBatchActionResult = coroutineScope {
        val semaphore = Semaphore(1)
        val results = items.distinctBy(SpaceListItem.Blog::blogId).map { item ->
            async {
                semaphore.withPermit {
                    try {
                        when (operation) {
                            BlogBatchOperation.PIN ->
                                submitBlogManagementAction(item.stickUrl, item.url)
                            BlogBatchOperation.DELETE ->
                                submitBlogManagementAction(item.deleteUrl, item.url)
                            else -> updateBlogVisibility(
                                item = item,
                                visibilityValue = requireNotNull(operation.visibilityValue)
                            )
                        }
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppErrorLog.record(
                            "日志批量操作失败 operation=$operation blogId=${item.blogId}：${e.message}"
                        )
                        false
                    }
                }
            }
        }.awaitAll()
        val succeeded = results.count { it }
        if (succeeded > 0) {
            listCache.invalidateKind(SpacePageKind.BLOG)
        }
        BlogBatchActionResult(
            succeeded = succeeded,
            failed = results.count { !it }
        )
    }

    suspend fun favoriteBlog(actionUrl: String, referer: String) {
        if (actionUrl.isBlank()) throw IllegalStateException("收藏入口不可用，请刷新后重试")
        val actionPageUrl = desktopAjaxUrl(actionUrl)
        val form = parseForm(
            executeDesktopGet(actionPageUrl, referer),
            actionPageUrl,
            "form[action*='ac=favorite']"
        )
        val fields = form.fields.toMutableMap()
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        fields.putIfAbsent("favoritesubmit", "true")
        verifyActionResponse(
            executeDesktopPost(desktopAjaxUrl(form.action), fields, referer)
        )
        listCache.invalidateKind(SpacePageKind.BLOG)
    }

    suspend fun submitBlogManagementAction(actionUrl: String, referer: String) {
        if (actionUrl.isBlank()) throw IllegalStateException("日志操作入口不可用，请刷新后重试")
        val lowerUrl = actionUrl.lowercase()
        val actionPageUrl = desktopAjaxUrl(actionUrl)
        val selector = when {
            "op=stick" in lowerUrl -> "form[action*='ac=blog'][action*='op=stick']"
            "op=delete" in lowerUrl -> "form[action*='ac=blog'][action*='op=delete']"
            else -> "form[action*='ac=blog']"
        }
        val form = parseForm(
            executeDesktopGet(actionPageUrl, referer),
            actionPageUrl,
            selector
        )
        val fields = form.fields.toMutableMap()
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        verifyActionResponse(
            executeDesktopPost(desktopAjaxUrl(form.action), fields, referer)
        )
        listCache.invalidateKind(SpacePageKind.BLOG)
    }

    private fun updateBlogVisibility(
        item: SpaceListItem.Blog,
        visibilityValue: String
    ) {
        val editUrl = item.editUrl.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("日志编辑入口不可用，请刷新后重试")
        val pageUrl = desktopUrl(editUrl)
        val form = parseForm(
            executeDesktopGet(pageUrl, item.url),
            pageUrl,
            "form#ttHtmlEditor[action*='ac=blog']"
        )
        val fields = form.fields.toMutableMap()
        fields["friend"] = visibilityValue
        fields["blogsubmit"] = "true"
        fields.remove("makefeed")
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        verifyActionResponse(executeDesktopPost(form.action, fields, item.url))
    }

    /**
     * 好友日志列表模板不输出个人分类，只能从详情页补齐。
     * 在列表先显示后于后台调用；限制并发并缓存空结果，避免刷新或切页重复打论坛。
     */
    suspend fun getMissingBlogCategories(
        items: List<SpaceListItem.Blog>,
        onCategory: suspend (String, String) -> Unit
    ) = coroutineScope {
        val candidates = items
            .filter { it.category.isBlank() && it.blogId.isNotBlank() && it.url.isNotBlank() }
            .distinctBy { it.blogId }
        val semaphore = Semaphore(3)
        candidates.forEach { blog ->
            launch(Dispatchers.IO) {
                val cached = blogCategoryCache[blog.blogId]
                val category = cached ?: semaphore.withPermit {
                    try {
                        readBlogPage(blog.url) { response ->
                            val header = response.peekBody(16 * 1024L).string()
                            SpaceDesktopParser.parseBlogCategory(header)
                                ?: SpaceDesktopParser.parseBlogCategory(response.body?.string().orEmpty())
                                ?: throw IllegalStateException("日志内容为空")
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppErrorLog.record(
                            "好友日志分类补全失败 blogId=${blog.blogId}：${e.message}"
                        )
                        return@launch
                    }
                }.also { blogCategoryCache.putIfAbsent(blog.blogId, it) }
                if (category.isNotBlank()) onCategory(blog.blogId, category)
            }
        }
    }

    suspend fun submitBlogComment(
        pageUrl: String,
        detail: BlogDetail,
        message: String
    ): BlogDetail {
        val text = message.trim()
        if (text.isBlank()) throw IllegalArgumentException("请输入评论内容")
        val actionUrl = detail.commentFormUrl.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("评论入口不可用，请刷新日志")
        val formHash = detail.commentFormHash.ifBlank { GlobalData.currentFormHash }
            .takeIf(String::isNotBlank)
            ?: throw IllegalStateException("评论校验已失效，请刷新日志")
        val fields = linkedMapOf(
            "referer" to detail.commentReferer.ifBlank { pageUrl },
            "id" to detail.blogId,
            "idtype" to "blogid",
            "handlekey" to "qcblog_${detail.blogId}",
            "commentsubmit" to "true",
            "quickcomment" to "true",
            "message" to text,
            "formhash" to formHash
        )
        verifyActionResponse(executeDesktopPost(actionUrl, fields, pageUrl))
        return getBlogDetail(pageUrl)
    }

    suspend fun submitBlogCommentAction(
        pageUrl: String,
        actionUrl: String,
        message: String? = null
    ): BlogDetail {
        if (actionUrl.isBlank()) throw IllegalStateException("评论操作不可用")
        val actionPageUrl = desktopUrl(actionUrl)
        val formHtml = executeDesktopGet(actionPageUrl, pageUrl)
        val form = parseForm(formHtml, actionPageUrl)
        val fields = form.fields.toMutableMap()
        val formHash = fields["formhash"].orEmpty().ifBlank { GlobalData.currentFormHash }
        if (formHash.isNotBlank()) fields["formhash"] = formHash
        if (message != null) fields["message"] = message.trim()

        val lowerUrl = actionUrl.lowercase()
        when {
            "op=delete" in lowerUrl -> fields.putIfAbsent("deletesubmit", "true")
            "op=edit" in lowerUrl -> fields.putIfAbsent("editsubmit", "true")
            "op=reply" in lowerUrl -> fields.putIfAbsent("commentsubmit", "true")
        }
        verifyActionResponse(executeDesktopPost(form.action, fields, pageUrl))
        return getBlogDetail(pageUrl)
    }

    private suspend fun readBlogPage(url: String, read: (okhttp3.Response) -> String): String =
        suspendCancellableCoroutine { continuation ->
            continuation.resumeWith(runCatching {
                executeDesktopGet(
                    desktopUrl(url), url, blogDetailClient,
                    onCall = { call -> continuation.invokeOnCancellation { call.cancel() } },
                    read = read
                )
            })
        }

    private fun executeDesktopGet(
        url: String,
        referer: String,
        client: OkHttpClient = rawHttpClientProvider(),
        onCall: (Call) -> Unit = {},
        read: (okhttp3.Response) -> String = { it.body?.string().orEmpty() }
    ): String {
        val cookie = desktopCookieProvider(url)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Cookie", cookie)
            .header("Referer", referer)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .get()
            .build()
        return client.newCall(request).also(onCall).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("电脑版空间页面请求失败：HTTP ${response.code}")
            }
            postCookieRecorder(
                response.request.url.toString(),
                response.headers("Set-Cookie")
            )
            read(response)
        }
    }

    private fun executeDesktopPost(
        url: String,
        fields: Map<String, String>,
        referer: String
    ): String {
        val cookie = desktopCookieProvider(url)
        val body = FormBody.Builder().apply {
            fields.forEach { (name, value) -> add(name, value) }
        }.build()
        val request = Request.Builder()
            .url(desktopUrl(url))
            .header("User-Agent", DESKTOP_UA)
            .header("Cookie", cookie)
            .header("Referer", referer)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .post(body)
            .build()
        return rawHttpClientProvider().newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("空间操作失败：HTTP ${response.code}")
            }
            postCookieRecorder(
                response.request.url.toString(),
                response.headers("Set-Cookie")
            )
            response.body?.string().orEmpty()
        }
    }

    private fun parseForm(
        html: String,
        pageUrl: String,
        selector: String = "form"
    ): DesktopForm {
        val payloads = buildList {
            add(html)
            Regex("<!\\[CDATA\\[(.*)]]>", setOf(RegexOption.DOT_MATCHES_ALL))
                .find(html)
                ?.groupValues
                ?.getOrNull(1)
                ?.let(::add)
        }
        val form = payloads.firstNotNullOfOrNull { payload ->
            Jsoup.parse(payload, pageUrl).selectFirst(selector) as? FormElement
        } ?: throw IllegalStateException("操作表单加载失败，请刷新后重试")
        val fields = linkedMapOf<String, String>()
        form.select("input[name]").forEach { input ->
            val type = input.attr("type").lowercase()
            if (type == "file" || type == "submit") return@forEach
            if (type != "checkbox" && type != "radio" || input.hasAttr("checked")) {
                fields[input.attr("name")] = input.attr("value")
            }
        }
        form.select("textarea[name]").forEach { textarea ->
            fields[textarea.attr("name")] = textarea.wholeText()
        }
        form.select("select[name]").forEach { select ->
            val selected = select.selectFirst("option[selected]")
                ?: select.selectFirst("option")
            if (selected != null) {
                fields[select.attr("name")] = selected.attr("value")
            }
        }
        form.select("button[name], input[type=submit][name]").firstOrNull()?.let { submit ->
            fields[submit.attr("name")] = submit.attr("value")
        }
        val action = form.absUrl("action").ifBlank { pageUrl }
        return DesktopForm(desktopUrl(action), fields)
    }

    private fun verifyActionResponse(body: String) {
        val unwrapped = if ("<![CDATA[" in body) {
            body.substringAfter("<![CDATA[").substringBeforeLast("]]>")
        } else body
        Regex("""errorhandle_\w*\(\s*'((?:[^'\\]|\\.)*)'""")
            .find(unwrapped)
            ?.groupValues
            ?.getOrNull(1)
            ?.let { rawMsg ->
                val clean = Jsoup.parse(rawMsg).text().trim()
                throw IllegalStateException(clean.ifBlank { "操作失败，请稍后重试" })
            }
        if ("succeedhandle_" in unwrapped || "reload=\"1\"" in unwrapped) return
        if (SpaceMobileParser.isLoginRequired(unwrapped)) {
            throw IllegalStateException("请先登录后再操作")
        }
        val text = Jsoup.parse(unwrapped).text()
        val failure = listOf(
            "权限不足", "无权操作", "操作失败", "提交失败", "验证码错误",
            "请先登录", "尚未登录", "已收藏", "不能收藏"
        )
            .firstOrNull(text::contains)
        if (failure != null) throw IllegalStateException(failure)
    }

    private fun desktopUrl(url: String): String =
        url.toHttpUrlOrNull()
            ?.newBuilder()
            ?.setQueryParameter("mobile", "no")
            ?.build()
            ?.toString()
            ?: url

    private fun desktopAjaxUrl(url: String): String =
        url.toHttpUrlOrNull()
            ?.newBuilder()
            ?.setQueryParameter("mobile", "no")
            ?.setQueryParameter("inajax", "1")
            ?.build()
            ?.toString()
            ?: url

    private data class DesktopForm(
        val action: String,
        val fields: Map<String, String>
    )

    suspend fun getPrivateMessageConversation(url: String): PrivateMessageConversation {
        val target = PrivateMessageLinks.normalize(url)
            ?: throw IllegalStateException("私信链接无效")
        val peer = requireNotNull(target.queryParameter("touid"))
        suspend fun fetch(address: String): String {
            val html = api.getPageByUrl(address, cacheControl = "no-cache, no-store").string()
            if (SpaceMobileParser.isLoginRequired(html)) {
                throw IllegalStateException("需要登录后才能查看私信")
            }
            return html
        }
        fun matchesPeerHeader(doc: org.jsoup.nodes.Document): Boolean =
            doc.select(".tbmu .xw1 a[href]").any { link ->
                val href = link.absUrl("href").toHttpUrlOrNull() ?: return@any false
                ForumImageSessionPolicy.isTrustedForumOrigin(href) &&
                    (href.encodedPath == "/space-uid-$peer.html" ||
                        (href.encodedPath == "/home.php" && href.queryParameter("mod") == "space" &&
                            href.queryParameter("uid") == peer))
            }
        fun parse(html: String, address: String): PrivateMessageConversation? {
            val doc = Jsoup.parse(html, address)
            val desktop = doc.selectFirst("#pm_ul") != null
            val mobile = doc.selectFirst(".msgbox") != null ||
                doc.selectFirst("#pmform input[name=touid]") != null
            if (!desktop && !mobile) return null
            val formPeer = doc.selectFirst("#pmform input[name=topmuid], #pmform input[name=touid]")
                ?.attr("value")?.trim()
            if (!formPeer.isNullOrBlank() && formPeer != peer) {
                throw IllegalStateException("私信对象不一致，请返回重试")
            }
            if (formPeer != peer && !matchesPeerHeader(doc)) return null
            val data = if (desktop) SpaceDesktopParser.parsePrivateMessageConversation(html, address)
                else SpaceMobileParser.parsePrivateMessageConversation(html, address)
            if (data.touid != peer) return null
            if (data.messages.isEmpty() && (formPeer != peer || data.formHash.isBlank())) return null
            return data.copy(
                formHash = data.formHash.takeIf { formPeer == peer }.orEmpty(),
                previousUrl = data.previousUrl?.let { PrivateMessageLinks.normalize(it, peer)?.toString() },
                nextUrl = data.nextUrl?.let { PrivateMessageLinks.normalize(it, peer)?.toString() }
            )
        }
        val address = target.toString()
        val html = fetch(address)
        parse(html, address)?.let { return it }
        // The desktop template may omit its reply form when the conversation is new.
        // Only fall back if the server returned the requested peer's own conversation header.
        val doc = Jsoup.parse(html, address)
        val peerHeader = matchesPeerHeader(doc)
        if (target.queryParameter("page") == null && peerHeader) {
            val mobile = target.newBuilder().setQueryParameter("mobile", "2").build().toString()
            parse(fetch(mobile), mobile)?.let { return it }
        }
        throw IllegalStateException("未取得有效的私信会话，请刷新重试")
    }

    suspend fun sendPrivateMessage(
        conversation: PrivateMessageConversation,
        message: String
    ): PrivateMessageBubble {
        if (conversation.formHash.isBlank() || conversation.touid.isBlank()) {
            throw IllegalStateException("会话信息已失效，请返回重新进入")
        }
        val response = api.sendPrivateMessage(
            pmid = conversation.pmid,
            formHash = conversation.formHash,
            touid = conversation.touid,
            message = message
        ).string()
        verifyActionResponse(response)
        invalidateListCache(SpacePageKind.PRIVATE_MESSAGE)
        return PrivateMessageBubble(
            isSelf = true, authorName = "您", avatarUrl = null,
            content = message, time = "", pending = true
        )
    }

    suspend fun refreshSubmittedMessages(current: PrivateMessageConversation): PrivateMessageConversation {
        val url = current.latestConversationUrl()
        try {
            // 论坛可能暂时仍返回提交前的会话。只重读页面，绝不重发私信。
            var updated = getPrivateMessageConversation(url).reconcilePending(current)
            for (waitMillis in listOf(500L, 1000L)) {
                if (updated.messages.none { it.pending } || updated.nextUrl != null) break
                delay(waitMillis)
                updated = getPrivateMessageConversation(url).reconcilePending(current)
            }
            return updated
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 提交已返回，只有后续读取失败。不能把重试绑定到再次发送。
            throw IllegalStateException("私信请求已提交，会话刷新失败。请刷新核对，避免重复发送。", e)
        }
    }
}

internal fun PrivateMessageConversation.latestConversationUrl(): String =
    "https://bbs.yamibo.com/home.php?mod=space&do=pm&subop=view&touid=$touid&mobile=no"

/** 只拼接末页新增的气泡，保留已加载的前几页和本地待确认消息。 */
internal fun PrivateMessageConversation.appendLatestPage(
    page: PrivateMessageConversation
): PrivateMessageConversation {
    if (touid.isBlank() || page.touid != touid) return this
    val history = messages.dropLastWhile { it.pending }
    val latest = page.messages
    val lastId = history.lastOrNull()?.messageId.orEmpty()
    val overlap = when {
        history.isEmpty() || latest.isEmpty() -> 0
        lastId.isNotBlank() && latest.all { it.messageId.isNotBlank() } -> {
            val end = latest.indexOfLast { it.messageId == lastId }
            if (end < 0 && latest.any { row -> history.any { it.messageId == row.messageId } }) return this
            end + 1
        }
        else -> {
            // 手机版没有消息 ID。按连续重叠段对齐，不能按正文去重。
            (minOf(history.size, latest.size) downTo 1).firstOrNull { size ->
                history.takeLast(size) == latest.take(size)
            } ?: 0
        }
    }
    val added = latest.drop(overlap)
    if (added.isEmpty() && page.nextUrl == nextUrl) return this
    return copy(
        messages = history + added,
        nextUrl = page.nextUrl,
        formHash = page.formHash.ifBlank { formHash },
        pmid = page.pmid.ifBlank { pmid }
    ).reconcilePending(this)
}

internal fun PrivateMessageConversation.reconcilePending(
    previous: PrivateMessageConversation
): PrivateMessageConversation {
    check(touid == previous.touid)
    val pending = previous.messages.filter { it.pending }.toMutableList()
    if (pending.isEmpty()) return this

    // 同一句话可以发送多次。电脑版按气泡 ID 排除历史消息，无 ID 时按正文逐条抵消。
    val whitespace = Regex("[\\s\\u00a0]+")
    fun PrivateMessageBubble.normalized() = content.trim().replace(whitespace, " ")
    val history = previous.messages.filter { it.isSelf && !it.pending }.toMutableList()
    for (bubble in messages) {
        if (!bubble.isSelf) continue
        val oldIndex = history.indexOfFirst { old ->
            if (old.messageId.isNotBlank() && bubble.messageId.isNotBlank()) {
                old.messageId == bubble.messageId
            } else {
                old.normalized() == bubble.normalized()
            }
        }
        if (oldIndex >= 0) {
            history.removeAt(oldIndex)
            continue
        }
        val index = pending.indexOfFirst { it.normalized() == bubble.normalized() }
        if (index >= 0) pending.removeAt(index)
    }
    return copy(messages = messages + pending)
}
