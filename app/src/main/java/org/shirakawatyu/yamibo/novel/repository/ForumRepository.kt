package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBanner
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory
import org.shirakawatyu.yamibo.novel.bean.forum.ForumIndex
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPoll
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostActionForm
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRatePopout
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadPage
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.network.ForumApi
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.parser.DesktopThreadChallengeException
import org.shirakawatyu.yamibo.novel.parser.ForumApiParser
import org.shirakawatyu.yamibo.novel.parser.ForumPageMetadata
import org.shirakawatyu.yamibo.novel.parser.ProfileApiParser
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import org.shirakawatyu.yamibo.novel.util.browser.ForumVerificationRequiredException
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzFormClient
import org.shirakawatyu.yamibo.novel.util.forum.confirmPublication
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Request

class ForumRepository(
    private val api: ForumApi = YamiboRetrofit.getInstance().create(ForumApi::class.java),
    private val profileApi: ProfileApi = YamiboRetrofit.getInstance().create(ProfileApi::class.java),
    private val webPageDataSource: WebForumDataSource? = null,
    private val accountKeyProvider: () -> String = { "${GlobalData.sessionGeneration}:${GlobalData.currentUid}" },
    private val isLoggedInProvider: () -> Boolean = {
        GlobalData.currentUid.isNotBlank() ||
            YamiboSession.hasAuthenticationCookie(YamiboSession.cookieFor("https://bbs.yamibo.com/"))
    },
    private val formHashProvider: () -> String = { GlobalData.currentFormHash },
    private val onFormHashUpdated: (String) -> Unit = { GlobalData.currentFormHash = it },
    private val languageModeProvider: () -> String = { LanguageModeUtil.currentDisplayMode() },
    private val errorLogger: (String) -> Unit = AppErrorLog::record
) {
    private data class CachedForumIndex(
        val accountKey: String,
        val languageMode: String,
        val index: ForumIndex,
        val fetchedAtMillis: Long
    )

    private data class CachedThreadPage(
        val page: ForumThreadPage,
        val fetchedAtMillis: Long
    )

    private var cachedBanners: List<ForumBanner> = emptyList()
    private var bannerFetchTimeMillis: Long = 0L
    @Volatile
    private var cachedForumIndex: CachedForumIndex? = null
    private val cachedHeadImages = mutableMapOf<String, String?>()
    private val cachedThreadPages = ConcurrentHashMap<String, CachedThreadPage>()
    private val cachedThreads = ConcurrentHashMap<String, ForumThreadDetail>()

    private val browserDataSource: WebForumDataSource? by lazy {
        GlobalData.applicationContext?.let { WebForumDataSource(it) }
    }

    fun getCachedForumIndex(): ForumIndex? {
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        val cached = cachedForumIndex ?: return null
        if (cached.accountKey != accountKey || cached.languageMode != languageMode) return null
        if (System.currentTimeMillis() - cached.fetchedAtMillis > THREAD_LIST_CACHE_MILLIS) {
            cachedForumIndex = null
            return null
        }
        return cached.index
    }

    suspend fun getForumIndexCore(): ForumIndex {
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        val index = ForumApiParser.parseForumIndex(api.getForumIndex().string())
        val existingFavorites = cachedForumIndex
            ?.takeIf {
                it.accountKey == accountKey &&
                    it.languageMode == languageMode &&
                    System.currentTimeMillis() - it.fetchedAtMillis <= THREAD_LIST_CACHE_MILLIS
            }
            ?.index
            ?.categories
            ?.firstOrNull { it.id == "favorite-forums" }
            ?.forums
            .orEmpty()
        val resolved = mergeFavoriteForums(index, existingFavorites)
        if (resolved.categories.isNotEmpty() &&
            accountKey == accountKeyProvider() &&
            languageMode == languageModeProvider()
        ) {
            cachedForumIndex = CachedForumIndex(accountKey, languageMode, resolved, System.currentTimeMillis())
        }
        return resolved
    }

    suspend fun getFavoriteForums(): List<ForumBoard> {
        if (!isLoggedInProvider()) return emptyList()
        return ForumApiParser.parseFavoriteForums(api.getFavoriteForums().string())
    }

    internal fun cacheForumIndex(index: ForumIndex) {
        if (index.categories.isEmpty()) return
        cachedForumIndex = CachedForumIndex(
            accountKey = accountKeyProvider(),
            languageMode = languageModeProvider(),
            index = index,
            fetchedAtMillis = System.currentTimeMillis()
        )
    }

    internal fun mergeFavoriteForums(index: ForumIndex, favorites: List<ForumBoard>): ForumIndex {
        if (favorites.isEmpty()) return index
        val baseCategories = index.categories.filterNot { it.id == "favorite-forums" }
        val boardsById = buildMap<String, ForumBoard> {
            fun addBoard(board: ForumBoard) {
                put(board.id, board)
                board.subforums.forEach(::addBoard)
            }
            baseCategories.flatMap(ForumCategory::forums).forEach(::addBoard)
        }
        val resolvedFavorites = favorites.map { favorite ->
            boardsById[favorite.id] ?: favorite
        }
        return index.copy(
            categories = listOf(
                ForumCategory(
                    id = "favorite-forums",
                    name = LanguageModeUtil.uiText("我收藏的版块"),
                    forums = resolvedFavorites
                )
            ) + baseCategories
        )
    }

    suspend fun getForumIndex(): ForumIndex = coroutineScope {
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        val indexDeferred = async {
            ForumApiParser.parseForumIndex(api.getForumIndex().string())
        }
        val favoritesDeferred = if (isLoggedInProvider()) {
            async {
                runCatching { getFavoriteForums() }.getOrDefault(emptyList())
            }
        } else null
        val index = indexDeferred.await()
        val favorites = withTimeoutOrNull(2_000L) { favoritesDeferred?.await() }.orEmpty()
        val resolved = mergeFavoriteForums(index, favorites)
        if (resolved.categories.isNotEmpty() &&
            accountKey == accountKeyProvider() &&
            languageMode == languageModeProvider()
        ) {
            cachedForumIndex = CachedForumIndex(accountKey, languageMode, resolved, System.currentTimeMillis())
        }
        resolved
    }

    suspend fun getForumBanners(): List<ForumBanner> {
        val now = System.currentTimeMillis()
        if (bannerFetchTimeMillis > 0L && now - bannerFetchTimeMillis < BANNER_CACHE_MILLIS) {
            return cachedBanners
        }
        return ForumApiParser.parseForumBanners(api.getForumHome().string()).also {
            // 解析失败/未命中时返回空列表，避免把空结果缓存 30 分钟
            if (it.isNotEmpty()) {
                cachedBanners = it
                bannerFetchTimeMillis = now
            }
        }
    }

    fun getCachedThreads(
        forumId: String,
        page: Int,
        orderBy: String? = null,
        filter: String? = null,
        typeId: String? = null,
        digest: Int? = null
    ): ForumThreadPage? {
        val key = threadPageCacheKey(forumId, page, orderBy, filter, typeId, digest)
        val cached = cachedThreadPages[key] ?: return null
        if (System.currentTimeMillis() - cached.fetchedAtMillis > THREAD_LIST_CACHE_MILLIS) {
            cachedThreadPages.remove(key, cached)
            return null
        }
        return cached.page
    }

    suspend fun getThreads(
        forumId: String,
        page: Int,
        orderBy: String? = null,
        filter: String? = null,
        typeId: String? = null,
        digest: Int? = null
    ): ForumThreadPage {
        val languageMode = languageModeProvider()
        val html = api.getForumDisplayPage(
            forumId = forumId,
            page = page,
            pageSize = 20,
            orderBy = orderBy,
            filter = filter,
            typeId = typeId,
            digest = digest
        ).string()
        val threadPage = ForumApiParser.parseDesktopThreadPage(html, forumId, page)
        threadPage.forum.headImageUrl?.let { imageUrl ->
            synchronized(cachedHeadImages) { cachedHeadImages[forumId] = imageUrl }
        }
        val cachedHead = synchronized(cachedHeadImages) { cachedHeadImages[forumId] }
        val resolved = threadPage.copy(
            forum = threadPage.forum.copy(
                headImageUrl = threadPage.forum.headImageUrl ?: cachedHead
            )
        )
        if (languageMode == languageModeProvider()) {
            cachedThreadPages[threadPageCacheKey(forumId, page, orderBy, filter, typeId, digest, languageMode)] =
                CachedThreadPage(resolved, System.currentTimeMillis())
        }
        return resolved
    }

    internal fun threadPageCacheKey(
        forumId: String,
        page: Int,
        orderBy: String?,
        filter: String?,
        typeId: String?,
        digest: Int? = null,
        languageMode: String = languageModeProvider()
    ): String = "${accountKeyProvider()}|$languageMode|$forumId:$page:${orderBy.orEmpty()}:${filter.orEmpty()}:${typeId.orEmpty()}:${digest?.toString().orEmpty()}"

    private suspend fun getForumPageMetadata(forumId: String): ForumPageMetadata? {
        val metadata = runCatching {
            ForumApiParser.parseForumPageMetadata(
                api.getForumDisplayPage(forumId = forumId).string()
            )
        }.getOrNull()
        metadata?.headImageUrl?.let { imageUrl ->
            synchronized(cachedHeadImages) {
                cachedHeadImages[forumId] = imageUrl
            }
        }
        if (metadata != null) return metadata
        val cachedHeadImage = synchronized(cachedHeadImages) { cachedHeadImages[forumId] }
        return cachedHeadImage?.let { ForumPageMetadata(headImageUrl = it) }
    }

    suspend fun getPosts(
        threadId: String,
        page: Int,
        authorId: String? = null,
        reverseOrder: Boolean = false
    ): ForumPostPage {
        val targetPage = page.coerceAtLeast(1)
        if (webPageDataSource != null) {
            return webPageDataSource.getPosts(threadId, targetPage, authorId, reverseOrder)
        }
        try {
            val html = api.getThreadPage(
                threadId = threadId,
                page = targetPage,
                pageSize = 20,
                authorId = authorId,
                orderType = if (reverseOrder) 1 else null
            ).string()
            val parsed = ForumApiParser.parseDesktopPostPage(html, threadId, targetPage)
            ForumApiParser.parseFormHash(html)?.let { GlobalData.currentFormHash = it }
            val cached = cachedThreads[threadId]
            val resolvedThread = when {
                targetPage == 1 || cached == null -> parsed.thread
                else -> parsed.thread.copy(
                    subject = cached.subject.ifBlank { parsed.thread.subject },
                    author = if (cached.author.id != null) cached.author else parsed.thread.author,
                    forumId = cached.forumId.ifBlank { parsed.thread.forumId },
                    forumName = cached.forumName.ifBlank { parsed.thread.forumName },
                    replyCount = parsed.thread.replyCount.takeIf { it > 0 } ?: cached.replyCount,
                    viewCount = parsed.thread.viewCount.takeIf { it > 0 } ?: cached.viewCount,
                    lastPoster = parsed.thread.lastPoster.ifBlank { cached.lastPoster }
                )
            }
            cachedThreads[threadId] = resolvedThread
            return parsed.copy(thread = resolvedThread)
        } catch (error: CancellationException) {
            throw error
        } catch (error: DesktopThreadChallengeException) {
            val fallback = browserDataSource
                ?: throw IllegalStateException(error.reason, error)
            return fallback.getPosts(threadId, targetPage, authorId, reverseOrder)
        } catch (error: HttpException) {
            if (error.code() == 405 && browserDataSource != null) {
                return browserDataSource!!.getPosts(threadId, targetPage, authorId, reverseOrder)
            }
            throw error
        }
    }

    /**
     * 拉取楼层完整评分列表（`viewratings` 弹窗），用于“查看全部评分”。
     */
    suspend fun getAllRatings(threadId: String, postId: String): List<ForumPostRating> {
        return ForumApiParser.parseAllRatings(
            api.getAllRatings(threadId = threadId, postId = postId).string()
        )
    }

suspend fun votePoll(poll: ForumPoll, optionIds: List<String>) {
        val formHash = poll.formHash?.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("投票校验已失效，请刷新页面")
        if (optionIds.isEmpty()) throw IllegalArgumentException("请选择投票选项")

        val actionUrl = poll.actionUrl ?: throw IllegalStateException("投票链接已失效，请刷新页面")
        val response = api.votePoll(
            forumId = Regex("(?<=[?&])fid=(\\d+)").find(actionUrl)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("投票链接已失效，请刷新页面"),
            threadId = Regex("(?<=[?&])tid=(\\d+)").find(actionUrl)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("投票链接已失效，请刷新页面"),
            formHash = formHash,
            optionIds = optionIds
        ).string()
        // Discuz 的 votepoll 在非 inajax 提交下，成功时可能返回提示页，也可能直接 302
        // 落回帖子页——后者响应里没有任何成功标记，之前被误判为失败（实际投票已生效）。
        // 这里补充「落回帖子页且无错误标记」也视为成功，保证投票后能正常刷新状态。
        val looksLikeThreadPage = response.contains("postlist") ||
            response.contains("mod=viewthread") ||
            response.contains("formhash")
        if (!response.contains("succeedhandle") &&
            !response.contains("投票成功") &&
            !response.contains("reload=\"1\"") &&
            !(looksLikeThreadPage && !response.contains("errorhandle"))
        ) {
            throw IllegalStateException("投票失败，请刷新页面后重试")
        }
    }

    /**
     * 提交帖子点评（comment）。若帖子 HTML 中没有携带点评 form 详情，则降级使用登录态
     * 全局 formhash（来自 profile 接口），并把 threadId 放进提交路径里。
     */
    suspend fun commentPost(
        threadId: String,
        postId: String,
        message: String,
        form: ForumPostActionForm? = null
    ) {
        if (message.isBlank()) throw IllegalArgumentException("请输入点评内容")
        val formHash = form?.formHash?.takeIf(String::isNotBlank)
            ?: GlobalData.currentFormHash.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("点评校验已失效，请刷新页面或重新登录")
        val response = api.submitComment(
            threadId = threadId,
            postId = postId,
            formHash = formHash,
            message = message
        ).string()
        if (!response.contains("succeedhandle") &&
            !response.contains("刷新") &&
            !response.contains("reload=\"1\"") &&
            !response.contains("点评发表成功")
        ) {
            throw IllegalStateException("点评失败，请稍后重试")
        }
    }

    /**
     * 获取评分弹窗信息（可选分值、常用理由、formhash）。
     * 仅返回服务端真实允许的分值或错误提示，不伪造默认分值。
     */
    suspend fun getRatePopout(
        threadId: String,
        postId: String,
        fallbackFormHash: String? = null
    ): ForumRatePopout {
        val fetched = withTimeoutOrNull(RATE_POPOUT_TIMEOUT_MILLIS) {
            runCatching {
                ForumApiParser.parseRatePopout(
                    api.getRatePopout(threadId = threadId, postId = postId).string()
                )
            }.getOrNull()
        } ?: throw IllegalStateException("评分信息加载失败，请重试")

        if (fetched.errorMessage != null && fetched.availableScores.isEmpty()) {
            throw IllegalStateException(fetched.errorMessage)
        }
        val resolvedHash = fetched.formHash
            ?: fallbackFormHash?.takeIf(String::isNotBlank)
            ?: GlobalData.currentFormHash.takeIf { it.isNotBlank() }
        return fetched.copy(formHash = resolvedHash)
    }

    /**
     * 提交帖子评分（rate）。优先使用评分弹窗返回的 formhash。
     */
    suspend fun ratePost(
        threadId: String,
        postId: String,
        score: Int,
        reason: String,
        formHash: String? = null
    ) {
        val hash = formHash?.takeIf(String::isNotBlank)
            ?: GlobalData.currentFormHash.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("评分校验已失效，请刷新页面或重新登录")
        val response = api.submitRate(
            threadId = threadId,
            postId = postId,
            formHash = hash,
            score = score.toString(),
            reason = reason
        ).string()
        val message = ForumApiParser.parsePostActionResponse(response)
        if (!response.contains("succeedhandle") && !response.contains("reload=\"1\"")) {
            throw IllegalStateException(message ?: "评分失败，请稍后重试")
        }
    }

    /** 回复主题；只提交电脑版网页表单，引用回复直接使用 repquote，支持附带图片附件。 */
    suspend fun replyThread(
        threadId: String,
        forumId: String,
        message: String,
        quotePost: ForumPost? = null,
        attachmentFields: Map<String, String> = emptyMap()
    ): String {
        if (message.isBlank()) throw IllegalArgumentException("请输入回复内容")
        val fid = forumId.takeIf(String::isNotBlank)
            ?: throw IllegalStateException("回复校验已失效，请刷新页面")

        if (attachmentFields.isNotEmpty()) {
            val quoteParam = quotePost?.id?.takeIf(String::isNotBlank)?.let { "&repquote=$it" }.orEmpty()
            val formUrl = "https://bbs.yamibo.com/forum.php?mod=post&action=reply&fid=$fid&tid=$threadId$quoteParam&mobile=no"
            val (formHtml, loadedUrl) = DiscuzFormClient.fetchDesktopHtml(formUrl, threadReferer(threadId))
            val form = DiscuzFormClient.parseForm(formHtml, loadedUrl, "textarea[name=message]")
            val values = linkedMapOf<String, String?>(
                "message" to message,
                "usesig" to "1",
                "replysubmit" to "true"
            )
            attachmentFields.forEach { (k, v) -> values[k] = v }
            val filled = form.with(values)
            val (respBody, finalUrl) = DiscuzFormClient.submitDesktopForm(filled.action, filled.fields, loadedUrl)
            DiscuzFormClient.requireActionSuccess(respBody, filled.action, finalUrl, isAjax = "inajax=1" in filled.action)
            errorLogger("回复电脑版表单结果（带附件）：已发表")
            return ForumApiParser.parsePostActionResponse(respBody) ?: "回复已发表"
        }

        val formHash = resolveFormHash(threadId)

        val response = api.submitReply(
            threadId = threadId,
            forumIdQuery = fid,
            forumId = fid,
            repquote = quotePost?.id,
            formHash = formHash,
            message = message,
            referer = threadReferer(threadId)
        ).string()
        val result = ForumApiParser.parsePostActionResponse(response)
        if (!response.contains("succeedhandle") && !response.contains("reload=\"1\"")) {
            if (org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser.isLoginRequired(response)) {
                val detail = "请先登录后再回复"
                errorLogger("回复电脑版表单结果：失败：$detail")
                throw IllegalStateException(detail)
            }
            if (response.contains("小于") || response.contains("minpostsize")) {
                val detail = minLengthError(response, message)
                errorLogger("回复电脑版表单结果：失败：$detail")
                throw IllegalStateException(detail)
            }
            val detail = result ?: "回复失败，请稍后重试"
            errorLogger("回复电脑版表单结果：失败：$detail")
            throw IllegalStateException(detail)
        }
        errorLogger("回复电脑版表单结果：已发表")
        return if (result == null) "回复已发表" else result
    }

    /** 原生全站搜索（电脑版 search.php?mod=forum）。 */
    suspend fun searchThreads(keyword: String, pageUrl: String? = null): ForumSearchPage {
        if (pageUrl != null) {
            val (html, finalUrl) = DiscuzFormClient.fetchDesktopHtml(pageUrl)
            return ForumApiParser.parseDesktopSearchPage(html, finalUrl)
        }
        val query = keyword.trim()
        if (query.isBlank()) throw IllegalArgumentException("请输入搜索关键词")
        val searchEntry = "https://bbs.yamibo.com/search.php?mod=forum&mobile=no"
        val (entryHtml, entryUrl) = DiscuzFormClient.fetchDesktopHtml(searchEntry)
        val form = DiscuzFormClient.parseForm(entryHtml, entryUrl, "input[name=srchtxt]")
            .with(mapOf("srchtxt" to query, "searchsubmit" to "yes"))
        val (resultHtml, resultUrl) = DiscuzFormClient.submitDesktopForm(form.action, form.fields, entryUrl)
        return ForumApiParser.parseDesktopSearchPage(resultHtml, resultUrl)
    }

    suspend fun loadNewThreadForm(forumId: String): DiscuzForm {
        val url = "https://bbs.yamibo.com/forum.php?mod=post&action=newthread&fid=$forumId&mobile=no"
        val (html, finalUrl) = DiscuzFormClient.fetchDesktopHtml(url)
        if (org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser.isLoginRequired(html)) error("请先登录")
        return DiscuzFormClient.parseForm(html, finalUrl, "input[name=subject], textarea[name=message]")
    }

    suspend fun createThread(
        forumId: String,
        subject: String,
        message: String,
        typeId: String? = null,
        attachmentFields: Map<String, String> = emptyMap(),
        pollOptions: List<String> = emptyList(),
        maxChoices: Int = 1,
        expirationDays: Int = 0,
        loadedForm: DiscuzForm? = null
    ): String {
        val cleanSubject = subject.trim()
        val cleanMessage = message.trim()
        if (cleanSubject.isBlank()) throw IllegalArgumentException("请输入主题标题")
        if (cleanMessage.isBlank()) throw IllegalArgumentException("请输入主题正文")
        val form = loadedForm ?: loadNewThreadForm(forumId)
        val values = linkedMapOf<String, String?>(
            "subject" to cleanSubject,
            "message" to cleanMessage,
            "usesig" to "1",
            "topicsubmit" to "true"
        )
        typeId?.takeIf(String::isNotBlank)?.let { values["typeid"] = it }
        val cleanPollOptions = pollOptions.map(String::trim).filter(String::isNotBlank)
        val repeated = mutableListOf<Pair<String, String>>()
        if (cleanPollOptions.isNotEmpty()) {
            values["special"] = "1"
            values["maxchoices"] = maxChoices.coerceIn(1, cleanPollOptions.size).toString()
            if (expirationDays > 0) values["expiration"] = expirationDays.toString()
            cleanPollOptions.forEach { repeated += "polloption[]" to it }
        }
        attachmentFields.forEach { (k, v) -> values[k] = v }
        val filled = form.with(values, repeated)
        val (respBody, finalUrl) = DiscuzFormClient.submitDesktopForm(
            filled.action,
            filled.fields,
            "https://bbs.yamibo.com/forum.php?mod=post&action=newthread&fid=$forumId&mobile=no"
        )
        confirmPublication(respBody, filled.action, finalUrl, blog = false)
        return ForumApiParser.parsePostActionResponse(respBody) ?: "主题已发表"
    }

    suspend fun loadEditPostForm(forumId: String, threadId: String, postId: String): DiscuzForm {
        val url = "https://bbs.yamibo.com/forum.php?mod=post&action=edit&fid=$forumId&tid=$threadId&pid=$postId&mobile=no"
        val (html, finalUrl) = DiscuzFormClient.fetchDesktopHtml(url, threadReferer(threadId))
        if (org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser.isLoginRequired(html)) error("请先登录")
        return DiscuzFormClient.parseForm(html, finalUrl, "textarea[name=message]")
    }

    suspend fun editPost(
        forumId: String,
        threadId: String,
        postId: String,
        subject: String?,
        message: String,
        attachmentFields: Map<String, String> = emptyMap(),
        loadedForm: DiscuzForm? = null
    ): String {
        val cleanMessage = message.trim()
        if (cleanMessage.isBlank()) throw IllegalArgumentException("请输入正文内容")
        val form = loadedForm ?: loadEditPostForm(forumId, threadId, postId)
        val values = linkedMapOf<String, String?>(
            "message" to cleanMessage,
            "editsubmit" to "true"
        )
        subject?.trim()?.takeIf(String::isNotBlank)?.let { values["subject"] = it }
        attachmentFields.forEach { (k, v) -> values[k] = v }
        val filled = form.with(values)
        val referer = "https://bbs.yamibo.com/forum.php?mod=post&action=edit&fid=$forumId&tid=$threadId&pid=$postId&mobile=no"
        val (respBody, finalUrl) = DiscuzFormClient.submitDesktopForm(filled.action, filled.fields, referer)
        confirmPublication(respBody, filled.action, finalUrl, blog = false)
        return ForumApiParser.parsePostActionResponse(respBody) ?: "内容已更新"
    }

    /** 把 Discuz 最短字数限制翻译成带当前字数的友好提示。 */
    private fun minLengthError(raw: String?, typed: String): String {
        val min = Regex("minpostsize'?:\\s*'(\\d+)'")
            .find(raw.orEmpty())
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: 21
        return "回复内容至少需要 $min 个字符（当前 ${typed.length} 个）"
    }

    internal fun threadReferer(threadId: String): String =
        "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=$threadId&mobile=no"

    /**
     * 解析当前登录会话的 CSRF formhash，供原生提交（回复/点评/评分）使用。
     * 优先级：内存缓存 → 移动 profile 接口 → 主题网页。全部失败则抛错提示重登。
     * 这样即便用户从未进入“我的”页，也能在提交时按需补取，避免“校验已失效”。
     */
    private suspend fun resolveFormHash(threadId: String): String {
        formHashProvider().takeIf { it.isNotBlank() }?.let { return it }

        val fromProfile = try {
            ProfileApiParser.parseProfile(profileApi.getUserProfile().string()).formhash
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            errorLogger("回复 formhash profile 获取失败：${error.message}")
            null
        }?.takeIf(String::isNotBlank)
        if (fromProfile != null) {
            onFormHashUpdated(fromProfile)
            return fromProfile
        }

        val fromThread = try {
            ForumApiParser.parseFormHash(api.getThreadPage(threadId = threadId).string())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            errorLogger("回复 formhash 主题页获取失败：${error.message}")
            null
        }?.takeIf(String::isNotBlank)
        if (fromThread != null) {
            onFormHashUpdated(fromThread)
            return fromThread
        }

        throw IllegalStateException("回复校验已失效，请刷新页面或重新登录")
    }

    suspend fun resolveThreadId(url: String): String? {
        val normalized = YamiboPostLinkUtil.normalizePostUrl(url) ?: return null
        YamiboPostLinkUtil.extractThreadId(normalized)?.let { return it }
        val request = Request.Builder().url(normalized).get().build()
        return YamiboRetrofit.okHttpClient.newCall(request).execute().use { response ->
            YamiboPostLinkUtil.extractThreadId(response.request.url.toString())
                ?: response.header("Location")?.let(YamiboPostLinkUtil::extractThreadId)
        }
    }

    /** 通过电脑版 findpost 重定向解析目标楼层所在页，不展示任何 WebView。 */
    suspend fun resolvePostPage(threadId: String, postId: String): Int {
        if (threadId.isBlank() || postId.isBlank()) return 1
        val url = "https://bbs.yamibo.com/forum.php?mod=redirect&goto=findpost" +
            "&ptid=$threadId&pid=$postId&mobile=no"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Cookie", YamiboSession.desktopCookie(YamiboSession.cookieFor(url)))
            .get()
            .build()
        return YamiboRetrofit.okHttpClient.newCall(request).execute().use { response ->
            extractPostPage(response.request.url.toString())
                ?: response.header("Location")?.let(::extractPostPage)
                ?: 1
        }
    }

    private companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        const val BANNER_CACHE_MILLIS = 30L * 60L * 1000L
        const val THREAD_LIST_CACHE_MILLIS = 5L * 60L * 1000L
        const val RATE_POPOUT_TIMEOUT_MILLIS = 8_000L
    }
}

