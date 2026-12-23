package org.shirakawatyu.yamibo.novel.ui.vm

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.shirakawatyu.yamibo.novel.bean.space.ReplyCursor
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.bean.space.BlogBatchOperation
import org.shirakawatyu.yamibo.novel.bean.space.SpaceCategory
import org.shirakawatyu.yamibo.novel.bean.space.SpaceFriendFilter
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository

class SpaceListVM(
    private val uid: String = "",
    private val repository: SpaceRepository = SpaceRepository()
) : ViewModel() {

    data class TabState(
        val items: List<SpaceListItem> = emptyList(),
        val page: Int = 1,
        val isLoading: Boolean = false,
        val hasLoaded: Boolean = false,
        val isLoadingMore: Boolean = false,
        val error: String? = null,
        val needsRefresh: Boolean = false,
        val appendFailed: Boolean = false,
        val hasMore: Boolean = false,
        val previousUrl: String? = null,
        val nextUrl: String? = null,
        val categories: List<SpaceCategory> = emptyList(),
        val friendFilters: List<SpaceFriendFilter> = emptyList(),
        val replyCursor: ReplyCursor? = null
    )

    // The forum marks notices read when their list is fetched. Preserve the actual
    // unread rows returned by that first request while this message center is open.
    private var unreadNoticeIds by mutableStateOf(emptySet<String>())
    private var unreadNoticeAccount = ""
    private fun noticeAccountKey() = org.shirakawatyu.yamibo.novel.global.GlobalData.currentUid + ":" +
        org.shirakawatyu.yamibo.novel.global.GlobalData.sessionGeneration
    val hasUnreadNotices: Boolean
        get() = unreadNoticeAccount == noticeAccountKey() && unreadNoticeIds.isNotEmpty()

    private fun preserveUnreadNotices(items: List<SpaceListItem>): List<SpaceListItem> {
        if (unreadNoticeAccount != noticeAccountKey()) {
            unreadNoticeAccount = noticeAccountKey()
            unreadNoticeIds = emptySet()
        }
        unreadNoticeIds = unreadNoticeIds + items.filterIsInstance<SpaceListItem.Notice>()
            .filter { it.isUnread }.map { it.noticeId }.filter(String::isNotBlank)
        return items.map { item ->
            if (item is SpaceListItem.Notice && item.noticeId in unreadNoticeIds) item.copy(isUnread = true)
            else item
        }
    }

    fun readNotice(request: SpaceListRequest, notice: SpaceListItem.Notice) {
        if (!notice.isUnread) return
        unreadNoticeIds = unreadNoticeIds - notice.noticeId
        val key = requestWithUid(request)
        val state = states[key] ?: return
        states[key] = state.copy(items = state.items.map {
            if (it == notice || (it is SpaceListItem.Notice && notice.noticeId.isNotBlank() && it.noticeId == notice.noticeId)) {
                (it as SpaceListItem.Notice).copy(isUnread = false)
            } else it
        })
    }

    val states = mutableStateMapOf<SpaceListRequest, TabState>()
    var actionBusy by mutableStateOf(false)
        private set
    private val jobs = HashMap<SpaceListRequest, Job>()
    private val loadMoreJobs = HashMap<SpaceListRequest, Job>()
    private val blogCategoryJobs = HashMap<SpaceListRequest, Job>()
    private val userThreadTimeJobs = HashMap<SpaceListRequest, Job>()

    fun stateFor(request: SpaceListRequest): TabState {
        val resolved = requestWithUid(request)
        states[resolved]?.let { return it }
        if (resolved.kind == SpacePageKind.NOTICE || resolved.kind == SpacePageKind.PRIVATE_MESSAGE) return TabState(isLoading = true)
        val cached = repository.getCachedList(resolved, 1)
        if (cached != null) {
            return TabState(
                items = cached.items,
                page = 1,
                isLoading = false,
                hasLoaded = true,
                hasMore = cached.hasMore,
                replyCursor = cached.replyCursor,
                previousUrl = cached.previousUrl,
                nextUrl = cached.nextUrl,
                categories = cached.categories,
                friendFilters = cached.friendFilters
            )
        }
        return TabState(isLoading = true)
    }

    private fun requestWithUid(request: SpaceListRequest): SpaceListRequest =
        request.copy(uid = request.uid.ifBlank { uid })

    fun refreshAfterBlogEditor(request: SpaceListRequest) {
        repository.invalidateListCache(SpacePageKind.BLOG)
        // 编辑器退出不代表发布成功。保留其它筛选的旧列表，切回时再向论坛确认。
        states.keys.filter { it.kind == SpacePageKind.BLOG }.forEach { key ->
            states[key] = states.getValue(key).copy(needsRefresh = true)
        }
        load(request, refresh = true)
    }

    fun activateSpaceContentTab(request: SpaceListRequest) {
        val selected = requestWithUid(request)
        // Hidden content tabs must not hold foreground network slots (including category
        // enrichment); keep their successfully loaded rows for instant navigation back.
        val otherTabs = (jobs.keys + loadMoreJobs.keys + blogCategoryJobs.keys)
            .filter { it.kind == selected.kind && it != selected }
            .distinct()
        otherTabs.forEach { key ->
            val loading = jobs.remove(key)
            val appending = loadMoreJobs.remove(key)
            blogCategoryJobs.remove(key)?.cancel()
            val wasLoading = loading?.isActive == true
            loading?.cancel()
            appending?.cancel()
            states[key]?.let { state ->
                states[key] = state.copy(
                    isLoading = false,
                    isLoadingMore = false,
                    needsRefresh = state.needsRefresh || wasLoading
                )
            }
        }
        load(selected)
        states[selected]?.takeIf {
            !it.isLoading && !it.needsRefresh && blogCategoryJobs[selected]?.isActive != true
        }?.let { enrichFriendBlogCategories(selected, it.items) }
    }

    private suspend fun <T : Any> fetchList(request: SpaceListRequest, block: suspend () -> T): T =
        if (request.kind in setOf(SpacePageKind.BLOG, SpacePageKind.DOING)) {
            withTimeoutOrNull(25_000L) { withContext(Dispatchers.IO) { block() } }
                ?: throw IllegalStateException("列表加载超时，请重试")
        } else withContext(Dispatchers.IO) { block() }

    fun load(request: SpaceListRequest, refresh: Boolean = false) {
        val baseRequest = requestWithUid(request)
        val current = states[baseRequest] ?: TabState()
        if (!refresh && !current.needsRefresh &&
            (jobs[baseRequest]?.isActive == true ||
                (baseRequest.kind !in setOf(SpacePageKind.BLOG, SpacePageKind.DOING) && current.items.isNotEmpty()) ||
                (baseRequest.kind in setOf(SpacePageKind.BLOG, SpacePageKind.DOING) && current.hasLoaded && current.error == null))
        ) return
        val forceRefresh = refresh || current.needsRefresh
        if (!forceRefresh) {
            repository.getCachedList(baseRequest, 1)?.let { cached ->
                jobs.remove(baseRequest)?.cancel()
                loadMoreJobs.remove(baseRequest)?.cancel()
                states[baseRequest] = current.copy(
                    items = cached.items,
                    page = 1,
                    isLoading = false,
                    hasLoaded = true,
                    isLoadingMore = false,
                    needsRefresh = false,
                    appendFailed = false,
                    error = null,
                    hasMore = cached.hasMore,
                    replyCursor = cached.replyCursor,
                    previousUrl = cached.previousUrl,
                    nextUrl = cached.nextUrl,
                    categories = cached.categories,
                    friendFilters = cached.friendFilters
                )
                enrichFriendBlogCategories(baseRequest, cached.items)
                enrichUserThreadTimes(baseRequest, cached.items)
                return
            }
        }
        jobs.remove(baseRequest)?.cancel()
        loadMoreJobs.remove(baseRequest)?.cancel()
        blogCategoryJobs.remove(baseRequest)?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            states[baseRequest] = current.copy(
                isLoading = true,
                isLoadingMore = false,
                needsRefresh = false,
                appendFailed = false,
                error = null
            )
            try {
                val result = fetchList(baseRequest) {
                    repository.getList(baseRequest, 1, forceRefresh = forceRefresh)
                }
                val previous = states[baseRequest] ?: current
                states[baseRequest] = previous.copy(
                    items = if (baseRequest.kind == SpacePageKind.NOTICE) preserveUnreadNotices(result.items) else result.items,
                    page = 1,
                    isLoading = false,
                    hasLoaded = true,
                    hasMore = result.hasMore,
                    replyCursor = result.replyCursor,
                    previousUrl = result.previousUrl,
                    nextUrl = result.nextUrl,
                    categories = result.categories,
                    friendFilters = result.friendFilters
                )
                enrichFriendBlogCategories(baseRequest, result.items)
                enrichUserThreadTimes(baseRequest, result.items)
            } catch (e: CancellationException) {
                // Do not leave a still-selected tab permanently showing a spinner.
                if (jobs[baseRequest] === coroutineContext[Job]) {
                    val previous = states[baseRequest] ?: current
                    states[baseRequest] = previous.copy(isLoading = false, needsRefresh = true,
                        error = "加载已取消，请重试")
                }
                throw e
            } catch (e: Exception) {
                val previous = states[baseRequest] ?: current
                states[baseRequest] = previous.copy(
                    isLoading = false,
                    error = e.message ?: "加载失败"
                )
            } finally {
                if (jobs[baseRequest] === coroutineContext[Job]) jobs.remove(baseRequest)
            }
        }
        jobs[baseRequest] = job
        job.start()
    }

    fun loadMore(request: SpaceListRequest, append: Boolean = false) {
        val baseRequest = requestWithUid(request)
        val current = states[baseRequest] ?: return
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        loadMoreJobs.remove(baseRequest)?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val nextPage = current.page + 1
            states[baseRequest] = current.copy(isLoadingMore = true, appendFailed = false, error = null)
            try {
                val result = fetchList(baseRequest) {
                    if (current.replyCursor != null) {
                        repository.getRepliesWithPostComments(baseRequest, current.replyCursor)
                    } else {
                        repository.getListByUrl(baseRequest, requireNotNull(current.nextUrl))
                    }
                }
                val now = states[baseRequest] ?: current
                val nextItems = if (baseRequest.kind == SpacePageKind.NOTICE) preserveUnreadNotices(result.items) else result.items
                states[baseRequest] = now.copy(
                    items = if (append) now.items + nextItems else nextItems,
                    page = nextPage,
                    isLoadingMore = false,
                    hasMore = result.hasMore,
                    replyCursor = result.replyCursor,
                    previousUrl = result.previousUrl,
                    nextUrl = result.nextUrl,
                    categories = result.categories,
                    friendFilters = result.friendFilters
                )
                enrichFriendBlogCategories(baseRequest, result.items)
                enrichUserThreadTimes(baseRequest, result.items)
            } catch (e: CancellationException) {
                if (loadMoreJobs[baseRequest] === coroutineContext[Job]) {
                    val now = states[baseRequest] ?: current
                    states[baseRequest] = now.copy(isLoadingMore = false, error = "加载已取消，请重试")
                }
                throw e
            } catch (e: Exception) {
                val now = states[baseRequest] ?: current
                states[baseRequest] = now.copy(
                    isLoadingMore = false,
                    appendFailed = append,
                    error = e.message ?: "加载失败"
                )
            } finally {
                if (loadMoreJobs[baseRequest] === coroutineContext[Job]) loadMoreJobs.remove(baseRequest)
            }
        }
        loadMoreJobs[baseRequest] = job
        job.start()
    }

    fun loadPrevious(request: SpaceListRequest) {
        val baseRequest = requestWithUid(request)
        val current = states[baseRequest] ?: return
        if (current.isLoading || current.isLoadingMore || current.previousUrl == null) return
        loadMoreJobs.remove(baseRequest)?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val previousUrl = current.previousUrl ?: return@launch
            val previousPage = (current.page - 1).coerceAtLeast(1)
            states[baseRequest] = current.copy(isLoadingMore = true, error = null)
            try {
                val result = fetchList(baseRequest) {
                    repository.getListByUrl(baseRequest, previousUrl)
                }
                val now = states[baseRequest] ?: current
                states[baseRequest] = now.copy(
                    items = result.items,
                    page = previousPage,
                    isLoadingMore = false,
                    hasMore = result.nextUrl != null,
                    previousUrl = result.previousUrl,
                    nextUrl = result.nextUrl,
                    categories = result.categories,
                    friendFilters = result.friendFilters
                )
                enrichFriendBlogCategories(baseRequest, result.items)
                enrichUserThreadTimes(baseRequest, result.items)
            } catch (e: CancellationException) {
                if (loadMoreJobs[baseRequest] === coroutineContext[Job]) {
                    val now = states[baseRequest] ?: current
                    states[baseRequest] = now.copy(isLoadingMore = false, error = "加载已取消，请重试")
                }
                throw e
            } catch (e: Exception) {
                val now = states[baseRequest] ?: current
                states[baseRequest] = now.copy(
                    isLoadingMore = false,
                    error = e.message ?: "加载失败"
                )
            } finally {
                if (loadMoreJobs[baseRequest] === coroutineContext[Job]) loadMoreJobs.remove(baseRequest)
            }
        }
        loadMoreJobs[baseRequest] = job
        job.start()
    }

    fun createDoing(
        request: SpaceListRequest,
        message: String,
        onResult: (String, Boolean) -> Unit
    ) {
        val baseRequest = requestWithUid(request)
        if (actionBusy) return
        actionBusy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    repository.createDoing(baseRequest, message)
                }
                val latest = states[baseRequest] ?: TabState()
                states[baseRequest] = latest.copy(
                    items = result.items,
                    page = 1,
                    error = null,
                    hasMore = result.nextUrl != null,
                    previousUrl = result.previousUrl,
                    nextUrl = result.nextUrl
                )
                onResult("记录已发布", true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.message ?: "记录发布失败，请稍后重试", false)
            } finally {
                actionBusy = false
            }
        }
    }

    fun submitDoingAction(
        request: SpaceListRequest,
        actionUrl: String,
        message: String? = null,
        onResult: (String, Boolean) -> Unit
    ) {
        val baseRequest = requestWithUid(request)
        val current = states[baseRequest] ?: return
        if (actionBusy || actionUrl.isBlank()) return
        actionBusy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    repository.submitDoingAction(
                        request = baseRequest,
                        page = current.page,
                        actionUrl = actionUrl,
                        message = message
                    )
                }
                val latest = states[baseRequest] ?: current
                states[baseRequest] = latest.copy(
                    items = result.items,
                    error = null,
                    hasMore = result.nextUrl != null,
                    previousUrl = result.previousUrl,
                    nextUrl = result.nextUrl
                )
                onResult(if (message == null) "已删除" else "回复已发表", true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.message ?: "记录操作失败，请稍后重试", false)
            } finally {
                actionBusy = false
            }
        }
    }

    fun loadBlogMenuItem(
        item: SpaceListItem.Blog,
        onLoaded: (SpaceListItem.Blog) -> Unit
    ) {
        if (item.url.isBlank()) return
        viewModelScope.launch {
            val detail = try {
                withContext(Dispatchers.IO) { repository.getBlogDetail(item.url) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            onLoaded(
                item.copy(
                    category = detail.category.ifBlank { item.category },
                    editUrl = item.editUrl.ifBlank { detail.editUrl },
                    deleteUrl = item.deleteUrl.ifBlank { detail.deleteUrl },
                    stickUrl = item.stickUrl.ifBlank { detail.stickUrl },
                    tags = detail.tags
                )
            )
        }
    }

    fun submitBlogBatchAction(
        request: SpaceListRequest,
        items: List<SpaceListItem.Blog>,
        operation: BlogBatchOperation,
        onResult: (String, Boolean) -> Unit
    ) {
        val baseRequest = requestWithUid(request)
        val current = states[baseRequest] ?: return
        if (actionBusy || items.isEmpty()) return
        actionBusy = true
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    repository.performBlogBatchAction(items, operation)
                }
                if (result.succeeded > 0) {
                    val refreshed = withContext(Dispatchers.IO) {
                        repository.getList(baseRequest, current.page)
                    }
                    val latest = states[baseRequest] ?: current
                    states[baseRequest] = latest.copy(
                        items = refreshed.items,
                        isLoading = false,
                        error = null,
                        hasMore = refreshed.nextUrl != null,
                        previousUrl = refreshed.previousUrl,
                        nextUrl = refreshed.nextUrl,
                        categories = refreshed.categories.ifEmpty { latest.categories },
                        friendFilters = refreshed.friendFilters.ifEmpty { latest.friendFilters }
                    )
                }
                val actionName = when (operation) {
                    BlogBatchOperation.PUBLIC -> "设为全站可见"
                    BlogBatchOperation.FRIENDS -> "设为好友可见"
                    BlogBatchOperation.PRIVATE -> "设为自己可见"
                    BlogBatchOperation.PIN -> if (items.firstOrNull()?.isPinned == true) {
                        "取消置顶"
                    } else {
                        "置顶"
                    }
                    BlogBatchOperation.DELETE -> "删除"
                }
                val message = when {
                    result.failed == 0 -> "已${actionName} ${result.succeeded} 篇日志"
                    result.succeeded == 0 -> "${actionName}失败，请稍后重试"
                    else -> "已处理 ${result.succeeded} 篇，${result.failed} 篇失败"
                }
                onResult(message, result.succeeded > 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.message ?: "日志操作失败，请稍后重试", false)
            } finally {
                actionBusy = false
            }
        }
    }

    private fun enrichFriendBlogCategories(
        request: SpaceListRequest,
        items: List<SpaceListItem>
    ) {
        if (request.kind != SpacePageKind.BLOG || request.view != "we") return
        val blogs = items.filterIsInstance<SpaceListItem.Blog>()
            .filter { it.category.isBlank() }
        if (blogs.isEmpty()) return

        blogCategoryJobs[request]?.cancel()
        blogCategoryJobs[request] = viewModelScope.launch(Dispatchers.IO) {
            repository.getMissingBlogCategories(blogs) { blogId, category ->
                withContext(Dispatchers.Main.immediate) {
                    val current = states[request] ?: return@withContext
                    states[request] = current.copy(
                        items = current.items.map { item ->
                            if (item is SpaceListItem.Blog && item.blogId == blogId && item.category.isBlank()) {
                                item.copy(category = category)
                            } else {
                                item
                            }
                        }
                    )
                }
            }
        }
    }

    private fun enrichUserThreadTimes(
        request: SpaceListRequest,
        items: List<SpaceListItem>
    ) {
        if (request.kind != SpacePageKind.USER_THREAD || request.type != "postcomment") return
        val unresolved = items.filterIsInstance<SpaceListItem.UserThread>()
            .filter { it.time.isBlank() && it.postId.isNotBlank() && it.url.isNotBlank() }
        if (unresolved.isEmpty()) return

        userThreadTimeJobs[request]?.cancel()
        userThreadTimeJobs[request] = viewModelScope.launch {
            delay(500L)
            val resolvedTimes = withContext(Dispatchers.IO) {
                repository.enrichMissingUserThreadTimes(unresolved)
            }.filterIsInstance<SpaceListItem.UserThread>()
                .filter { it.time.isNotBlank() }
                .associate { "${it.postId}:${it.replyExcerpt}" to it.time }
            if (resolvedTimes.isEmpty()) return@launch
            val current = states[request] ?: return@launch
            states[request] = current.copy(
                items = current.items.map { item ->
                    if (item is SpaceListItem.UserThread && item.time.isBlank()) {
                        resolvedTimes["${item.postId}:${item.replyExcerpt}"]?.let { time ->
                            item.copy(time = time)
                        } ?: item
                    } else {
                        item
                    }
                }
            )
        }
    }

    class Factory(private val uid: String = "") : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(SpaceListVM::class.java)) {
                return SpaceListVM(uid) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
