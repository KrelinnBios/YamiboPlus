package org.shirakawatyu.yamibo.novel.ui.vm

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageConversation
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository
import org.shirakawatyu.yamibo.novel.repository.appendLatestPage
import org.shirakawatyu.yamibo.novel.repository.latestConversationUrl
import org.shirakawatyu.yamibo.novel.repository.reconcilePending

internal fun privateMessageRefreshDelay(idleMillis: Long): Long? = when {
    idleMillis < 60_000L -> 5_000L
    idleMillis < 180_000L -> 15_000L
    idleMillis < 300_000L -> 30_000L
    else -> null
}

internal class PrivateMessageVM(
    private val url: String,
    private val repository: SpaceRepository = SpaceRepository()
) : ViewModel() {
    val conversation = mutableStateOf<PrivateMessageConversation?>(null)
    val isLoading = mutableStateOf(true)
    val isLoadingMore = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    val isSending = mutableStateOf(false)
    var failedPage: String? = null
        private set
    private var pageJob: Job? = null
    private var lastPageUrl = url
    private val sessionGeneration = GlobalData.sessionGeneration

    init {
        load(url)
    }

    fun load(targetUrl: String = url) {
        if (isSending.value) return
        val submitted = conversation.value?.takeIf { it.messages.lastOrNull()?.pending == true }
        failedPage = null
        pageJob?.cancel()
        isLoadingMore.value = false
        pageJob = viewModelScope.launch {
            isLoading.value = true
            error.value = null
            try {
                val updated = withContext(Dispatchers.IO) {
                    if (submitted == null) repository.getPrivateMessageConversation(targetUrl)
                    else repository.refreshSubmittedMessages(submitted)
                }
                lastPageUrl = submitted?.latestConversationUrl() ?: targetUrl
                showConversation(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.message ?: "私信加载失败"
            }
            isLoading.value = false
        }
    }

    fun loadPage(pageUrl: String) {
        load(pageUrl)
    }

    /** 由当前页面的前台协程调用，离开页面时一并取消网络请求。 */
    suspend fun refreshIncoming(): Int {
        val current = conversation.value ?: return 0
        if (isSending.value || pageJob?.isActive == true || current.nextUrl != null ||
            current.touid.isBlank() || sessionGeneration != GlobalData.sessionGeneration
        ) return 0
        val job = pageJob
        var target = lastPageUrl
        val updated = try {
            withContext(Dispatchers.IO) {
                var latest = current.appendLatestPage(repository.getPrivateMessageConversation(target))
                // 刚好跨页时，旧末页可能只多了一个“下一页”链接。
                latest.nextUrl?.takeUnless { it == target }?.let { next ->
                    val page = repository.getPrivateMessageConversation(next)
                    if (page.touid != current.touid) return@withContext current
                    target = next
                    latest = latest.appendLatestPage(page)
                }
                latest
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 静默刷新失败时保留会话和输入，下一轮再查。
            return 0
        }
        if (isSending.value || pageJob !== job || conversation.value !== current ||
            sessionGeneration != GlobalData.sessionGeneration
        ) return 0
        lastPageUrl = target
        if (updated == current) return 0
        conversation.value = updated
        if (current.messages.any { it.pending } && updated.messages.none { it.pending }) {
            error.value = null
        }
        return updated.messages.count { !it.isSelf } - current.messages.count { !it.isSelf }
    }

    private fun showConversation(updated: PrivateMessageConversation) {
        conversation.value = updated
        if (updated.nextUrl == null && updated.messages.any { it.pending }) {
            error.value = "论坛暂未显示已提交的私信，请刷新核对，避免重复发送。"
        }
    }

    /**
     * 滚动到底部时自动加载更晚的消息，追加到当前列表末尾。
     */
    fun loadMore(pageUrl: String) {
        val current = conversation.value ?: return
        if (current.nextUrl != pageUrl || isLoadingMore.value || isLoading.value || isSending.value) return
        failedPage = null
        pageJob = viewModelScope.launch {
            isLoadingMore.value = true
            error.value = null
            try {
                val next = withContext(Dispatchers.IO) {
                    repository.getPrivateMessageConversation(pageUrl)
                }
                val updated = current.copy(
                    messages = current.messages.filterNot { it.pending } + next.messages,
                    nextUrl = next.nextUrl?.takeUnless { it == pageUrl }
                )
                lastPageUrl = pageUrl
                showConversation(updated.reconcilePending(current))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failedPage = pageUrl
                error.value = e.message ?: "加载失败"
            }
            isLoadingMore.value = false
        }
    }

    fun send(message: String, onSent: () -> Unit = {}) {
        val current = conversation.value ?: return
        val text = message.trim()
        if (text.isEmpty() || isSending.value) return
        failedPage = null
        isSending.value = true
        viewModelScope.launch {
            val pending = try {
                withContext(Dispatchers.IO) {
                    repository.sendPrivateMessage(current, text)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.message ?: "发送失败，请重试"
                return@launch
            } finally {
                isSending.value = false
            }
            // 提交期间上一条私信可能已经确认，始终追加到最新会话。
            val latest = conversation.value ?: current
            conversation.value = latest.copy(messages = latest.messages + pending)
            onSent()
            load()
        }
    }

    class Factory(
        private val url: String,
        private val repositoryOverride: SpaceRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(PrivateMessageVM::class.java)) {
                return PrivateMessageVM(url, repositoryOverride ?: SpaceRepository()) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
