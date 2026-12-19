package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.ui.component.YamiboSearchField
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchItem
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlockedItem
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager
import org.shirakawatyu.yamibo.novel.util.localizedUiText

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
    val scheme = MaterialTheme.colorScheme
    val blocking by ForumBlocklistManager.enabled.collectAsState()
    val blocked by ForumBlocklistManager.items.collectAsState()
    val result = vm.result
    val list = key(result?.page) { rememberLazyListState() }
    val canSearch = !vm.loading && vm.query.isNotBlank()
    fun submit() {
        if (!canSearch) return
        focus.clearFocus()
        vm.search()
    }

    Column(Modifier.fillMaxSize().background(scheme.background).navigationBarsPadding().imePadding()) {
        AccountTopBar("搜索论坛") { nav.popBackStack() }
        YamiboSearchField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = localizedUiText("输入帖子关键词"),
            onSubmit = ::submit,
            onClear = { vm.query = "" },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            enabled = !vm.loading,
            submitFromIcon = true
        )

        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        vm.error?.let { message ->
            TextButton(onClick = vm::retry, modifier = Modifier.fillMaxWidth()) {
                Text(message + localizedUiText("，点击重试"))
            }
        }
        if (result != null) {
            val rows = result.items.filterNot { isBlocked(ForumBlockedItem.TYPE_THREAD, it.id, it.authorId, blocking, blocked) }
            if (rows.isEmpty()) {
                Text(
                    localizedUiText("没有可显示的搜索结果"),
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, top = 2.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows.distinctBy { it.id }, key = { it.id }) { item ->
                    ForumSearchResultCard(
                        item = item,
                        onOpen = { nav.navigate("NativeThreadPage/${item.id}") },
                        onOpenProfile = { uid -> nav.navigate("NativeUserProfilePage/$uid") }
                    )
                }
            }
            if (result.previousUrl != null || result.nextUrl != null) {
                AccountPaginationBar(
                    result.page, result.previousUrl != null, result.nextUrl != null, !vm.loading,
                    { vm.search(result.previousUrl) }, { vm.search(result.nextUrl) }
                )
            }
        }
    }
}

@Composable
private fun ForumSearchResultCard(
    item: ForumSearchItem,
    onOpen: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AccountListCard(modifier = Modifier.clickable(onClick = onOpen)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                item.title,
                style = forumListTitleStyle(),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.excerpt.isNotBlank()) {
                Text(
                    item.excerpt,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.forumName.isNotBlank()) {
                        Text(
                            item.forumName,
                            modifier = Modifier.weight(1f, fill = false)
                                .background(scheme.background, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurface
                        )
                    }
                    if (item.authorName.isNotBlank()) {
                        Text(
                            item.authorName,
                            modifier = Modifier.weight(1f, fill = false)
                                .nativeProfileClickable(item.authorId, onOpenProfile),
                            style = MaterialTheme.typography.labelSmall,
                            color = if ((item.authorId?.toLongOrNull() ?: 0L) > 0L) scheme.primary else scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (item.createdAt.isNotBlank()) {
                        Text(
                            item.createdAt,
                            modifier = Modifier.weight(1.6f, fill = false),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                ForumThreadMetric(item.replyCount.toString(), ForumMetric.Replies)
            }
        }
    }
}
