package org.shirakawatyu.yamibo.novel.repository

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONArray
import com.alibaba.fastjson2.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.shirakawatyu.yamibo.novel.YamiboApplication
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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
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
import org.shirakawatyu.yamibo.novel.util.forum.ForumReplyPinForm
import org.shirakawatyu.yamibo.novel.util.forum.parseForumReplyPinForm
import org.shirakawatyu.yamibo.novel.util.forum.pinnedReplyIdsFromFirstPage
import org.shirakawatyu.yamibo.novel.util.forum.UploadTicket
import org.shirakawatyu.yamibo.novel.util.forum.confirmPublication
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import okhttp3.OkHttpClient
import okhttp3.Request

class ForumPostPageCache internal constructor(
    private val nowMillis: () -> Long = System::currentTimeMillis
) {
    internal constructor() : this(System::currentTimeMillis)
    private data class CachedPostPageEntry(
        val accountKey: String,
        val languageMode: String,
        val threadId: String,
        val page: ForumPostPage,
        val fetchedAtMillis: Long
    )

    private data class CachedPostPageNumber(
        val accountKey: String,
        val threadId: String,
        val page: Int,
        val fetchedAtMillis: Long
    )

    private val resolvedPostPages = LinkedHashMap<String, CachedPostPageNumber>()
    private val postPages = LinkedHashMap<String, CachedPostPageEntry>()

    @Synchronized
    fun getPostPageNumber(accountKey: String, threadId: String, postId: String): Int? {
        if (threadId.isBlank() || postId.isBlank()) return null
        val key = "$accountKey|$threadId:$postId"
        val entry = resolvedPostPages[key] ?: return null
        if (nowMillis() - entry.fetchedAtMillis > POST_PAGE_NUMBER_TTL_MILLIS) {
            resolvedPostPages.remove(key)
            return null
        }
        return entry.page
    }

    @Synchronized
    fun putPostPageNumber(accountKey: String, threadId: String, postId: String, page: Int) {
        if (threadId.isBlank() || postId.isBlank() || page <= 0) return
        val key = "$accountKey|$threadId:$postId"
        resolvedPostPages.remove(key)
        resolvedPostPages[key] = CachedPostPageNumber(accountKey, threadId, page, nowMillis())
        while (resolvedPostPages.size > MAX_PAGE_NUMBER_ENTRIES) {
            val eldest = resolvedPostPages.entries.firstOrNull()?.key ?: break
            resolvedPostPages.remove(eldest)
        }
    }

    @Synchronized
    fun getPostPage(
        accountKey: String,
        languageMode: String,
        threadId: String,
        page: Int,
        authorId: String?,
        reverseOrder: Boolean
    ): ForumPostPage? {
        if (threadId.isBlank() || page <= 0) return null
        val key = "$accountKey|$languageMode|$threadId:$page:${authorId.orEmpty()}:$reverseOrder"
        val entry = postPages[key] ?: return null
        if (nowMillis() - entry.fetchedAtMillis > POST_PAGE_CACHE_TTL_MILLIS) {
            postPages.remove(key)
            return null
        }
        return entry.page
    }

    @Synchronized
    fun putPostPage(
        accountKey: String,
        languageMode: String,
        threadId: String,
        page: Int,
        authorId: String?,
        reverseOrder: Boolean,
        result: ForumPostPage
    ) {
        if (threadId.isBlank() || page <= 0) return
        val key = "$accountKey|$languageMode|$threadId:$page:${authorId.orEmpty()}:$reverseOrder"
        postPages.remove(key)
        postPages[key] = CachedPostPageEntry(accountKey, languageMode, threadId, result, nowMillis())
        while (postPages.size > MAX_POST_PAGE_ENTRIES) {
            val eldest = postPages.entries.firstOrNull()?.key ?: break
            postPages.remove(eldest)
        }
    }

    @Synchronized
    fun invalidateThread(threadId: String) {
        if (threadId.isBlank()) return
        resolvedPostPages.entries.removeAll { it.value.threadId == threadId }
        postPages.entries.removeAll { it.value.threadId == threadId }
    }

    @Synchronized
    fun clear() {
        resolvedPostPages.clear()
        postPages.clear()
    }

    companion object {
        val shared = ForumPostPageCache()
        private const val POST_PAGE_CACHE_TTL_MILLIS = 120_000L
        private const val POST_PAGE_NUMBER_TTL_MILLIS = 5L * 60L * 1000L
        private const val MAX_POST_PAGE_ENTRIES = 24
        private const val MAX_PAGE_NUMBER_ENTRIES = 200
    }
}

