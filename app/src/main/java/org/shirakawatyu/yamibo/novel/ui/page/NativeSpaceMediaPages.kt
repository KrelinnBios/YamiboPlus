package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTabRow
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import org.shirakawatyu.yamibo.novel.constant.RequestConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.space.SpaceAlbumPage
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallComment
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallPage
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTextEditorDialog
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboDangerColor
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy

internal fun currentSpaceMediaAccountKey(): String =
    "${GlobalData.sessionGeneration}:${GlobalData.currentUid.trim()}"

internal class SpaceAlbumsStateHolder(
    private val repo: SpaceAccountRepository = SpaceAccountRepository(),
    private val accountKeyProvider: () -> String = ::currentSpaceMediaAccountKey,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    var page by mutableStateOf<SpaceAlbumPage?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var selectedView by mutableStateOf("me")
        private set

    private var boundAccountKey: String? = null
    private var boundTargetKey: String? = null
    private var currentUrl: String? = null
    private var requestVersion = 0L
    private var loadJob: Job? = null

    fun ensureLoaded(uid: String, albumId: String) {
        val accountKey = accountKeyProvider()
        if (boundAccountKey != null && boundAccountKey != accountKey) {
            selectedView = "me"
        }
        val view = if (albumId.isBlank()) selectedView else "me"
        val targetKey = "$uid|$albumId|$view"
        if (boundAccountKey != accountKey || boundTargetKey != targetKey || (page == null && error == null && !loading)) {
            load(uid = uid, albumId = albumId, view = view, pageUrl = null)
        }
    }

    fun selectView(uid: String, albumId: String, view: String) {
        if (selectedView == view && boundAccountKey == accountKeyProvider() && page != null) return
        selectedView = view
        load(uid = uid, albumId = albumId, view = view, pageUrl = null)
    }

    fun openPageUrl(uid: String, albumId: String, url: String?) {
        load(uid = uid, albumId = albumId, view = if (albumId.isBlank()) selectedView else "me", pageUrl = url)
    }

    fun refresh(uid: String, albumId: String) {
        load(
            uid = uid,
            albumId = albumId,
            view = if (albumId.isBlank()) selectedView else "me",
            pageUrl = currentUrl
        )
    }

    fun load(
        uid: String,
        albumId: String,
        view: String = if (albumId.isBlank()) selectedView else "me",
        pageUrl: String? = null
    ) {
        val accountKey = accountKeyProvider()
        if (boundAccountKey != null && boundAccountKey != accountKey) {
            selectedView = "me"
        }
        val effectiveView = if (albumId.isBlank() && boundAccountKey == accountKey) view else if (albumId.isBlank()) selectedView else "me"
        val targetKey = "$uid|$albumId|$effectiveView"
        val contextChanged = boundAccountKey != accountKey || boundTargetKey != targetKey
        if (contextChanged) {
            boundAccountKey = accountKey
            boundTargetKey = targetKey
            page = null
            error = null
            currentUrl = null
        }
        currentUrl = pageUrl
        loadJob?.cancel()
        val version = ++requestVersion

        val missingUid = uid.isBlank() && (albumId.isNotBlank() || (effectiveView != "we" && effectiveView != "all"))
        if (missingUid && pageUrl.isNullOrBlank()) {
            loading = false
            error = "需要登录后才能查看此页面"
            return
        }

        loading = true
        error = null
        loadJob = scope.launch {
            try {
                val result = withContext(ioDispatcher) {
                    if (albumId.isBlank()) {
                        repo.getAlbums(uid = uid, pageUrl = pageUrl, view = effectiveView)
                    } else {
                        repo.getAlbumPictures(uid = uid, albumId = albumId, pageUrl = pageUrl)
                    }
                }
                if (version != requestVersion || accountKeyProvider() != accountKey) return@launch
                page = result
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version != requestVersion || accountKeyProvider() != accountKey) return@launch
                error = e.message?.takeIf(String::isNotBlank) ?: "相册加载失败"
            } finally {
                if (version == requestVersion && accountKeyProvider() == accountKey) {
                    loading = false
                }
            }
        }
    }

    fun dispose() {
        loadJob?.cancel()
    }
}

internal class AlbumsVM : ViewModel() {
    val holder = SpaceAlbumsStateHolder(scope = viewModelScope)

    override fun onCleared() {
        holder.dispose()
    }
}

