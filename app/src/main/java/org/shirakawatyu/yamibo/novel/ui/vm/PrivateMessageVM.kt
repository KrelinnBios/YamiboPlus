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
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository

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

    init {
        load(url)
    }

    fun load(targetUrl: String = url) {
        if (isSending.value) return
        failedPage = null
        pageJob?.cancel()
        isLoadingMore.value = false
        pageJob = viewModelScope.launch {
            isLoading.value = true
            error.value = null
            try {
                conversation.value = withContext(Dispatchers.IO) {
                    repository.getPrivateMessageConversation(targetUrl)
                }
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
                conversation.value = current.copy(
                    messages = current.messages + next.messages,
                    nextUrl = next.nextUrl?.takeUnless { it == pageUrl }
                )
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
            try {
                val updated = withContext(Dispatchers.IO) {
                    repository.sendPrivateMessage(current, text)
                }
                // 仅在发送成功后丢弃旧分页，发送失败时仍可继续浏览原会话。
                pageJob?.cancel()
                isLoading.value = false
                isLoadingMore.value = false
                conversation.value = updated
                error.value = null
                onSent()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = e.message ?: "发送失败，请重试"
            } finally {
                isSending.value = false
            }
        }
    }

    class Factory(private val url: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(PrivateMessageVM::class.java)) {
                return PrivateMessageVM(url) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
