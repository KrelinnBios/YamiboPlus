package org.shirakawatyu.yamibo.novel.ui.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import org.shirakawatyu.yamibo.novel.util.forum.ForumImageUploader
import org.shirakawatyu.yamibo.novel.util.forum.UploadedImage
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPoll
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRatePopout
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.repository.loadThreadStart
import org.shirakawatyu.yamibo.novel.ui.state.ForumSort
import org.shirakawatyu.yamibo.novel.ui.state.ForumState
import org.shirakawatyu.yamibo.novel.ui.state.ForumThreadState
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.browser.ForumVerificationRequiredException
import org.shirakawatyu.yamibo.novel.util.favorite.FavoriteAddUtil
import org.shirakawatyu.yamibo.novel.util.history.HistoryUtil
import java.io.IOException

class ForumVM(
    private val repository: ForumRepository = ForumRepository()
) : ViewModel() {
    private data class LoadTarget(
        val forumId: String?,
        val page: Int,
        val sortBy: ForumSort,
        val filterType: String?
    )

    private val _uiState = MutableStateFlow(ForumState())
    val uiState = _uiState.asStateFlow()
    private var requestVersion = 0L
    private var listJob: Job? = null
    private var favoriteForumsJob: Job? = null
    private var bannersJob: Job? = null
    private var inFlightTarget: LoadTarget? = null

    init {
        refresh()
        viewModelScope.launch {
            GlobalData.languageMode.drop(1).collect { mode ->
                retranslateState(mode)
            }
        }
    }

    private suspend fun retranslateState(mode: String) {
        val snapshot = _uiState.value
        if (snapshot.categories.isEmpty() && snapshot.selectedForum == null && snapshot.threads.isEmpty()) {
            return
        }
        val fields = linkedSetOf<String>()
        fun collectBoard(board: ForumBoard) {
            fields += board.name
            if (board.description.isNotBlank()) fields += board.description
            board.subforums.forEach(::collectBoard)
        }
        snapshot.categories.forEach { cat ->
            fields += cat.name
            cat.forums.forEach(::collectBoard)
        }
        snapshot.selectedForum?.let(::collectBoard)
        snapshot.threads.forEach { thread ->
            fields += thread.subject
            fields += thread.authorName
            if (thread.createdAt.isNotBlank()) fields += thread.createdAt
            if (thread.lastPostAt.isNotBlank()) fields += thread.lastPostAt
            if (thread.lastPoster.isNotBlank()) fields += thread.lastPoster
            thread.typeName?.let { fields += it }
        }
        snapshot.availableTypes.values.forEach { fields += it }
        val normalized = LanguageModeUtil.normalize(mode)
        LanguageModeUtil.setDisplayMode(normalized)
        val translations = withContext(Dispatchers.Default) {
            LanguageModeUtil.displayLabels(fields)
        }
        fun tr(value: String): String = translations[value] ?: LanguageModeUtil.displayText(value)
        fun translateBoard(board: ForumBoard): ForumBoard = board.copy(
            name = tr(board.name),
            description = if (board.description.isBlank()) board.description else tr(board.description),
            subforums = board.subforums.map(::translateBoard)
        )
        _uiState.update { state ->
            state.copy(
                categories = state.categories.map { cat ->
                    val name = if (cat.id == FAVORITE_FORUMS_CATEGORY_ID) {
                        LanguageModeUtil.uiText("我收藏的版块")
                    } else {
                        tr(cat.name)
                    }
                    cat.copy(name = name, forums = cat.forums.map(::translateBoard))
                },
                selectedForum = state.selectedForum?.let(::translateBoard),
                threads = state.threads.map { thread ->
                    thread.copy(
                        subject = tr(thread.subject),
                        authorName = tr(thread.authorName),
                        createdAt = if (thread.createdAt.isBlank()) thread.createdAt else tr(thread.createdAt),
                        lastPostAt = if (thread.lastPostAt.isBlank()) thread.lastPostAt else tr(thread.lastPostAt),
                        lastPoster = if (thread.lastPoster.isBlank()) thread.lastPoster else tr(thread.lastPoster),
                        typeName = thread.typeName?.let(::tr)
                    )
                },
                availableTypes = state.availableTypes.mapValues { (_, name) -> tr(name) }
            )
        }
    }

    fun openForum(forum: ForumBoard) {
        if (_uiState.value.selectedForum?.id == forum.id) return
        val q = ForumSort.LAST_REPLY.resolveQuery(null)
        val cached = repository.getCachedThreads(forum.id, 1, q.orderBy, q.filter, q.typeId, q.digest)
        _uiState.update { state ->
            val reset = state.forBoard(forum)
            if (cached == null) {
                reset
            } else {
                reset.copy(
                    selectedForum = cached.forum.copy(
                        headImageUrl = cached.forum.headImageUrl ?: forum.headImageUrl,
                        todayPostCount = cached.forum.todayPostCount,
                        rank = cached.forum.rank ?: forum.rank
                    ),
                    threads = cached.threads.distinctBy { it.id },
                    page = cached.page,
                    totalPages = cached.totalPages,
                    hasMore = cached.hasMore,
                    availableTypes = cached.availableTypes
                )
            }
        }
        if (cached == null) {
            refreshPage(1, showLoading = true)
        }
    }

    fun showForumIndex() {
        requestVersion++
        inFlightTarget = null
        listJob?.cancel()
        _uiState.update { it.forBoard(null) }
        if (_uiState.value.categories.isEmpty()) refresh()
        else if (_uiState.value.banners.isEmpty()) refreshBanners()
    }

    fun setSort(sort: ForumSort) {
        val state = _uiState.value
        if (state.sortBy == sort) return
        val forum = state.selectedForum
        val q = sort.resolveQuery(state.filterType)
        val cached = forum?.let {
            repository.getCachedThreads(it.id, 1, q.orderBy, q.filter, q.typeId, q.digest)
        }
        _uiState.update {
            if (cached != null) {
                it.copy(
                    sortBy = sort,
                    threads = cached.threads.distinctBy { thread -> thread.id },
                    page = cached.page,
                    totalPages = cached.totalPages,
                    hasMore = cached.hasMore,
                    availableTypes = cached.availableTypes.ifEmpty { it.availableTypes },
                    error = null,
                    isLoading = false
                )
            } else {
                it.copy(sortBy = sort, threads = emptyList(), page = 1, error = null)
            }
        }
        if (cached == null) {
            refreshPage(1, showLoading = true)
        }
    }

    fun setFilterType(typeId: String?) {
        val state = _uiState.value
        if (state.filterType == typeId) return
        val forum = state.selectedForum
        val q = state.sortBy.resolveQuery(typeId)
        val cached = forum?.let {
            repository.getCachedThreads(it.id, 1, q.orderBy, q.filter, q.typeId, q.digest)
        }
        _uiState.update {
            if (cached != null) {
                it.copy(
                    filterType = typeId,
                    threads = cached.threads.distinctBy { thread -> thread.id },
                    page = cached.page,
                    totalPages = cached.totalPages,
                    hasMore = cached.hasMore,
                    error = null,
                    isLoading = false
                )
            } else {
                it.copy(filterType = typeId, threads = emptyList(), page = 1, error = null)
            }
        }
        if (cached == null) {
            refreshPage(1, showLoading = true)
        }
    }

    /**
     * 判断板块当前是否已收藏（以首页「我收藏的版块」分类为数据源）
     */
    fun isForumFavorited(forumId: String): Boolean {
        return _uiState.value.categories
            .firstOrNull { it.id == FAVORITE_FORUMS_CATEGORY_ID }
            ?.forums?.any { it.id == forumId } == true
    }

    /**
     * 收藏/取消收藏板块。远端操作成功后直接更新本地 categories 中
     * 「我收藏的版块」分类，菜单与收藏板块列表随之自动刷新，无需重新拉取首页。
     */
    fun toggleForumFavorite(
        forum: ForumBoard,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        if (GlobalData.currentUid.isBlank()) {
            onResult(false, "请先登录后再收藏")
            return
        }
        val wasFavorited = isForumFavorited(forum.id)
        viewModelScope.launch(Dispatchers.IO) {
            val success = if (wasFavorited) {
                FavoriteAddUtil.removeForumFavorite(forum.id)
            } else {
                FavoriteAddUtil.addForumFavorite(forum.id)
            }
            if (success) {
                _uiState.update { state ->
                    state.copy(categories = updateFavoriteCategory(state.categories, forum, wasFavorited))
                }
            }
            val message = when {
                !success && wasFavorited -> "取消收藏失败，请稍后重试"
                !success -> "收藏失败，请稍后重试"
                wasFavorited -> "已取消收藏"
                else -> "已收藏本版"
            }
            withContext(Dispatchers.Main) { onResult(success, message) }
        }
    }

    /**
     * 远端操作成功后同步「我收藏的版块」分类：取消时移除板块，收藏时插入到分类首位。
     */
    private fun updateFavoriteCategory(
        categories: List<ForumCategory>,
        forum: ForumBoard,
        wasFavorited: Boolean
    ): List<ForumCategory> {
        val index = categories.indexOfFirst { it.id == FAVORITE_FORUMS_CATEGORY_ID }
        if (wasFavorited) {
            if (index < 0) return categories
            val updated = categories[index].copy(
                forums = categories[index].forums.filterNot { it.id == forum.id }
            )
            return if (updated.forums.isEmpty()) {
                categories.filterIndexed { i, _ -> i != index }
            } else {
                categories.toMutableList().apply { set(index, updated) }
            }
        }
        val favoriteCategory = ForumCategory(
            id = FAVORITE_FORUMS_CATEGORY_ID,
            name = "我收藏的版块",
            forums = listOf(forum)
        )
        return if (index < 0) {
            listOf(favoriteCategory) + categories
        } else {
            val updated = categories[index].copy(
                forums = (listOf(forum) + categories[index].forums).distinctBy { it.id }
            )
            categories.toMutableList().apply { set(index, updated) }
        }
    }

    companion object {
        /** 与 [org.shirakawatyu.yamibo.novel.repository.ForumRepository] 生成的收藏板块分类 ID 保持一致 */
        private const val FAVORITE_FORUMS_CATEGORY_ID = "favorite-forums"
    }

    fun openLinkedBoard(fid: String, page: Int) {
        _uiState.update { it.forBoard(ForumBoard(fid, "论坛")).copy(page = page) }
        refreshPage(page)
    }

    fun refresh() {
        val current = _uiState.value
        if (current.selectedForum != null && current.error == null && current.sortBy != ForumSort.LAST_REPLY) {
            _uiState.update { it.copy(sortBy = ForumSort.LAST_REPLY, page = 1) }
        }
        val targetPage = if (current.error != null && current.threads.isEmpty()) current.page else 1
        refreshPage(targetPage, forceRefresh = true)
    }

    fun refreshAfterEditor() = refreshPage(_uiState.value.page, forceRefresh = true)

    private fun refreshPage(page: Int, showLoading: Boolean = true, forceRefresh: Boolean = false) {
        val state = _uiState.value
        val selectedForum = state.selectedForum
        val target = LoadTarget(selectedForum?.id, page, state.sortBy, state.filterType)
        // 同目标已在加载中则直接复用在途请求，避免网络波动时取消重发并叠加请求量。
        if (!forceRefresh && listJob?.isActive == true && inFlightTarget == target) return
        inFlightTarget = target
        val version = ++requestVersion
        val cachedHome = if (selectedForum == null && state.categories.isEmpty()) {
            repository.getCachedForumIndex()
        } else {
            null
        }
        _uiState.update {
            if (cachedHome != null && cachedHome.categories.isNotEmpty()) {
                it.copy(
                    categories = cachedHome.categories,
                    isLoading = false,
                    isLoadingMore = false,
                    error = null
                )
            } else {
                it.copy(isLoading = showLoading, isLoadingMore = false, error = null)
            }
        }
        if (selectedForum == null) {
            refreshBanners()
            refreshFavoriteForums(version)
        } else {
            favoriteForumsJob?.cancel()
        }
        listJob?.cancel()
        val query = state.sortBy.resolveQuery(state.filterType)
        listJob = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (selectedForum == null) {
                        repository.getForumIndexCore()
                    } else {
                        repository.getThreads(
                            forumId = selectedForum.id,
                            page = page,
                            orderBy = query.orderBy,
                            filter = query.filter,
                            typeId = query.typeId,
                            digest = query.digest,
                            forceRefresh = forceRefresh
                        )
                    }
                }
            }.onSuccess { result ->
                if (version != requestVersion) return@onSuccess
                inFlightTarget = null
                _uiState.update { state ->
                    when (result) {
                        is org.shirakawatyu.yamibo.novel.bean.forum.ForumIndex -> state.copy(
                            categories = result.categories,
                            isLoading = false,
                            error = null
                        )
                        is org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadPage -> state.copy(
                            selectedForum = result.forum.copy(
                                headImageUrl = result.forum.headImageUrl ?: state.selectedForum?.headImageUrl,
                                todayPostCount = result.forum.todayPostCount,
                                rank = result.forum.rank ?: state.selectedForum?.rank
                            ),
                            threads = result.threads.distinctBy { it.id },
                            page = result.page,
                            totalPages = result.totalPages,
                            hasMore = result.hasMore,
                            isLoading = false,
                            error = null,
                            availableTypes = result.availableTypes
                        )
                        else -> state.copy(isLoading = false)
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (version != requestVersion) return@onFailure
                inFlightTarget = null
                _uiState.update {
                    it.copy(isLoading = false, error = friendlyError(error))
                }
            }
        }
    }

    private fun refreshFavoriteForums(version: Long) {
        favoriteForumsJob?.cancel()
        favoriteForumsJob = viewModelScope.launch {
            val favorites = runCatching {
                withContext(Dispatchers.IO) { repository.getFavoriteForums() }
            }.getOrNull().orEmpty()
            if (favorites.isEmpty() || version != requestVersion) return@launch
            _uiState.update { state ->
                if (state.selectedForum != null || state.categories.isEmpty()) return@update state
                val merged = repository.mergeFavoriteForums(
                    org.shirakawatyu.yamibo.novel.bean.forum.ForumIndex(state.categories),
                    favorites
                )
                repository.cacheForumIndex(merged)
                state.copy(categories = merged.categories)
            }
        }
    }

    private fun refreshBanners() {
        if (bannersJob?.isActive == true) return
        // The home carousel must not depend on the thread-list request version.
        bannersJob = viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.getForumBanners() } }.onSuccess { banners ->
                if (banners.isNotEmpty()) {
                    _uiState.update { it.copy(banners = banners) }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                AppErrorLog.record("首页头图获取失败：${error.message}")
            }
        }
    }

    fun goToPage(targetPage: Int) {
        val state = _uiState.value
        val forum = state.selectedForum ?: return
        val page = targetPage.coerceIn(1, state.totalPages.coerceAtLeast(1))
        if (state.isLoading || (page == state.page && state.threads.isNotEmpty())) return
        val query = state.sortBy.resolveQuery(state.filterType)
        val cached = repository.getCachedThreads(
            forum.id, page, query.orderBy, query.filter, query.typeId, query.digest
        )
        if (cached != null) {
            listJob?.cancel()
            _uiState.update {
                it.copy(
                    selectedForum = cached.forum.copy(
                        headImageUrl = cached.forum.headImageUrl ?: forum.headImageUrl,
                        todayPostCount = cached.forum.todayPostCount.takeIf { count -> count > 0 }
                            ?: forum.todayPostCount,
                        rank = cached.forum.rank ?: forum.rank
                    ),
                    threads = cached.threads.distinctBy { thread -> thread.id },
                    page = cached.page,
                    totalPages = cached.totalPages,
                    hasMore = cached.hasMore,
                    isLoading = false,
                    error = null
                )
            }
            return
        }
        val version = ++requestVersion
        _uiState.update { it.copy(isLoading = true, isLoadingMore = false, error = null) }
        listJob?.cancel()
        listJob = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.getThreads(
                        forumId = forum.id,
                        page = page,
                        orderBy = query.orderBy,
                        filter = query.filter,
                        typeId = query.typeId,
                        digest = query.digest
                    )
                }
            }.onSuccess { result ->
                if (version != requestVersion || _uiState.value.selectedForum?.id != forum.id) return@onSuccess
                _uiState.update {
                    it.copy(
                        selectedForum = result.forum.copy(
                            headImageUrl = result.forum.headImageUrl ?: forum.headImageUrl,
                            todayPostCount = result.forum.todayPostCount.takeIf { count -> count > 0 }
                                ?: forum.todayPostCount,
                            rank = result.forum.rank ?: forum.rank
                        ),
                        threads = result.threads.distinctBy { thread -> thread.id },
                        page = result.page,
                        totalPages = result.totalPages,
                        hasMore = result.hasMore,
                        isLoading = false
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (version != requestVersion) return@onFailure
                _uiState.update { it.copy(isLoading = false, error = friendlyError(error)) }
            }
        }
    }
    private fun friendlyError(error: Throwable): String {
        AppErrorLog.record("论坛错误：${error.message}")
        if (error is IOException) return "网络不太稳定，下拉重试一下"
        return translateDiscuzError(error.message?.takeIf(String::isNotBlank) ?: "论坛加载失败")
    }
}

