package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlockedItem
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager

internal class ForumSearchVM : ViewModel() {
    private val repository = ForumRepository()
    var query by mutableStateOf("")
    var result by mutableStateOf<ForumSearchPage?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var requestedUrl: String? = null
    private var keyword = ""

    fun search(url: String? = null) {
        if (loading || (url == null && query.isBlank())) return
        requestedUrl = url
        if (url == null) {
            keyword = query.trim()
            result = null
        }
        loading = true
        error = null
        viewModelScope.launch {
            try {
                result = withContext(Dispatchers.IO) { repository.searchThreads(keyword, url) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (e is IllegalStateException) e.message ?: "搜索失败" else "搜索请求失败"
            } finally {
                loading = false
            }
        }
    }

    fun retry() = search(requestedUrl)
}

@Composable
internal fun NativeForumSearchPage(nav: NavController, vm: ForumSearchVM = viewModel()) {
    val focus = LocalFocusManager.current
    val blocking by ForumBlocklistManager.enabled.collectAsState()
    val blocked by ForumBlocklistManager.items.collectAsState()
    val result = vm.result
    val list = key(result?.page) { rememberLazyListState() }
    fun submit() {
        focus.clearFocus()
        vm.search()
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding()) {
        AccountTopBar("搜索论坛") { nav.popBackStack() }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(vm.query, { vm.query = it }, Modifier.weight(1f), singleLine = true,
                enabled = !vm.loading, placeholder = { Text("输入帖子关键词") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }))
            TextButton(onClick = ::submit, enabled = !vm.loading && vm.query.isNotBlank()) { Text("搜索") }
        }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.error?.let { message ->
            TextButton(onClick = vm::retry, modifier = Modifier.fillMaxWidth()) { Text("$message，点击重试") }
        }
        if (result != null) {
            val rows = result.items.filterNot { isBlocked(ForumBlockedItem.TYPE_THREAD, it.id, it.authorId, blocking, blocked) }
            if (rows.isEmpty()) Text("没有可显示的搜索结果", Modifier.padding(16.dp))
            LazyColumn(state = list, modifier = Modifier.weight(1f)) {
                items(rows.distinctBy { it.id }, key = { it.id }) { item ->
                    Surface(onClick = { nav.navigate("NativeThreadPage/${item.id}") }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            if (item.excerpt.isNotBlank()) Text(item.excerpt, maxLines = 3, style = MaterialTheme.typography.bodyMedium)
                            if (item.authorName.isNotBlank()) {
                                Text(
                                    item.authorName,
                                    modifier = Modifier.nativeProfileClickable(item.authorId) { uid ->
                                        nav.navigate("NativeUserProfilePage/$uid")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if ((item.authorId?.toLongOrNull() ?: 0L) > 0L)
                                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val metadata = listOf(item.forumName, item.createdAt)
                                    .filter(String::isNotBlank).joinToString(" · ")
                                if (metadata.isNotBlank()) {
                                    Text(
                                        metadata, modifier = Modifier.weight(1f, fill = false),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ForumThreadMetric(item.replyCount.toString(), ForumMetric.Replies)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
            AccountPaginationBar(result.page, result.previousUrl != null, result.nextUrl != null, !vm.loading,
                { vm.search(result.previousUrl) }, { vm.search(result.nextUrl) })
        }
    }
}