class ForumRepository(
    private val api: ForumApi = YamiboRetrofit.getInstance().create(ForumApi::class.java),
    private val profileApi: ProfileApi = YamiboRetrofit.getInstance().create(ProfileApi::class.java),
    private val webPageDataSource: WebForumDataSource? = null,
    private val accountKeyProvider: () -> String = { ForumImageSessionPolicy.accountCacheScope() },
    private val isLoggedInProvider: () -> Boolean = {
        GlobalData.currentUid.isNotBlank() ||
            YamiboSession.hasAuthenticationCookie(YamiboSession.cookieFor("https://bbs.yamibo.com/"))
    },
    private val formHashProvider: () -> String = { GlobalData.currentFormHash },
    private val onFormHashUpdated: (String) -> Unit = { GlobalData.currentFormHash = it },
    private val languageModeProvider: () -> String = { LanguageModeUtil.currentDisplayMode() },
    private val errorLogger: (String) -> Unit = AppErrorLog::record,
    private val postPageCache: ForumPostPageCache = ForumPostPageCache.shared,
    private val httpClientProvider: () -> OkHttpClient = { YamiboRetrofit.okHttpClient },
    private val cookieHeaderProvider: (String) -> String = { url ->
        YamiboSession.desktopCookie(YamiboSession.cookieFor(url))
    },
    private val homeCacheDirProvider: () -> File? = {
        runCatching { YamiboApplication.globalCacheDir }.getOrNull()
    },
    private val replyFormFetcher: (String, String) -> Pair<String, String> = { url, referer ->
        DiscuzFormClient.fetchDesktopHtml(url, referer)
    },
    private val replyFormSubmitter: (String, List<Pair<String, String>>, String) -> Pair<String, String> =
        DiscuzFormClient::submitDesktopForm,
    private val replyAccountUidProvider: () -> String = { GlobalData.currentUid },
    private val editFormSubmitter: (String, List<Pair<String, String>>, String) -> Pair<String, String> =
        DiscuzFormClient::submitDesktopForm,
    private val createThreadFormSubmitter: (String, List<Pair<String, String>>, String) -> Pair<String, String> =
        DiscuzFormClient::submitDesktopForm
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
        val cached = cachedForumIndex
        if (cached != null && cached.accountKey == accountKey && cached.languageMode == languageMode) {
            if (System.currentTimeMillis() - cached.fetchedAtMillis <= THREAD_LIST_CACHE_MILLIS) {
                return cached.index
            }
            cachedForumIndex = null
        }
        return loadHomeDiskCache(accountKey, languageMode)?.also { disk ->
            cachedForumIndex = CachedForumIndex(accountKey, languageMode, disk, System.currentTimeMillis())
        }
    }

    suspend fun getForumIndexCore(): ForumIndex {
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        val rawIndex = api.getForumIndex().string()
        val index = withContext(Dispatchers.Default) { ForumApiParser.parseForumIndex(rawIndex) }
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
            saveHomeDiskCache(accountKey, languageMode, resolved)
        }
        return resolved
    }

    suspend fun getFavoriteForums(): List<ForumBoard> {
        if (!isLoggedInProvider()) return emptyList()
        val raw = api.getFavoriteForums().string()
        return withContext(Dispatchers.Default) { ForumApiParser.parseFavoriteForums(raw) }
    }

    internal fun cacheForumIndex(index: ForumIndex) {
        if (index.categories.isEmpty()) return
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        cachedForumIndex = CachedForumIndex(
            accountKey = accountKey,
            languageMode = languageMode,
            index = index,
            fetchedAtMillis = System.currentTimeMillis()
        )
        saveHomeDiskCache(accountKey, languageMode, index)
    }

    private fun homeDiskCacheFile(): File? =
        homeCacheDirProvider()?.let { File(it, HOME_DISK_CACHE_FILE) }

    private fun loadHomeDiskCache(accountKey: String, languageMode: String): ForumIndex? {
        val file = homeDiskCacheFile() ?: return null
        if (!file.isFile) return null
        return runCatching {
            val root = JSON.parseObject(file.readText(Charsets.UTF_8)) ?: return null
            if (root.getString("accountKey") != accountKey) return null
            if (root.getString("languageMode") != languageMode) return null
            val fetchedAt = root.getLongValue("fetchedAtMillis")
            if (fetchedAt <= 0L || System.currentTimeMillis() - fetchedAt > HOME_DISK_CACHE_TTL_MILLIS) {
                return null
            }
            val categoriesArray = root.getJSONArray("categories") ?: return null
            val categories = (0 until categoriesArray.size).mapNotNull { idx ->
                decodeCategory(categoriesArray.getJSONObject(idx))
            }
            if (categories.isEmpty()) null else ForumIndex(categories)
        }.getOrNull()
    }

    private fun saveHomeDiskCache(accountKey: String, languageMode: String, index: ForumIndex) {
        val file = homeDiskCacheFile() ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val payload = JSONObject().apply {
                put("accountKey", accountKey)
                put("languageMode", languageMode)
                put("fetchedAtMillis", System.currentTimeMillis())
                put("categories", JSONArray().apply {
                    index.categories.forEach { add(encodeCategory(it)) }
                })
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(payload.toJSONString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(payload.toJSONString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun encodeCategory(cat: ForumCategory): JSONObject = JSONObject().apply {
        put("id", cat.id)
        put("name", cat.name)
        put("forums", JSONArray().apply {
            cat.forums.forEach { add(encodeBoard(it)) }
        })
    }

    private fun decodeCategory(obj: JSONObject?): ForumCategory? {
        obj ?: return null
        val id = obj.getString("id") ?: return null
        val name = obj.getString("name").orEmpty()
        val array = obj.getJSONArray("forums")
        val forums = if (array == null) emptyList() else (0 until array.size).mapNotNull { i ->
            decodeBoard(array.getJSONObject(i))
        }
        return ForumCategory(id = id, name = name, forums = forums)
    }

    private fun encodeBoard(board: ForumBoard): JSONObject = JSONObject().apply {
        put("id", board.id)
        put("name", board.name)
        put("description", board.description)
        board.iconUrl?.let { put("iconUrl", it) }
        board.headImageUrl?.let { put("headImageUrl", it) }
        board.parentId?.let { put("parentId", it) }
        put("threadCount", board.threadCount)
        put("postCount", board.postCount)
        put("todayPostCount", board.todayPostCount)
        board.rank?.let { put("rank", it) }
        if (board.subforums.isNotEmpty()) {
            put("subforums", JSONArray().apply { board.subforums.forEach { add(encodeBoard(it)) } })
        }
    }

    private fun decodeBoard(obj: JSONObject?): ForumBoard? {
        obj ?: return null
        val id = obj.getString("id") ?: return null
        val subArray = obj.getJSONArray("subforums")
        val subforums = if (subArray == null) emptyList() else (0 until subArray.size).mapNotNull { i ->
            decodeBoard(subArray.getJSONObject(i))
        }
        return ForumBoard(
            id = id,
            name = obj.getString("name").orEmpty(),
            description = obj.getString("description").orEmpty(),
            iconUrl = obj.getString("iconUrl"),
            headImageUrl = obj.getString("headImageUrl"),
            parentId = obj.getString("parentId"),
            threadCount = obj.getIntValue("threadCount"),
            postCount = obj.getIntValue("postCount"),
            todayPostCount = obj.getIntValue("todayPostCount"),
            rank = if (obj.containsKey("rank")) obj.getInteger("rank") else null,
            subforums = subforums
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
        digest: Int? = null,
        forceRefresh: Boolean = false
    ): ForumThreadPage {
        val languageMode = languageModeProvider()
        val html = api.getForumDisplayPage(
            forumId = forumId,
            page = page,
            pageSize = 20,
            orderBy = orderBy,
            filter = filter,
            typeId = typeId,
            digest = digest,
            cacheControl = "no-cache".takeIf { forceRefresh }
        ).string()
        val threadPage = withContext(Dispatchers.Default) {
            ForumApiParser.parseDesktopThreadPage(
                html, forumId, page,
                digestOnly = (digest ?: 0) > 0,
                selectedTypeId = typeId
            )
        }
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

    fun getCachedPostPageNumber(threadId: String, postId: String): Int? =
        postPageCache.getPostPageNumber(accountKeyProvider(), threadId, postId)

    fun getCachedPostPage(
        threadId: String,
        page: Int,
        authorId: String? = null,
        reverseOrder: Boolean = false
    ): ForumPostPage? = postPageCache.getPostPage(
        accountKey = accountKeyProvider(),
        languageMode = languageModeProvider(),
        threadId = threadId,
        page = page.coerceAtLeast(1),
        authorId = authorId,
        reverseOrder = reverseOrder
    )

    internal suspend fun loadReplyPinForm(threadId: String, forumId: String, postId: String, ownerUid: String): ForumReplyPinForm {
        val account = replyAccountUidProvider()
        val session = GlobalData.sessionGeneration
        require(account.isNotBlank() && ownerUid == account) { "只能在自己的主题下操作" }
        require(listOf(threadId, forumId, postId).all { (it.toLongOrNull() ?: 0) > 0 && it.all(Char::isDigit) }) {
            "楼层信息不完整，请刷新帖子"
        }
        val target = "https://bbs.yamibo.com/forum.php?mod=topicadmin&action=stickreply" +
            "&tid=$threadId&fid=$forumId&topiclist%5B%5D=$postId&mobile=no"
        val (html, source) = DiscuzFormClient.fetchDesktopHtml(target, threadReferer(threadId))
        check(account == replyAccountUidProvider() && session == GlobalData.sessionGeneration) { "账号已切换，请重试" }
        // Later pages and author filters omit the copies of the pinned replies.
        val firstPage = api.getThreadPage(threadId = threadId, page = 1, pageSize = 20).string()
        val page = ForumApiParser.parseDesktopPostPage(firstPage, threadId, 1)
        check(page.page == 1 && page.posts.any { it.isOriginalPost && it.author.id == account }) {
            "无法确认楼层置顶状态，请刷新帖子"
        }
        check(account == replyAccountUidProvider() && session == GlobalData.sessionGeneration) { "账号已切换，请重试" }
        val pinned = postId in pinnedReplyIdsFromFirstPage(firstPage)
        return parseForumReplyPinForm(html, source, threadId, forumId, postId, account, session, pinned).also {
            check((if (pinned) "0" else "1") in it.options) { "论坛未开放这项操作" }
        }
    }

    internal fun submitReplyPin(form: ForumReplyPinForm, pin: Boolean) {
        check(form.account == replyAccountUidProvider() && form.session == GlobalData.sessionGeneration) {
            "账号已切换，请重新打开操作"
        }
        val (html, finalUrl) = DiscuzFormClient.submitDesktopForm(form.action, form.submission(pin), form.source)
        DiscuzFormClient.requireActionSuccess(html, form.action, finalUrl, isAjax = true)
    }

    fun invalidateThreadCache(threadId: String) {
        postPageCache.invalidateThread(threadId)
    }

    suspend fun getPosts(
        threadId: String,
        page: Int,
        authorId: String? = null,
        reverseOrder: Boolean = false,
        forceRefresh: Boolean = false
    ): ForumPostPage {
        val targetPage = page.coerceAtLeast(1)
        if (webPageDataSource != null) {
            return webPageDataSource.getPosts(threadId, targetPage, authorId, reverseOrder)
        }
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        if (!forceRefresh) {
            postPageCache.getPostPage(
                accountKey = accountKey,
                languageMode = languageMode,
                threadId = threadId,
                page = targetPage,
                authorId = authorId,
                reverseOrder = reverseOrder
            )?.let { return it }
        }
        try {
            val html = api.getThreadPage(
                threadId = threadId,
                page = targetPage,
                pageSize = 20,
                authorId = authorId,
                orderType = if (reverseOrder) 1 else null,
                cacheControl = "no-cache".takeIf { forceRefresh }
            ).string()
            return withContext(Dispatchers.Default) {
                parseAndCacheDesktopPostPage(
                    html = html,
                    threadId = threadId,
                    targetPage = targetPage,
                    authorId = authorId,
                    reverseOrder = reverseOrder,
                    accountKey = accountKey,
                    languageMode = languageMode
                )
            }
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

    /** 通过电脑版 findpost 一次请求直接解析目标楼层页 HTML，避免重定向拿到页码后再重复下载整页。 */
    suspend fun loadPostPageByFindPost(
        threadId: String,
        postId: String,
        reverseOrder: Boolean = false
    ): ForumPostPage? {
        if (threadId.isBlank() || postId.isBlank() || reverseOrder || webPageDataSource != null) return null
        val url = "https://bbs.yamibo.com/forum.php?mod=redirect&goto=findpost" +
            "&ptid=$threadId&pid=$postId&mobile=no"
        val accountKey = accountKeyProvider()
        val languageMode = languageModeProvider()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Cookie", cookieHeaderProvider(url))
            .get()
            .build()
        var resolvedPage = 1
        return try {
            val (finalPage, html) = httpClientProvider().newCall(request).execute().use { response ->
                val pageFromUrl = extractPostPage(response.request.url.toString())
                    ?: response.header("Location")?.let(::extractPostPage)
                    ?: 1
                if (response.code == 405 && browserDataSource != null) {
                    resolvedPage = pageFromUrl
                    return browserDataSource!!.getPosts(threadId, resolvedPage, null, reverseOrder)
                }
                if (response.code !in 200..299) {
                    if (pageFromUrl > 1) {
                        postPageCache.putPostPageNumber(accountKey, threadId, postId, pageFromUrl)
                    }
                    return null
                }
                pageFromUrl to (response.body?.string().orEmpty())
            }
            resolvedPage = finalPage
            postPageCache.putPostPageNumber(accountKey, threadId, postId, resolvedPage)
            if (html.isBlank()) return null
            val parsed = withContext(Dispatchers.Default) {
                parseAndCacheDesktopPostPage(
                    html = html,
                    threadId = threadId,
                    targetPage = resolvedPage,
                    authorId = null,
                    reverseOrder = false,
                    accountKey = accountKey,
                    languageMode = languageMode
                )
            }
            parsed.takeIf { it.posts.any { post -> post.id == postId } }
        } catch (error: CancellationException) {
            throw error
        } catch (error: DesktopThreadChallengeException) {
            val fallback = browserDataSource
                ?: throw IllegalStateException(error.reason, error)
            fallback.getPosts(threadId, resolvedPage, null, reverseOrder)
        } catch (error: HttpException) {
            if (error.code() == 405 && browserDataSource != null) {
                browserDataSource!!.getPosts(threadId, resolvedPage, null, reverseOrder)
            } else {
                throw error
            }
        }
    }

    private fun parseAndCacheDesktopPostPage(
        html: String,
        threadId: String,
        targetPage: Int,
        authorId: String?,
        reverseOrder: Boolean,
        accountKey: String,
        languageMode: String
    ): ForumPostPage {
        val parsed = ForumApiParser.parseDesktopPostPage(html, threadId, targetPage)
        ForumApiParser.parseFormHash(html)?.takeIf(String::isNotBlank)?.let(onFormHashUpdated)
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
        val resolvedPage = parsed.copy(thread = resolvedThread)
        if (accountKey == accountKeyProvider() && languageMode == languageModeProvider()) {
            val effectivePage = resolvedPage.page.coerceAtLeast(1)
            postPageCache.putPostPage(
                accountKey = accountKey,
                languageMode = languageMode,
                threadId = threadId,
                page = effectivePage,
                authorId = authorId,
                reverseOrder = reverseOrder,
                result = resolvedPage
            )
            if (authorId.isNullOrBlank() && !reverseOrder) {
                resolvedPage.posts.forEach { post ->
                    postPageCache.putPostPageNumber(accountKey, threadId, post.id, effectivePage)
                }
            }
        }
        return resolvedPage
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
        val tid = Regex("(?<=[?&])tid=(\\d+)").find(actionUrl)?.groupValues?.getOrNull(1)
            ?: throw IllegalStateException("投票链接已失效，请刷新页面")
        val response = api.votePoll(
            forumId = Regex("(?<=[?&])fid=(\\d+)").find(actionUrl)?.groupValues?.getOrNull(1)
                ?: throw IllegalStateException("投票链接已失效，请刷新页面"),
            threadId = tid,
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
        invalidateThreadCache(tid)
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
        invalidateThreadCache(threadId)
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
        invalidateThreadCache(threadId)
    }

    /** 回复主题；只提交电脑版网页表单，引用回复直接使用 repquote，支持附带图片附件。 */
    private fun loadDesktopReplyForm(threadId: String, forumId: String, quoteId: String?): Pair<DiscuzForm, String> {
        require(threadId.toLongOrNull()?.let { it > 0 } == true &&
            forumId.toLongOrNull()?.let { it > 0 } == true &&
            (quoteId == null || quoteId.toLongOrNull()?.let { it > 0 } == true)) {
            "回复目标已失效，请重新打开主题"
        }
        val quote = quoteId?.let { "&repquote=$it" }.orEmpty()
        val url = "https://bbs.yamibo.com/forum.php?mod=post&action=reply&fid=$forumId&tid=$threadId$quote&mobile=no"
        val (html, loadedUrl) = replyFormFetcher(url, threadReferer(threadId))
        val loaded = loadedUrl.toHttpUrlOrNull()
        check(loaded?.scheme == "https" && loaded.host == "bbs.yamibo.com" && loaded.port == 443) {
            "论坛回复表单地址异常"
        }
        val form = DiscuzFormClient.parseForm(html, loadedUrl, "textarea[name=message]")
        val action = form.action.toHttpUrlOrNull()
        check(action?.scheme == "https" && action.host == "bbs.yamibo.com" && action.port == 443 &&
            action.encodedPath == "/forum.php" && action.queryParameter("mod") == "post" &&
            action.queryParameter("action") == "reply" &&
            action.queryParameter("tid") == threadId && action.queryParameter("fid") == forumId &&
            !form["formhash"].isNullOrBlank()) {
            "论坛未提供有效的原生回复表单"
        }
        check(form["repquote"].isNullOrBlank() || form["repquote"] == quoteId) {
            "引用目标已变化，请重新打开回复框"
        }
        return form to loadedUrl
    }

    fun loadReplyImageTicket(threadId: String, forumId: String, quoteId: String?): UploadTicket {
        val account = replyAccountUidProvider()
        check(account.isNotBlank()) { "请先登录论坛" }
        val (form, _) = loadDesktopReplyForm(threadId, forumId, quoteId)
        return form.uploadTicket?.takeIf { it.uid == account && it.uid == replyAccountUidProvider() }
            ?: error("论坛没有为这条回复开放图片上传")
    }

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
            val (form, loadedUrl) = loadDesktopReplyForm(threadId, fid, quotePost?.id)
            check(form.uploadTicket?.uid == replyAccountUidProvider() && replyAccountUidProvider().isNotBlank()) {
                "论坛登录或上传权限已变化，请重新打开回复框"
            }
            val values = linkedMapOf<String, String?>(
                "message" to message,
                "usesig" to "1",
                "replysubmit" to "true"
            )
            attachmentFields.forEach { (k, v) -> values[k] = v }
            val filled = form.with(values)
            val (respBody, finalUrl) = replyFormSubmitter(filled.action, filled.fields, loadedUrl)
            DiscuzFormClient.requireActionSuccess(respBody, filled.action, finalUrl, isAjax = "inajax=1" in filled.action)
            errorLogger("回复电脑版表单结果（带附件）：已发表")
            invalidateThreadCache(threadId)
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
        invalidateThreadCache(threadId)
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

    private fun newThreadFormUrl(forumId: String, poll: Boolean): String {
        require(forumId.matches(Regex("[1-9][0-9]*"))) { "版块编号无效" }
        return "https://bbs.yamibo.com/forum.php?mod=post&action=newthread&fid=$forumId&mobile=no" +
            if (poll) "&special=1" else ""
    }

    suspend fun loadNewThreadForm(forumId: String, poll: Boolean = false): DiscuzForm {
        val url = newThreadFormUrl(forumId, poll)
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
        val poll = pollOptions.takeIf(List<String>::isNotEmpty)?.let {
            org.shirakawatyu.yamibo.novel.util.forum.PollDraft(
                it, maxChoices.toString(), expirationDays.toString()
            ).validate()
        }
        val form = loadedForm ?: loadNewThreadForm(forumId, poll != null)
        org.shirakawatyu.yamibo.novel.util.forum.EditorTarget(false, fid = forumId, poll = poll != null)
            .validate(form)
        val values = linkedMapOf<String, String?>(
            "subject" to cleanSubject,
            "message" to cleanMessage,
            "usesig" to "1",
            "topicsubmit" to "true"
        )
        typeId?.takeIf(String::isNotBlank)?.let { values["typeid"] = it }
        attachmentFields.forEach { (k, v) -> values[k] = v }
        val repeated = if (poll != null) {
            values["special"] = "1"
            values["tpolloption"] = "1"
            values["polloptions"] = null
            values["maxchoices"] = poll.maxChoices.toString()
            values["expiration"] = poll.expirationDays.takeIf { it > 0 }?.toString()
            poll.options.map { "polloption[]" to it }
        } else emptyList()
        val filled = form.with(values, repeated)
        val (respBody, finalUrl) = createThreadFormSubmitter(
            filled.action, filled.fields, newThreadFormUrl(forumId, poll != null)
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
        val (respBody, finalUrl) = editFormSubmitter(filled.action, filled.fields, referer)
        confirmPublication(respBody, filled.action, finalUrl, blog = false)
        invalidateThreadCache(threadId)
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
        return httpClientProvider().newCall(request).execute().use { response ->
            YamiboPostLinkUtil.extractThreadId(response.request.url.toString())
                ?: response.header("Location")?.let(YamiboPostLinkUtil::extractThreadId)
        }
    }

    /** 通过电脑版 findpost 重定向解析目标楼层所在页，不展示任何 WebView。 */
    suspend fun resolvePostPage(threadId: String, postId: String): Int {
        if (threadId.isBlank() || postId.isBlank()) return 1
        val accountKey = accountKeyProvider()
        postPageCache.getPostPageNumber(accountKey, threadId, postId)?.let { return it }
        val url = "https://bbs.yamibo.com/forum.php?mod=redirect&goto=findpost" +
            "&ptid=$threadId&pid=$postId&mobile=no"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Cookie", cookieHeaderProvider(url))
            .get()
            .build()
        return httpClientProvider().newCall(request).execute().use { response ->
            val resolved = extractPostPage(response.request.url.toString())
                ?: response.header("Location")?.let(::extractPostPage)
                ?: 1
            postPageCache.putPostPageNumber(accountKey, threadId, postId, resolved)
            resolved
        }
    }

    private companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
        const val BANNER_CACHE_MILLIS = 30L * 60L * 1000L
        const val THREAD_LIST_CACHE_MILLIS = 5L * 60L * 1000L
        const val HOME_DISK_CACHE_TTL_MILLIS = 12L * 60L * 60L * 1000L
        const val HOME_DISK_CACHE_FILE = "forum_home_cache.json"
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
    explicitPage = null,
    loadByPostId = null
)

internal suspend fun loadThreadStart(
    postId: String,
    savedPage: Int?,
    resolvePage: suspend (String) -> Int,
    loadPage: suspend (Int) -> ForumPostPage,
    explicitPage: Int?
): ForumPostPage = loadThreadStart(
    postId = postId,
    savedPage = savedPage,
    resolvePage = resolvePage,
    loadPage = loadPage,
    explicitPage = explicitPage,
    loadByPostId = null
)

internal suspend fun loadThreadStart(
    postId: String,
    savedPage: Int?,
    resolvePage: suspend (String) -> Int,
    loadPage: suspend (Int) -> ForumPostPage,
    explicitPage: Int?,
    loadByPostId: (suspend (String) -> ForumPostPage?)?
): ForumPostPage {
    val normalizedExplicitPage = explicitPage?.takeIf { it > 0 }
    if (postId.isBlank()) return loadPage(normalizedExplicitPage ?: 1)
    val hintPage = normalizedExplicitPage ?: savedPage?.takeIf { it > 0 }
    if (hintPage == null) {
        if (loadByPostId != null) {
            loadByPostId(postId)?.let { return it }
        }
        return loadPage(resolvePage(postId))
    }
    val saved = try {
        loadPage(hintPage)
    } catch (e: ForumVerificationRequiredException) {
        throw e
    } catch (e: IOException) {
        if (hintPage == 1) throw e
        null
    }
    if (saved != null && saved.posts.any { it.id == postId }) return saved
    if (loadByPostId != null) {
        try {
            loadByPostId(postId)?.let { return it }
        } catch (e: IOException) {
            if (saved != null) return saved
            throw e
        }
    }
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
