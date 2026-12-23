package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.ui.component.YamiboSearchField
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchItem
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlockedItem
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal class ForumSearchVM(
    private val searchRequest: suspend (String, String?) -> ForumSearchPage = ForumRepository()::searchThreads
) : ViewModel() {
    var query by mutableStateOf("")
    var result by mutableStateOf<ForumSearchPage?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var requestedUrl: String? = null
    private var keyword by mutableStateOf("")
    val showsSubmittedSearch: Boolean get() = keyword.isNotBlank() && query.trim() == keyword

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
                result = withContext(Dispatchers.IO) { searchRequest(keyword, url) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when {
                    org.shirakawatyu.yamibo.novel.ui.vm.isForumAccessDenied(e) ->
                        org.shirakawatyu.yamibo.novel.ui.vm.FORUM_ACCESS_DENIED_MESSAGE
                    e is IllegalStateException -> e.message ?: "搜索失败"
                    else -> "搜索请求失败"
                }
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
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var initialFocusRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(lifecycle) {
        if (initialFocusRequested) return@LaunchedEffect
        lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        withFrameNanos { }
        initialFocusRequested = true
        if (searchFocus.requestFocus()) {
            withFrameNanos { }
            keyboard?.show()
        }
    }
    val scheme = MaterialTheme.colorScheme
    val blocking by ForumBlocklistManager.enabled.collectAsState()
    val blocked by ForumBlocklistManager.items.collectAsState()
    val result = vm.result.takeIf { vm.showsSubmittedSearch }
    val visibleError = vm.error.takeIf { vm.showsSubmittedSearch }
    val rows = result?.items.orEmpty()
        .filterNot { isBlocked(ForumBlockedItem.TYPE_THREAD, it.id, it.authorId, blocking, blocked) }
        .distinctBy { it.id }
    val showHint = !vm.loading && visibleError == null && result == null
    val list = key(result?.page) { rememberLazyListState() }
    fun submit() {
        if (vm.loading || vm.query.isBlank()) return
        vm.search()
        keyboard?.hide()
        focus.clearFocus()
    }

    Column(Modifier.fillMaxSize().background(scheme.background).navigationBarsPadding().imePadding()) {
        AccountTopBar("搜索论坛") { nav.popBackStack() }
        YamiboSearchField(
            value = vm.query,
            onValueChange = { vm.query = it },
            placeholder = localizedUiText("输入帖子关键词"),
            onSubmit = ::submit,
            onClear = { vm.query = "" },
            modifier = Modifier.padding(horizontal = AccountListCardSpacing.Edge)
                .padding(top = 10.dp, bottom = if (showHint) 0.dp else 10.dp),
            enabled = !vm.loading,
            submitFromIcon = true,
            focusRequester = searchFocus,
            resultCount = rows.size.takeIf { result != null && !vm.loading && visibleError == null },
            resultCountIsPageOnly = result?.let { it.totalPages > 1 || it.previousUrl != null || it.nextUrl != null } == true
        )

        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        visibleError?.let { message ->
            TextButton(onClick = vm::retry, modifier = Modifier.fillMaxWidth()) {
                Text(message + localizedUiText("，点击重试"))
            }
        }
        if (showHint) {
            Text(
                localizedUiText("输入关键词后，点击放大镜或键盘上的「搜索」。"),
                Modifier.fillMaxWidth().padding(horizontal = AccountListCardSpacing.Edge, vertical = 8.dp),
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (result != null) {
            if (rows.isEmpty()) {
                Text(
                    localizedUiText("没有可显示的搜索结果"),
                    Modifier.padding(horizontal = AccountListCardSpacing.Edge, vertical = 14.dp),
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = AccountListCardSpacing.Edge, top = 2.dp,
                    end = AccountListCardSpacing.Edge, bottom = 8.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.id }) { item ->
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
                                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(6.dp))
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