/** 有显式页码或历史页码时先直接读该页。只有楼层移动或原页失效才重新查询楼层所在页。 */
internal suspend fun loadThreadStart(
    postId: String,
    savedPage: Int?,
    resolvePage: suspend (String) -> Int,
    loadPage: suspend (Int) -> ForumPostPage
): ForumPostPage = loadThreadStart(
    postId = postId,
    savedPage = savedPage,
    resolvePage = resolvePage,
    loadPage = loadPage,
    explicitPage = null
)

internal suspend fun loadThreadStart(
    postId: String,
    savedPage: Int?,
    resolvePage: suspend (String) -> Int,
    loadPage: suspend (Int) -> ForumPostPage,
    explicitPage: Int?
): ForumPostPage {
    val normalizedExplicitPage = explicitPage?.takeIf { it > 0 }
    if (postId.isBlank()) return loadPage(normalizedExplicitPage ?: 1)
    val hintPage = normalizedExplicitPage ?: savedPage
    if (hintPage == null) return loadPage(resolvePage(postId))
    val saved = try {
        loadPage(hintPage)
    } catch (e: ForumVerificationRequiredException) {
        throw e
    } catch (e: IOException) {
        if (hintPage == 1) throw e
        null
    }
    if (saved != null && saved.posts.any { it.id == postId }) return saved
    val page = try {
        resolvePage(postId)
    } catch (e: IOException) {
        return saved ?: loadPage(1)
    }
    if (saved != null && saved.page == page) return saved
    return loadPage(if (saved == null && page == hintPage) 1 else page)
}

internal fun extractPostPage(url: String): Int? =
    Regex("[?&]page=(\\d+)").find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: Regex("(?:^|/)thread-\\d+-(\\d+)(?:-|\\.html)")
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