private val SELF_ALBUM_TABS = listOf(
    "me" to "我的相册",
    "we" to "好友的相册",
    "all" to "随便看看"
)

internal fun albumImageCandidates(primaryUrl: String, fallbackUrl: String = ""): List<String> =
    listOf(primaryUrl.trim(), fallbackUrl.trim())
        .filter(String::isNotBlank)
        .distinct()

internal fun nextAlbumImageCandidateIndex(candidates: List<String>, currentIndex: Int): Int? =
    (currentIndex + 1).takeIf { it in candidates.indices }

@Composable
private fun AlbumTileImage(
    primaryUrl: String,
    fallbackUrl: String = "",
    cookie: String,
    contentDescription: String,
    emptyLabel: String = "加载失败",
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.BrokenImage,
    modifier: Modifier = Modifier,
    onOpenReady: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val candidates = remember(primaryUrl, fallbackUrl) { albumImageCandidates(primaryUrl, fallbackUrl) }
    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    var retryNonce by remember(candidates) { mutableIntStateOf(0) }
    var failedAll by remember(candidates) { mutableStateOf(false) }

    val activeUrl = candidates.getOrNull(candidateIndex).orEmpty()
    if (candidates.isEmpty()) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = emptyIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = LanguageModeUtil.displayText(emptyLabel),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    if (failedAll) {
        val retryClick = {
            candidateIndex = 0
            failedAll = false
            retryNonce++
            Unit
        }
        Box(
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = retryClick),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = LanguageModeUtil.displayText("加载失败"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = LanguageModeUtil.displayText("点击重试"),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        return
    }

    val accountScope = remember(GlobalData.sessionGeneration, GlobalData.currentUid, cookie) {
        ForumImageSessionPolicy.accountCacheScope(
            uid = GlobalData.currentUid,
            sessionGeneration = GlobalData.sessionGeneration,
            cookie = cookie
        )
    }
    val request = remember(context, activeUrl, cookie, accountScope, retryNonce) {
        ForumImageSessionPolicy.applyImageRequestPolicy(
            builder = ImageRequest.Builder(context)
                .data(activeUrl)
                .addHeader("User-Agent", RequestConfig.UA),
            url = activeUrl,
            cookie = cookie,
            accountScope = accountScope,
            forceNetworkRefresh = retryNonce > 0
        ).build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onOpenReady != null) Modifier.clickable(onClick = onOpenReady) else Modifier),
        onError = {
            val nextIndex = nextAlbumImageCandidateIndex(candidates, candidateIndex)
            if (nextIndex != null) {
                candidateIndex = nextIndex
            } else {
                failedAll = true
            }
        },
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeAlbumsPage(
    nav: NavController,
    uid: String,
    albumId: String,
    albumTitle: String = "",
    vm: AlbumsVM = viewModel()
) {
    val holder = vm.holder
    val targetUid = uid.ifBlank { GlobalData.currentUid }
    val accountKey = "${GlobalData.sessionGeneration}:$targetUid"
    val isSelf = targetUid.isNotBlank() && targetUid == GlobalData.currentUid
    val cookie by GlobalData.cookieFlow.collectAsState(initial = "")
    var preview by remember { mutableStateOf<ForumImagePreview?>(null) }
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(accountKey, targetUid, albumId) {
        holder.ensureLoaded(targetUid, albumId)
    }

    val current = holder.page
    val topBarTitle = if (albumId.isBlank()) {
        if (isSelf) "我的相册" else "相册"
    } else {
        albumTitle.ifBlank { current?.name.orEmpty() }.ifBlank { "相册" }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        AccountTopBar(topBarTitle) { nav.popBackStack() }
        if (isSelf && albumId.isBlank()) {
            val selectedIdx = SELF_ALBUM_TABS.indexOfFirst { it.first == holder.selectedView }.coerceAtLeast(0)
            YamiboTabRow(
                labels = SELF_ALBUM_TABS.map { it.second },
                selectedIndex = selectedIdx,
                onSelect = { index -> holder.selectView(targetUid, albumId, SELF_ALBUM_TABS[index].first) }
            )
        }
        PullToRefreshBox(
            isRefreshing = holder.loading && current != null,
            onRefresh = { holder.refresh(targetUid, albumId) },
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = holder.loading && current != null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                holder.loading && current == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                current == null -> {
                    val err = holder.error
                    if (err != null) {
                        YamiboLoadError("相册无法打开", err, { holder.refresh(targetUid, albumId) })
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        holder.error?.let { err ->
                            TextButton(
                                onClick = { holder.refresh(targetUid, albumId) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("$err，点击重试")
                            }
                        }
                        if (current.pictures.isEmpty() && current.albums.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = LanguageModeUtil.displayText(
                                        if (albumId.isBlank()) "暂无相册" else "暂无可查看的照片"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            key(current.page, holder.selectedView, albumId) {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(132.dp),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap),
                                    verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                                ) {
                                    itemsIndexed(current.albums) { _, album ->
                                        val owner = album.uid.ifBlank { targetUid }
                                        AccountListCard(
                                            modifier = Modifier.clickable {
                                                nav.navigate(
                                                    "NativeAlbums/${Uri.encode(owner)}?albumId=${Uri.encode(album.id)}&title=${Uri.encode(album.name)}"
                                                )
                                            }
                                        ) {
                                            Column {
                                                AlbumTileImage(
                                                    primaryUrl = album.coverUrl,
                                                    cookie = cookie,
                                                    contentDescription = album.name,
                                                    emptyLabel = "暂无封面",
                                                    emptyIcon = Icons.Outlined.PhotoLibrary,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .aspectRatio(1f)
                                                )
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = album.name.ifBlank { "未命名相册" },
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    if (album.picCount > 0) {
                                                        Text(
                                                            text = "${album.picCount} 张",
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    itemsIndexed(current.pictureItems) { index, pic ->
                                        AlbumTileImage(
                                            primaryUrl = pic.thumbUrl,
                                            fallbackUrl = pic.originalUrl,
                                            cookie = cookie,
                                            contentDescription = "照片 ${index + 1}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f),
                                            onOpenReady = {
                                                preview = ForumImagePreview(
                                                    urls = current.pictureItems.map { it.originalUrl },
                                                    index = index,
                                                    title = topBarTitle,
                                                    fallbackUrls = current.pictureItems.map { it.thumbUrl }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (current.totalPages > 1 || current.previousUrl != null || current.nextUrl != null) {
                            AccountPaginationBar(
                                page = current.page,
                                hasPrev = current.previousUrl != null,
                                hasNext = current.nextUrl != null,
                                enabled = !holder.loading,
                                onPrev = { holder.openPageUrl(targetUid, albumId, current.previousUrl) },
                                onNext = { holder.openPageUrl(targetUid, albumId, current.nextUrl) }
                            )
                        }
                    }
                }
            }
        }
    }
    preview?.let { ForumImagePreviewDialog(it, cookie) { preview = null } }
}

internal class SpaceWallStateHolder(
    private val repo: SpaceAccountRepository = SpaceAccountRepository(),
    private val accountKeyProvider: () -> String = ::currentSpaceMediaAccountKey,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onToast: (String) -> Unit = { message -> YamiboToast.show(message = message) }
) {
    var page by mutableStateOf<SpaceWallPage?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var composing by mutableStateOf(false)
    var replyingTo by mutableStateOf<SpaceWallComment?>(null)
    var deletingTarget by mutableStateOf<SpaceWallComment?>(null)
    var sending by mutableStateOf(false)
        private set

    private var boundAccountKey: String? = null
    private var boundUid: String? = null
    private var requestedUrl: String? = null
    private var requestVersion = 0L
    private var loadJob: Job? = null

    fun ensureLoaded(uid: String) {
        val accountKey = accountKeyProvider()
        if (boundAccountKey != accountKey || boundUid != uid || (page == null && error == null && !loading)) {
            read(uid, null)
        }
    }

    fun read(uid: String, url: String? = requestedUrl) {
        val accountKey = accountKeyProvider()
        val contextChanged = boundAccountKey != accountKey || boundUid != uid
        if (contextChanged) {
            boundAccountKey = accountKey
            boundUid = uid
            page = null
            error = null
            composing = false
            replyingTo = null
            deletingTarget = null
            requestedUrl = null
        } else if (loading && requestedUrl == url) {
            return
        }
        requestedUrl = url
        loadJob?.cancel()
        val version = ++requestVersion

        if (uid.isBlank() && url.isNullOrBlank()) {
            loading = false
            error = "需要登录后才能查看此页面"
            return
        }

        loading = true
        error = null
        loadJob = scope.launch {
            try {
                val loaded = withContext(ioDispatcher) { repo.getWall(uid, pageUrl = url) }
                if (version != requestVersion || accountKeyProvider() != accountKey) return@launch
                page = loaded
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version != requestVersion || accountKeyProvider() != accountKey) return@launch
                error = e.message?.takeIf(String::isNotBlank) ?: "留言加载失败"
            } finally {
                if (version == requestVersion && accountKeyProvider() == accountKey) {
                    loading = false
                }
            }
        }
    }

    fun send(uid: String, message: String) {
        if (sending || loading || page?.canPost != true || message.isBlank()) return
        val accountKey = accountKeyProvider()
        sending = true
        scope.launch {
            try {
                withContext(ioDispatcher) { repo.postWallComment(uid, message) }
                if (accountKeyProvider() != accountKey) return@launch
                composing = false
                onToast("留言已提交")
                read(uid, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (accountKeyProvider() == accountKey) {
                    onToast(e.message ?: "留言未确认，请先检查留言板")
                }
            } finally {
                sending = false
            }
        }
    }

    fun replyComment(uid: String, comment: SpaceWallComment, message: String) {
        if (sending || loading || comment.replyUrl.isBlank() || message.isBlank()) return
        val accountKey = accountKeyProvider()
        sending = true
        val referer = "https://bbs.yamibo.com/home.php?mod=space&uid=$uid&do=wall&mobile=no"
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repo.submitWallCommentAction(comment.replyUrl, referer, message)
                }
                if (accountKeyProvider() != accountKey) return@launch
                replyingTo = null
                onToast("回复已提交")
                read(uid, requestedUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (accountKeyProvider() == accountKey) {
                    onToast(e.message ?: "回复未确认，请先检查留言板")
                }
            } finally {
                sending = false
            }
        }
    }

    fun deleteComment(uid: String, comment: SpaceWallComment) {
        if (sending || loading || comment.deleteUrl.isBlank()) return
        val accountKey = accountKeyProvider()
        sending = true
        val referer = "https://bbs.yamibo.com/home.php?mod=space&uid=$uid&do=wall&mobile=no"
        scope.launch {
            try {
                withContext(ioDispatcher) {
                    repo.submitWallCommentAction(comment.deleteUrl, referer, null)
                }
                if (accountKeyProvider() != accountKey) return@launch
                deletingTarget = null
                onToast("留言已删除")
                read(uid, requestedUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (accountKeyProvider() == accountKey) {
                    onToast(e.message ?: "删除失败，请刷新后重试")
                }
            } finally {
                sending = false
            }
        }
    }

    fun dispose() {
        loadJob?.cancel()
    }
}

internal class WallVM : ViewModel() {
    val holder = SpaceWallStateHolder(scope = viewModelScope)

    override fun onCleared() {
        holder.dispose()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NativeWallPage(
    nav: NavController,
    uid: String,
    vm: WallVM = viewModel()
) {
    val holder = vm.holder
    val targetUid = uid.ifBlank { GlobalData.currentUid }
    val isSelf = targetUid.isNotBlank() && targetUid == GlobalData.currentUid
    val isLoggedIn = GlobalData.currentUid.isNotBlank()
    val accountKey = "${GlobalData.sessionGeneration}:$targetUid"
    val pullState = rememberPullToRefreshState()

    LaunchedEffect(accountKey, targetUid) {
        holder.ensureLoaded(targetUid)
    }

    val page = holder.page
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        AccountTopBar(if (isSelf) "我的留言板" else "留言板") { nav.popBackStack() }
        PullToRefreshBox(
            isRefreshing = holder.loading && page != null,
            onRefresh = { holder.read(targetUid) },
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = holder.loading && page != null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                holder.loading && page == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                page == null -> {
                    holder.error?.let {
                        YamiboLoadError("留言板无法打开", it, { holder.read(targetUid) })
                    }
                }
                else -> {
                    Column(Modifier.fillMaxSize()) {
                        holder.error?.let { err ->
                            TextButton(
                                onClick = { holder.read(targetUid) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("$err，点击重试")
                            }
                        }
                        if (page.comments.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = LanguageModeUtil.displayText("暂无留言"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            key(page.page) {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = AccountListCardSpacing.Edge, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                                ) {
                                    items(page.comments, key = { it.id }) { comment ->
                                        AccountListCard {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    val openAuthor: (String) -> Unit = { uid ->
                                                        nav.navigate("NativeUserProfilePage/${Uri.encode(uid)}")
                                                    }
                                                    SpaceAvatar(
                                                        comment.avatarUrl, 36,
                                                        Modifier.nativeProfileClickable(comment.authorUid, openAuthor)
                                                    )
                                                    Spacer(Modifier.width(10.dp))
                                                    Text(
                                                        text = comment.authorName.ifBlank { "匿名用户" },
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 14.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .nativeProfileClickable(comment.authorUid, openAuthor)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = comment.time,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                if (comment.quoteText.isNotBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        ForumInlineText(
                                                            text = comment.quoteText,
                                                            images = comment.quoteImages,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                            fontSize = 12.sp,
                                                            lineHeight = 18.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                ForumInlineText(
                                                    text = comment.content,
                                                    images = comment.contentImages,
                                                    fontSize = 14.sp,
                                                    lineHeight = 21.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (isLoggedIn && (comment.replyUrl.isNotBlank() || comment.deleteUrl.isNotBlank())) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.End
                                                    ) {
                                                        if (comment.replyUrl.isNotBlank()) {
                                                            TextButton(
                                                                enabled = !holder.sending,
                                                                onClick = { holder.replyingTo = comment }
                                                            ) {
                                                                Text("回复")
                                                            }
                                                        }
                                                        if (comment.deleteUrl.isNotBlank()) {
                                                            TextButton(
                                                                enabled = !holder.sending,
                                                                onClick = { holder.deletingTarget = comment }
                                                            ) {
                                                                Text("删除", color = yamiboDangerColor())
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (page.totalPages > 1 || page.previousUrl != null || page.nextUrl != null) {
                            AccountPaginationBar(
                                page = page.page,
                                hasPrev = page.previousUrl != null,
                                hasNext = page.nextUrl != null,
                                enabled = !holder.loading,
                                onPrev = { holder.read(targetUid, page.previousUrl) },
                                onNext = { holder.read(targetUid, page.nextUrl) }
                            )
                        }
                        if (page.canPost && isLoggedIn) {
                            Button(
                                onClick = { holder.composing = true },
                                enabled = !holder.loading && !holder.sending,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("写留言")
                            }
                        }
                    }
                }
            }
        }
    }

    if (holder.composing) {
        WallCommentEditorDialog(
            busy = holder.sending,
            onSubmit = { holder.send(targetUid, it) },
            onDismiss = { holder.composing = false }
        )
    }
    holder.replyingTo?.let { target ->
        WallCommentEditorDialog(
            replyTo = target,
            busy = holder.sending,
            onSubmit = { holder.replyComment(targetUid, target, it) },
            onDismiss = { holder.replyingTo = null }
        )
    }
    holder.deletingTarget?.let { target ->
        YamiboAlertDialog(
            onDismissRequest = { if (!holder.sending) holder.deletingTarget = null },
            title = { Text("确认删除留言") },
            text = { Text("确定要删除 ${target.authorName.ifBlank { "该用户" }} 的这条留言吗？") },
            confirmButton = {
                YamiboDialogTextButton(
                    enabled = !holder.sending,
                    onClick = { holder.deleteComment(targetUid, target) }
                ) {
                    Text("删除", color = yamiboDangerColor())
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !holder.sending,
                    onClick = { holder.deletingTarget = null }
                ) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
internal fun WallCommentEditorDialog(
    busy: Boolean,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
    replyTo: SpaceWallComment? = null
) {
    YamiboTextEditorDialog(
        title = if (replyTo == null) "\u5199\u7559\u8a00" else "\u56de\u590d ${replyTo.authorName.ifBlank { "\u7559\u8a00" }}",
        subtitle = replyTo?.content?.take(80),
        placeholder = if (replyTo == null) "\u8bf7\u8f93\u5165\u7559\u8a00\u5185\u5bb9" else "\u8bf7\u8f93\u5165\u56de\u590d\u5185\u5bb9",
        confirmLabel = if (replyTo == null) "\u53d1\u8868" else "\u53d1\u9001",
        busy = busy,
        showForumSmilies = true,
        onConfirm = onSubmit,
        onDismiss = onDismiss
    )
}