private val discuzErrorTranslations = mapOf(
    "viewperm_none_nopermission" to "查无此区，此区已关闭",
    "group_nopermission" to "抱歉，您无权访问",
    "forum_nopermission" to "查无此区，此区已关闭",
)

private fun translateDiscuzError(raw: String): String {
    if (!raw.startsWith("mobile:")) return raw
    val code = raw.removePrefix("mobile:").trim()
    return discuzErrorTranslations[code] ?: raw
}
internal const val FORUM_MIN_REPLY_CHARS = 21

internal suspend fun executeReplySubmission(
    repository: ForumRepository,
    draftStore: ReplyDraftStore,
    threadId: String,
    forumId: String,
    message: String,
    quotePost: ForumPost?,
    attachments: List<UploadedImage> = emptyList()
): Result<String> {
    if (quotePost == null && message.trim().length < FORUM_MIN_REPLY_CHARS) {
        return Result.failure(
            IllegalArgumentException("回复内容至少需要 $FORUM_MIN_REPLY_CHARS 个字符（当前 ${message.trim().length} 个）")
        )
    }
    val submittedRevision = draftStore.revision(threadId, quotePost?.id)
    return runCatching {
        repository.replyThread(
            threadId = threadId,
            forumId = forumId,
            message = if (attachments.isEmpty()) message else message + "\n\n" +
                attachments.joinToString("\n") { it.code },
            quotePost = quotePost,
            attachmentFields = attachments.flatMap { it.formFields.entries }.associate { it.key to it.value }
        )
    }.onSuccess {
        draftStore.clearIfRevisionMatches(threadId, quotePost?.id, submittedRevision)
    }
}

class ForumThreadVM(
    private val threadId: String,
    private val initialPostId: String = "",
    private val initialPage: Int = 0,
    private val repository: ForumRepository = ForumRepository(),
    private val draftStore: ReplyDraftStore = ReplyDraftStore.shared
) : ViewModel() {
    private val _uiState = MutableStateFlow(ForumThreadState())
    val uiState = _uiState.asStateFlow()
    private var requestVersion = 0L
    private var retryRead: () -> Unit = ::refresh

    fun getReplyDraft(quotePostId: String?): String = draftStore.get(threadId, quotePostId)

    fun updateReplyDraft(quotePostId: String?, text: String) {
        draftStore.update(threadId, quotePostId, text)
    }

    fun clearReplyDraft(quotePostId: String?) = draftStore.clear(threadId, quotePostId)

    fun retryFailedLoad() {
        val state = _uiState.value
        if (state.error != null && !state.isLoading && !state.isLoadingMore) retryRead()
    }

    init {
        if (!tryRestoreInitialFromCache()) {
            loadInitialPage(forceRefresh = false)
        }
        viewModelScope.launch {
            GlobalData.languageMode.drop(1).collect { mode ->
                retranslateThreadState(mode)
            }
        }
    }

    private fun tryRestoreInitialFromCache(): Boolean {
        val explicitPage = initialPage.takeIf { it > 0 }
        if (explicitPage == null && initialPostId.isBlank()) return false
        val targetPage = explicitPage
            ?: repository.getCachedPostPageNumber(threadId, initialPostId)
            ?: return false
        val cached = repository.getCachedPostPage(
            threadId = threadId,
            page = targetPage,
            authorId = null,
            reverseOrder = _uiState.value.reverseOrder
        ) ?: return false
        if (initialPostId.isNotBlank() && cached.posts.none { it.id == initialPostId }) {
            return false
        }
        _uiState.update {
            it.copy(
                thread = cached.thread,
                initialPostId = initialPostId,
                posts = cached.posts.distinctBy { post -> post.id },
                page = cached.page,
                totalPages = cached.totalPages,
                hasMore = cached.hasMore,
                isLoading = false,
                verificationUrl = null,
                threadHtml = cached.html
            )
        }
        return true
    }

    private suspend fun retranslateThreadState(mode: String) {
        val snapshot = _uiState.value
        if (snapshot.thread == null && snapshot.posts.isEmpty()) return
        val fields = linkedSetOf<String>()
        fun collectBlock(block: ForumPostBlock) {
            when (block) {
                is ForumPostBlock.Text -> block.parts.forEach { if (it.text.isNotBlank()) fields += it.text }
                is ForumPostBlock.Image -> if (block.description.isNotBlank()) fields += block.description
                is ForumPostBlock.Quote -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Collapse -> {
                    if (block.title.isNotBlank()) fields += block.title
                    block.blocks.forEach(::collectBlock)
                }
                is ForumPostBlock.Locked -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Notice -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Code, is ForumPostBlock.Media -> Unit
            }
        }
        snapshot.thread?.let { thread ->
            fields += thread.subject
            if (thread.forumName.isNotBlank()) fields += thread.forumName
            fields += thread.author.name
            if (thread.lastPoster.isNotBlank()) fields += thread.lastPoster
        }
        snapshot.posts.forEach { post ->
            fields += post.author.name
            if (post.createdAt.isNotBlank()) fields += post.createdAt
            post.blocks.forEach(::collectBlock)
            post.poll?.let { poll ->
                fields += poll.typeText
                poll.remainingText?.let { fields += it }
                poll.statusText?.let { fields += it }
                poll.options.forEach { fields += it.text }
            }
            post.ratingSummary?.let { summary ->
                if (summary.participantText.isNotBlank()) fields += summary.participantText
                if (summary.scoreText.isNotBlank()) fields += summary.scoreText
                summary.ratings.forEach { rating ->
                    if (rating.userName.isNotBlank()) fields += rating.userName
                    if (rating.reason.isNotBlank()) fields += rating.reason
                }
            }
            post.comments.forEach { comment ->
                fields += comment.authorName
                if (comment.createdAt.isBlank().not()) fields += comment.createdAt
                if (comment.message.isNotBlank()) fields += comment.message
            }
        }
        val normalized = LanguageModeUtil.normalize(mode)
        LanguageModeUtil.setDisplayMode(normalized)
        val translations = withContext(Dispatchers.Default) {
            LanguageModeUtil.displayLabels(fields)
        }
        fun tr(value: String): String = translations[value] ?: LanguageModeUtil.displayText(value)
        fun translateBlock(block: ForumPostBlock): ForumPostBlock = when (block) {
            is ForumPostBlock.Text -> block.copy(
                parts = block.parts.map { part ->
                    if (part.text.isBlank()) part else part.copy(text = tr(part.text))
                }
            )
            is ForumPostBlock.Image -> if (block.description.isBlank()) block else block.copy(description = tr(block.description))
            is ForumPostBlock.Quote -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Collapse -> block.copy(
                title = if (block.title.isBlank()) block.title else tr(block.title),
                blocks = block.blocks.map(::translateBlock)
            )
            is ForumPostBlock.Locked -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Notice -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Code, is ForumPostBlock.Media -> block
        }
        _uiState.update { state ->
            state.copy(
                thread = state.thread?.let { t ->
                    t.copy(
                        subject = tr(t.subject),
                        forumName = if (t.forumName.isBlank()) t.forumName else tr(t.forumName),
                        author = t.author.copy(name = tr(t.author.name)),
                        lastPoster = if (t.lastPoster.isBlank()) t.lastPoster else tr(t.lastPoster)
                    )
                },
                posts = state.posts.map { post ->
                    post.copy(
                        author = post.author.copy(name = tr(post.author.name)),
                        createdAt = if (post.createdAt.isBlank()) post.createdAt else tr(post.createdAt),
                        blocks = post.blocks.map(::translateBlock),
                        poll = post.poll?.let { poll ->
                            poll.copy(
                                typeText = tr(poll.typeText),
                                remainingText = poll.remainingText?.let(::tr),
                                statusText = poll.statusText?.let(::tr),
                                options = poll.options.map { it.copy(text = tr(it.text)) }
                            )
                        },
                        ratingSummary = post.ratingSummary?.let { summary ->
                            summary.copy(
                                participantText = if (summary.participantText.isBlank()) summary.participantText else tr(summary.participantText),
                                scoreText = if (summary.scoreText.isBlank()) summary.scoreText else tr(summary.scoreText),
                                ratings = summary.ratings.map { rating ->
                                    rating.copy(
                                        userName = if (rating.userName.isBlank()) rating.userName else tr(rating.userName),
                                        reason = if (rating.reason.isBlank()) rating.reason else tr(rating.reason)
                                    )
                                }
                            )
                        },
                        comments = post.comments.map { comment ->
                            comment.copy(
                                authorName = tr(comment.authorName),
                                createdAt = if (comment.createdAt.isBlank()) comment.createdAt else tr(comment.createdAt),
                                message = if (comment.message.isBlank()) comment.message else tr(comment.message)
                            )
                        }
                    )
                }
            )
        }
    }

    private fun loadInitialPage(forceRefresh: Boolean = false) {
        val version = ++requestVersion
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                verificationUrl = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val explicitPage = initialPage.takeIf { it > 0 }
            val reverseOrder = _uiState.value.reverseOrder
            val saved = if (explicitPage == null) {
                HistoryUtil.getEntry(repository.threadReferer(threadId))
            } else null
            val postId = initialPostId.ifBlank { saved?.lastPostId.orEmpty() }
            val savedPage = when {
                forceRefresh || reverseOrder || explicitPage != null -> null
                initialPostId.isBlank() -> saved?.lastPage
                else -> repository.getCachedPostPageNumber(threadId, postId)
                    ?: saved?.takeIf { it.lastPostId == postId && it.lastPage > 0 }?.lastPage
            }
            runCatching {
                loadThreadStart(
                    postId = postId,
                    savedPage = savedPage,
                    resolvePage = { repository.resolvePostPage(threadId, it) },
                    loadPage = {
                        repository.getPosts(
                            threadId = threadId,
                            page = it,
                            reverseOrder = reverseOrder,
                            forceRefresh = forceRefresh
                        )
                    },
                    explicitPage = explicitPage,
                    loadByPostId = if (!reverseOrder && !forceRefresh) {
                        { pid -> repository.loadPostPageByFindPost(threadId, pid, reverseOrder) }
                    } else null
                )
            }.onSuccess { result ->
                if (version != requestVersion) return@onSuccess
                _uiState.update {
                    it.copy(
                        thread = result.thread,
                        initialPostId = postId,
                        posts = result.posts.distinctBy { post -> post.id },
                        page = result.page,
                        totalPages = result.totalPages,
                        hasMore = result.hasMore,
                        isLoading = false,
                        verificationUrl = null,
                        threadHtml = result.html
                    )
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (version != requestVersion) return@onFailure
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = threadError(error),
                        verificationUrl = verificationUrl(error)
                    )
                }
            }
        }
    }

    fun refresh() {
        // 首次定位失败或完成网页验证后，重试仍应打开原来的楼层。
        retryRead = ::refresh
        repository.invalidateThreadCache(threadId)
        if (_uiState.value.thread == null) {
            loadInitialPage(forceRefresh = true)
            return
        }
        val version = ++requestVersion
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                verificationUrl = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value
            val authorId = current.takeIf { it.onlyOriginalPoster }?.thread?.author?.id
            runCatching {
                repository.getPosts(
                    threadId = threadId,
                    page = current.page,
                    authorId = authorId,
                    reverseOrder = current.reverseOrder,
                    forceRefresh = true
                )
            }
                .onSuccess { result ->
                    if (version != requestVersion) return@onSuccess
                    _uiState.update {
                        it.copy(
                            thread = result.thread,
                            posts = result.posts,
                            page = result.page,
                            totalPages = result.totalPages,
                            hasMore = result.hasMore,
                            isLoading = false,
                            verificationUrl = null,
                            threadHtml = result.html
                        )
                    }
                }
                .onFailure { error ->
                    if (version != requestVersion) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = threadError(error),
                            verificationUrl = verificationUrl(error)
                        )
                    }
                }
        }
    }

    fun toggleOriginalPosterOnly() {
        val state = _uiState.value
        if (state.thread?.author?.id.isNullOrBlank()) return
        _uiState.update { it.copy(onlyOriginalPoster = !it.onlyOriginalPoster, page = 1) }
        refresh()
    }

    fun toggleReverseOrder() {
        _uiState.update { it.copy(reverseOrder = !it.reverseOrder, page = 1) }
        refresh()
    }

    fun goToPage(targetPage: Int) = loadPage(targetPage, force = false)

    internal suspend fun loadReplyPinForm(post: ForumPost): org.shirakawatyu.yamibo.novel.util.forum.ForumReplyPinForm {
        val thread = _uiState.value.thread
        require(!post.isOriginalPost && post.threadId == threadId) { "只能置顶当前主题的回复" }
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.loadReplyPinForm(threadId, thread?.forumId.orEmpty(), post.id, thread?.author?.id.orEmpty())
        }
    }

    internal suspend fun submitReplyPin(form: org.shirakawatyu.yamibo.novel.util.forum.ForumReplyPinForm, pin: Boolean) {
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.submitReplyPin(form, pin)
            repository.invalidateThreadCache(threadId)
        }
        reloadEditedPage()
    }

    fun reloadEditedPage() = loadPage(_uiState.value.page, force = true)

    private fun loadPage(targetPage: Int, force: Boolean) {
        val state = _uiState.value
        val page = targetPage.coerceIn(1, state.totalPages.coerceAtLeast(1))
        if (!force && (state.isLoading || (page == state.page && state.posts.isNotEmpty()))) return
        retryRead = { loadPage(page, force) }
        val version = ++requestVersion
        _uiState.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                verificationUrl = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            val authorId = state.takeIf { it.onlyOriginalPoster }?.thread?.author?.id
            runCatching {
                repository.getPosts(threadId, page, authorId, state.reverseOrder, forceRefresh = force)
            }
                .onSuccess { result ->
                    if (version != requestVersion) return@onSuccess
                    _uiState.update {
                        it.copy(
                            thread = result.thread,
                            posts = result.posts.distinctBy { post -> post.id },
                            page = result.page,
                            totalPages = result.totalPages,
                            hasMore = result.hasMore,
                            isLoading = false,
                            verificationUrl = null,
                            threadHtml = result.html
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (version != requestVersion) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = threadError(error),
                            verificationUrl = verificationUrl(error)
                        )
                    }
                }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        val nextPage = state.page + 1
        val version = requestVersion
        _uiState.update {
            it.copy(isLoadingMore = true, error = null, verificationUrl = null)
        }
        retryRead = ::loadMore
        viewModelScope.launch(Dispatchers.IO) {
            val authorId = state.takeIf { it.onlyOriginalPoster }?.thread?.author?.id
            runCatching { repository.getPosts(threadId, nextPage, authorId, state.reverseOrder) }
                .onSuccess { result ->
                    if (version != requestVersion) return@onSuccess
                    _uiState.update {
                        it.copy(
                            thread = result.thread,
                            posts = (it.posts + result.posts).distinctBy { post -> post.id },
                            page = result.page,
                            totalPages = result.totalPages,
                            hasMore = result.hasMore,
                            isLoadingMore = false,
                            verificationUrl = null,
                            threadHtml = result.html.ifBlank { it.threadHtml }
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (version != requestVersion) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            error = threadError(error),
                            verificationUrl = verificationUrl(error)
                        )
                    }
                }
        }
    }

    fun votePoll(poll: ForumPoll, optionIds: List<String>, onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.votePoll(poll, optionIds) }
                .onSuccess {
                    onResult("投票成功，正在刷新")
                    refresh()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    onResult(error.message ?: "投票失败，请稍后重试")
                }
        }
    }

    fun submitComment(post: ForumPost, message: String, onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.commentPost(post.threadId, post.id, message, post.commentForm) }
                .onSuccess {
                    onResult("点评已发表")
                    refresh()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    onResult(error.message ?: "点评失败，请稍后重试")
                }
        }
    }

    /** 拉取评分弹窗（可选分值 / 常用理由 / formhash），供评分对话框使用。 */
    fun loadRatePopout(post: ForumPost, onResult: (Result<ForumRatePopout>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            onResult(
                runCatching {
                    repository.getRatePopout(
                        threadId = post.threadId,
                        postId = post.id,
                        fallbackFormHash = post.rateForm?.formHash
                    )
                }
            )
        }
    }

    /** 拉取楼层完整评分列表，供“查看全部评分”对话框使用。 */
    fun loadAllRatings(post: ForumPost, onResult: (Result<List<ForumPostRating>>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            onResult(
                runCatching { repository.getAllRatings(post.threadId, post.id) }
            )
        }
    }

    fun submitRate(
        post: ForumPost,
        score: Int,
        reason: String,
        formHash: String?,
        onResult: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.ratePost(
                    threadId = post.threadId,
                    postId = post.id,
                    score = score,
                    reason = reason,
                    formHash = formHash ?: post.rateForm?.formHash
                )
            }
                .onSuccess {
                    onResult("评分已提交")
                    refresh()
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    onResult(error.message ?: "评分失败，请稍后重试")
                }
        }
    }

    private data class ReplyImageKey(val account: String, val session: Long, val quote: String)
    private val replyImages = mutableStateMapOf<ReplyImageKey, List<Uri>>()
    private val uploadedReplyImages = mutableMapOf<Pair<ReplyImageKey, Uri>, UploadedImage>()

    private fun replyImageKey(quoteId: String?) = ReplyImageKey(GlobalData.currentUid, GlobalData.sessionGeneration, quoteId.orEmpty())

    fun selectedReplyImages(quoteId: String?): List<Uri> = replyImages[replyImageKey(quoteId)].orEmpty()

    fun addReplyImages(quoteId: String?, uris: List<Uri>) {
        val key = replyImageKey(quoteId)
        if (key.account.isBlank()) return
        replyImages[key] = (replyImages[key].orEmpty() + uris.filter { it.scheme == "content" })
            .distinct().take(4)
    }

    fun removeReplyImage(quoteId: String?, uri: Uri) {
        val key = replyImageKey(quoteId)
        replyImages[key] = replyImages[key].orEmpty() - uri
        synchronized(uploadedReplyImages) { uploadedReplyImages.remove(key to uri) }
    }

    fun clearReplyImages(quoteId: String?) {
        val key = replyImageKey(quoteId)
        replyImages.remove(key)
        synchronized(uploadedReplyImages) { uploadedReplyImages.keys.removeAll { it.first == key } }
    }

    fun submitReply(
        message: String,
        quotePost: ForumPost?,
        context: Context,
        onResult: (Boolean, String) -> Unit
    ) {
        if (quotePost == null && message.trim().length < MIN_REPLY_CHARS) {
            onResult(false, "回复内容至少需要 $MIN_REPLY_CHARS 个字符，当前 ${message.trim().length} 个")
            return
        }
        val forumId = _uiState.value.thread?.forumId.orEmpty()
        val imageKey = replyImageKey(quotePost?.id)
        val selectedImages = replyImages[imageKey].orEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val attachments = if (selectedImages.isEmpty()) {
                    emptyList()
                } else {
                    val ticket = repository.loadReplyImageTicket(threadId, forumId, quotePost?.id)
                    check(ticket.uid == imageKey.account) { "论坛登录已变化，请重新打开回复框" }
                    selectedImages.map { uri ->
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        check(GlobalData.currentUid == imageKey.account && GlobalData.sessionGeneration == imageKey.session) {
                            "论坛登录已变化，请重新打开回复框"
                        }
                        val key = imageKey to uri
                        synchronized(uploadedReplyImages) { uploadedReplyImages[key] }
                            ?: ForumImageUploader.uploadThreadAttachment(
                                ticket, ForumImageUploader.prepareImage(context.applicationContext, uri)
                            ).also { image -> synchronized(uploadedReplyImages) { uploadedReplyImages[key] = image } }
                    }
                }
                check(GlobalData.currentUid == imageKey.account && GlobalData.sessionGeneration == imageKey.session) {
                    "论坛登录已变化，请重新打开回复框"
                }
                executeReplySubmission(repository, draftStore, threadId, forumId, message, quotePost, attachments)
                    .getOrThrow()
            }
            result.onSuccess {
                withContext(Dispatchers.Main) {
                    replyImages.remove(imageKey)
                    synchronized(uploadedReplyImages) { uploadedReplyImages.keys.removeAll { key -> key.first == imageKey } }
                    onResult(true, it)
                    refreshToLastPage()
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                withContext(Dispatchers.Main) { onResult(false, error.message ?: "回复失败，请稍后再试") }
            }
        }
    }
    /**
     * 回复成功后新楼层位于主题末页，直接跳到末页展示，避免回到首页看不到刚发的回复。
     */
    fun refreshToLastPage() {
        retryRead = ::refreshToLastPage
        val version = ++requestVersion
        _uiState.update {
            it.copy(isLoading = true, isLoadingMore = false, error = null, verificationUrl = null)
        }
        viewModelScope.launch(Dispatchers.IO) {
            val current = _uiState.value
            val authorId = current.takeIf { it.onlyOriginalPoster }?.thread?.author?.id
            val targetPage = if (current.reverseOrder) 1 else null
            runCatching { repository.getPosts(threadId, 1, authorId, current.reverseOrder) }
                .onSuccess { firstPage ->
                    if (version != requestVersion) return@onSuccess
                    val lastPage = targetPage ?: firstPage.totalPages.coerceAtLeast(1)
                    if (lastPage <= 1) {
                        _uiState.update {
                            it.copy(
                                thread = firstPage.thread,
                                posts = firstPage.posts,
                                page = 1,
                                totalPages = firstPage.totalPages,
                                hasMore = firstPage.hasMore,
                                isLoading = false,
                                verificationUrl = null,
                                threadHtml = firstPage.html
                            )
                        }
                    } else {
                        runCatching { repository.getPosts(threadId, lastPage, authorId, current.reverseOrder) }
                            .onSuccess { last ->
                                if (version != requestVersion) return@onSuccess
                                _uiState.update {
                                    it.copy(
                                        thread = last.thread,
                                        posts = last.posts.distinctBy { post -> post.id },
                                        page = last.page,
                                        totalPages = last.totalPages,
                                        hasMore = last.hasMore,
                                        isLoading = false,
                                        verificationUrl = null,
                                        threadHtml = last.html.ifBlank { it.threadHtml }
                                    )
                                }
                            }
                            .onFailure { error ->
                                if (error is CancellationException) throw error
                                if (version != requestVersion) return@onFailure
                                _uiState.update {
                                    it.copy(isLoading = false, error = threadError(error), verificationUrl = verificationUrl(error))
                                }
                            }
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    if (version != requestVersion) return@onFailure
                    _uiState.update {
                        it.copy(isLoading = false, error = threadError(error), verificationUrl = verificationUrl(error))
                    }
                }
        }
    }

    private fun threadError(error: Throwable): String {
        AppErrorLog.record("帖子错误：${error.message}")
        if (error is ForumVerificationRequiredException) {
            return "论坛要求完成网页验证，验证后将自动重新加载原生页面"
        }
        return if (error is IOException) "网络不太稳定，下拉重试一下"
        else translateDiscuzError(error.message?.takeIf(String::isNotBlank) ?: "主题加载失败")
    }

    private fun verificationUrl(error: Throwable): String? =
        (error as? ForumVerificationRequiredException)?.targetUrl

    companion object {
        /** Discuz 回复最短字数（与论坛 minpostsize 默认一致，服务端仍会兜底校验）。 */
        private const val MIN_REPLY_CHARS = FORUM_MIN_REPLY_CHARS

        fun factory(
            threadId: String,
            initialPostId: String = "",
            initialPage: Int = 0
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ForumThreadVM(
                        threadId = threadId,
                        initialPostId = initialPostId,
                        initialPage = initialPage,
                        repository = ForumRepository()
                    ) as T
            }
    }
}
