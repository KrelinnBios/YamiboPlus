package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.component.yamiboCapsuleLabelAlignment
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTabRow
import org.shirakawatyu.yamibo.novel.ui.component.UnreadMessageDot
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlockedItem
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import androidx.activity.ComponentActivity
import androidx.navigation.NavController
import androidx.navigation.NavBackStackEntry
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import coil.size.Precision
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage
import org.shirakawatyu.yamibo.novel.bean.space.BlogBatchOperation
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog as AlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.yamiboMenuContentInsets
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.bean.space.SpaceTabSpec
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogSurface
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTextEditorDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboDangerColor
import org.shirakawatyu.yamibo.novel.ui.vm.SpaceListVM
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.widget.ObserveBottomBarLazyListScroll
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal fun Modifier.nativeProfileClickable(uid: String?, onOpenProfile: (String) -> Unit): Modifier {
    val profileUid = uid?.takeIf { it.all { char -> char in '0'..'9' } && (it.toLongOrNull() ?: 0L) > 0L }
        ?: return this
    return clickable(onClickLabel = "查看个人主页") { onOpenProfile(profileUid) }
}

@Composable
fun SpaceAvatar(
    url: String?,
    size: Int,
    modifier: Modifier = Modifier,
    border: BorderStroke? = null,
    avatarRetryGeneration: Int? = 0
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.dp.roundToPx() }
    val canRetryAvatar = avatarRetryGeneration != null && ForumImageSessionPolicy.isForumAvatarUrl(url)
    val candidates = remember(url, canRetryAvatar) {
        if (canRetryAvatar) spaceAvatarCandidates(url)
        else listOfNotNull(url?.takeIf(String::isNotBlank))
    }
    var state by remember(url, sizePx) { mutableStateOf(AvatarLoadState()) }
    var appliedGeneration by remember(url, sizePx) { mutableStateOf(avatarRetryGeneration) }
    LaunchedEffect(avatarRetryGeneration) {
        if (appliedGeneration != avatarRetryGeneration) {
            appliedGeneration = avatarRetryGeneration
            state = state.onRefresh(candidates.size)
        }
    }
    LaunchedEffect(state, candidates) {
        if (canRetryAvatar && state.shouldRetry(candidates.size)) {
            delay(1500)
            state = state.onRetry(candidates.size)
        }
    }
    val activeState = state
    val target = if (activeState.blocked) null else candidates.getOrNull(activeState.attempt)
    val request = remember(context, target, sizePx, activeState.retried) {
        target?.let { target ->
            ImageRequest.Builder(context)
                .data(target)
                .size(sizePx, sizePx)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    Surface(
        modifier = modifier.size(size.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = border
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { error ->
                    if (state == activeState) {
                        val failure = error.result.throwable
                        ForumImageSessionPolicy.recordAvatarFailure(url, failure)
                        state = state.onFailure(
                            retryable = canRetryAvatar &&
                                ForumImageSessionPolicy.isRetryableAvatarFailure(failure),
                            stop = ForumImageSessionPolicy.shouldStopImageFallback(failure)
                        )
                    }
                },
                onSuccess = { if (state == activeState) state = state.copy(loaded = true) },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size((size * 0.56f).dp)
                )
            }
        }
    }
}

internal const val BLOG_REFRESH_ON_RETURN = "blog_refresh_on_return"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeSpaceListPage(
    title: String,
    tabs: List<SpaceTabSpec>,
    navController: NavController,
    uid: String = "",
    showBottomNavBar: Boolean = false,
    initialTabIndex: Int = 0,
    useSelectedTabAsTitle: Boolean = false,
    showCategories: Boolean = false,
    onTopBarAction: (() -> Unit)? = null,
    onActionClick: (String) -> Unit = {},
    onItemClick: (SpaceListItem) -> Unit
) {
    val componentColors = yamiboComponentColors()
    val headerColor = componentColors.topBarContainer
    val headerContent = componentColors.topBarContent
    var selectedTab by rememberSaveable {
        mutableIntStateOf(initialTabIndex.coerceIn(tabs.indices))
    }
    var selectedCategoryId by rememberSaveable { mutableStateOf("") }
    var selectedFriendUid by rememberSaveable { mutableStateOf("") }
    var spaceBlockTarget by remember { mutableStateOf<NativeForumBlockTarget?>(null) }
    val blocklistEnabled by ForumBlocklistManager.enabled.collectAsState()
    val blockedItems by ForumBlocklistManager.items.collectAsState()
    LaunchedEffect(Unit) { ForumBlocklistManager.initialize() }
    var blogMenuTarget by remember { mutableStateOf<SpaceListItem.Blog?>(null) }
    var blogManageMode by remember { mutableStateOf(false) }
    var selectedBlogIds by remember { mutableStateOf(emptySet<String>()) }
    var blogDeleteTargets by remember { mutableStateOf<List<SpaceListItem.Blog>>(emptyList()) }
    var doingReplyTarget by remember { mutableStateOf<DoingActionTarget?>(null) }
    var doingDeleteTarget by remember { mutableStateOf<DoingActionTarget?>(null) }
    var showCreateDoingDialog by remember { mutableStateOf(false) }
    val viewModel: SpaceListVM = viewModel(
        key = "SpaceList-${tabs.joinToString("-") { it.request.kind.name }}-$uid",
        factory = SpaceListVM.Factory(uid)
    )
    val baseRequest = tabs[selectedTab.coerceIn(tabs.indices)].request
    val currentRequest = baseRequest.copy(categoryId = selectedCategoryId, fuid = selectedFriendUid)
    val baseState = viewModel.stateFor(baseRequest)
    val state = viewModel.stateFor(currentRequest)
    val isSelfSpace = uid.isBlank() || uid == org.shirakawatyu.yamibo.novel.global.GlobalData.currentUid
    val isOwnList = isSelfSpace && baseRequest.view == "me"
    val canManageBlogs = isOwnList && baseRequest.kind == SpacePageKind.BLOG
    fun SpaceListItem.otherUserBlockTarget() = spaceBlockTarget()?.takeUnless {
        isOwnList || (it.authorUid.isNotBlank() && it.authorUid == GlobalData.currentUid)
    }
    val visibleItems = remember(state.items, blocklistEnabled, blockedItems) {
        state.items.filterNot { item ->
            item.spaceBlockTarget()?.let {
                isBlocked(it.type, it.id, it.authorUid, blocklistEnabled, blockedItems)
            } ?: false
        }
    }
    val currentBlogs = visibleItems.filterIsInstance<SpaceListItem.Blog>()
    val loadingPastHidden = visibleItems.isEmpty() && state.items.isNotEmpty() &&
        state.hasMore && state.error == null
    if (loadingPastHidden && !state.isLoading) {
        LaunchedEffect(currentRequest, state.nextUrl ?: state.page) {
            viewModel.loadMore(currentRequest, append = true)
        }
    }

    // The destination owns this composition, even when another entry is current during navigation.
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    val isMessageTab = currentRequest.kind == SpacePageKind.PRIVATE_MESSAGE ||
        currentRequest.kind == SpacePageKind.NOTICE
    LaunchedEffect(currentRequest, entry) {
        if (isMessageTab && entry != null) {
            entry.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.load(currentRequest, refresh = true)
            }
        } else if (currentRequest.kind in setOf(SpacePageKind.BLOG, SpacePageKind.DOING)) {
            // Changing tabs is not a navigation lifecycle event. Start the selected tab
            // immediately; only the editor-return signal waits for the destination to resume.
            viewModel.activateSpaceContentTab(currentRequest)
            if (entry != null && currentRequest.kind == SpacePageKind.BLOG) {
                entry.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    if (entry.savedStateHandle.remove<Boolean>(BLOG_REFRESH_ON_RETURN) == true) {
                        viewModel.refreshAfterBlogEditor(currentRequest)
                    }
                }
            }
        } else {
            viewModel.load(currentRequest)
        }
    }

    val pullState = rememberPullToRefreshState()
    val refreshScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var avatarRetryGeneration by remember(currentRequest) { mutableIntStateOf(0) }
    val bottomNavBarVM: BottomNavBarVM? = if (showBottomNavBar) {
        viewModel(viewModelStoreOwner = LocalContext.current as ComponentActivity)
    } else {
        null
    }
    bottomNavBarVM?.let { navVM ->
        ObserveBottomBarLazyListScroll(listState, navVM)
        LaunchedEffect(navVM, currentRequest) {
            navVM.refreshEvent.collect { index ->
                if (index == 3) {
                    avatarRetryGeneration++
                    viewModel.load(currentRequest, refresh = true)
                }
            }
        }
    }
    LaunchedEffect(currentRequest, state.isLoading, state.error) {
        if (isMessageTab && !state.isLoading && state.error == null) bottomNavBarVM?.refreshMessageBadge()
    }
    val refreshing = state.isLoading && state.items.isNotEmpty()
    val systemNavigationPadding = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val bottomBarPadding = when {
        !showBottomNavBar -> 0.dp
        bottomNavBarVM?.bottomBarScrollSuppressed == true -> systemNavigationPadding
        else -> systemNavigationPadding + 52.dp
    }

    LaunchedEffect(currentRequest) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = bottomBarPadding)
    ) {
        Surface(color = headerColor, contentColor = headerContent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (blogManageMode) {
                            blogManageMode = false
                            selectedBlogIds = emptySet()
                        } else {
                            navController.popBackStack()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = headerContent
                    )
                }
                Text(
                    text = if (blogManageMode) {
                        "${localizedUiText("管理日志")} (${selectedBlogIds.size})"
                    } else if (useSelectedTabAsTitle) {
                        localizedUiText(tabs[selectedTab.coerceIn(tabs.indices)].label)
                    } else {
                        localizedUiText(title)
                    },
                    color = headerContent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                val showDoingCreateAction = isSelfSpace && baseRequest.kind == SpacePageKind.DOING &&
                    org.shirakawatyu.yamibo.novel.global.GlobalData.currentUid.isNotBlank()
                if (!blogManageMode && (onTopBarAction != null || showDoingCreateAction)) {
                    IconButton(
                        onClick = {
                            if (showDoingCreateAction) showCreateDoingDialog = true
                            else {
                                onTopBarAction?.invoke()
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "新增", tint = headerContent)
                    }
                }
                if (canManageBlogs && (currentBlogs.isNotEmpty() || blogManageMode)) {
                    IconButton(
                        enabled = !viewModel.actionBusy,
                        onClick = {
                            blogManageMode = !blogManageMode
                            selectedBlogIds = emptySet()
                        }
                    ) {
                        Icon(
                            imageVector = if (blogManageMode) Icons.Default.Close
                            else Icons.Default.Checklist,
                            contentDescription = if (blogManageMode) "退出管理" else "管理日志",
                            tint = headerContent
                        )
                    }
                }
            }
        }
        if (!blogManageMode && tabs.size > 1) {
            YamiboTabRow(
                labels = tabs.map { it.label },
                unreadIndices = tabs.mapIndexedNotNull { index, tab ->
                    val unread = when (tab.request.kind) {
                        SpacePageKind.PRIVATE_MESSAGE -> GlobalData.hasNewPrivateMessage ||
                            viewModel.stateFor(tab.request).items.any { it is SpaceListItem.PrivateMessage && it.isUnread }
                        SpacePageKind.NOTICE -> GlobalData.hasNewNotice || viewModel.hasUnreadNotices ||
                            viewModel.stateFor(tab.request).items.any { it is SpaceListItem.Notice && it.isUnread }
                        else -> false
                    }
                    index.takeIf { unread }
                }.toSet(),
                selectedIndex = selectedTab,
                onSelect = { index ->
                    if (selectedTab != index) {
                        selectedCategoryId = ""
                        selectedFriendUid = ""
                        selectedBlogIds = emptySet()
                        selectedTab = index
                    }
                }
            )
        }
        val hasCategoryRow = !blogManageMode && showCategories && baseState.categories.isNotEmpty()
        val hasFriendFilterRow = !blogManageMode && showCategories &&
            baseRequest.kind == SpacePageKind.BLOG && baseRequest.view == "we" &&
            baseState.friendFilters.isNotEmpty()
        val hasFilterSection = hasCategoryRow || hasFriendFilterRow
        if (hasFilterSection) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasCategoryRow) {
                    val selectedCategoryIndex = remember(selectedCategoryId, baseState.categories) {
                        if (selectedCategoryId.isBlank()) 0
                        else {
                            val idx = baseState.categories.indexOfFirst { it.id == selectedCategoryId }
                            if (idx >= 0) idx + 1 else 0
                        }
                    }
                    val categoryRowState = rememberCenteredLazyListState(
                        selectedIndex = selectedCategoryIndex,
                        itemCount = baseState.categories.size + 1,
                        resetKey = selectedTab
                    )
                    LazyRow(
                        state = categoryRowState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item("cat-all") {
                            SpaceCategoryChip(
                                name = localizedUiText("全部"),
                                selected = selectedCategoryId.isBlank(),
                                onClick = { selectedCategoryId = "" }
                            )
                        }
                        items(baseState.categories, key = { "cat-${it.id}" }) { category ->
                            SpaceCategoryChip(
                                name = category.name,
                                selected = selectedCategoryId == category.id,
                                onClick = { selectedCategoryId = category.id }
                            )
                        }
                    }
                }
                if (hasFriendFilterRow) {
                    val selectedFriendIndex = remember(selectedFriendUid, baseState.friendFilters) {
                        if (selectedFriendUid.isBlank()) 0
                        else {
                            val idx = baseState.friendFilters.indexOfFirst { it.uid == selectedFriendUid }
                            if (idx >= 0) idx + 1 else 0
                        }
                    }
                    val friendRowState = rememberLazyListState()
                    LaunchedEffect(selectedTab, selectedFriendIndex, baseState.friendFilters.size) {
                        val layout = friendRowState.layoutInfo
                        val item = layout.visibleItemsInfo.firstOrNull { it.index == selectedFriendIndex }
                        if (item == null) {
                            if (selectedFriendIndex == 0) friendRowState.scrollToItem(0)
                            else friendRowState.animateScrollToItem(selectedFriendIndex)
                        } else {
                            val start = layout.viewportStartOffset + layout.beforeContentPadding
                            val end = layout.viewportEndOffset - layout.afterContentPadding
                            val delta = when {
                                item.offset < start -> item.offset - start
                                item.offset + item.size > end -> item.offset + item.size - end
                                else -> 0
                            }
                            if (delta != 0) friendRowState.animateScrollBy(delta.toFloat())
                        }
                    }
                    LazyRow(
                        state = friendRowState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item("friend-all") {
                            SpaceCategoryChip(localizedUiText("全部好友"), selectedFriendUid.isBlank()) {
                                selectedFriendUid = ""
                            }
                        }
                        items(baseState.friendFilters, key = { "friend-${it.uid}" }) { friend ->
                            SpaceCategoryChip(friend.name, selectedFriendUid == friend.uid) {
                                selectedFriendUid = friend.uid
                            }
                        }
                    }
                }
            }
        }

        val failure = state.error?.takeIf {
            it.contains("登录") || it.contains("隐私")
        } ?: "加载失败，请稍后重试"
        if (state.error != null && visibleItems.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(failure, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    if (state.appendFailed) viewModel.loadMore(currentRequest, append = true)
                    else {
                        avatarRetryGeneration++
                        viewModel.load(currentRequest, refresh = true)
                    }
                }) { Text("重试") }
            }
        }
        when {
            loadingPastHidden || (state.isLoading && visibleItems.isEmpty()) -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            state.error != null && visibleItems.isEmpty() -> {
                YamiboLoadError(
                    title = "页面无法打开",
                    message = failure,
                    onRetry = {
                        if (state.appendFailed) viewModel.loadMore(currentRequest, append = true)
                        else {
                            avatarRetryGeneration++
                            viewModel.load(currentRequest, refresh = true)
                        }
                    }
                )
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize()) content@{
                    if (visibleItems.isEmpty()) {
                        Text(
                            text = "暂无内容",
                            modifier = Modifier.align(Alignment.Center),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                        // 空的私信和提醒列表也要能下拉检查新消息。
                        if (!isMessageTab && currentRequest.kind !in setOf(SpacePageKind.BLOG, SpacePageKind.DOING)) return@content
                    }
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = {
                            avatarRetryGeneration++
                            viewModel.load(currentRequest, refresh = true)
                            if (isMessageTab) refreshScope.launch { bottomNavBarVM?.refreshMessageBadge() }
                        },
                        state = pullState,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullState,
                                isRefreshing = refreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    ) {
                        val shouldGroupThreads = currentRequest.kind == SpacePageKind.USER_THREAD &&
                            (currentRequest.type == "reply" || currentRequest.type == "postcomment")
                        val friendColumns = if (LocalConfiguration.current.screenWidthDp >= 600) 3 else 2
                        val displayItems = remember(visibleItems, shouldGroupThreads, currentRequest.kind, friendColumns) {
                            when {
                                shouldGroupThreads -> groupSpaceItems(visibleItems)
                                currentRequest.kind == SpacePageKind.FRIEND -> {
                                    visibleItems.filterIsInstance<SpaceListItem.Friend>()
                                        .chunked(friendColumns)
                                        .map(SpaceDisplayItem::FriendRow)
                                }
                                else -> visibleItems.map(SpaceDisplayItem::Single)
                            }
                        }

                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap),
                            contentPadding = PaddingValues(
                                start = AccountListCardSpacing.Edge,
                                end = AccountListCardSpacing.Edge,
                                top = if (hasFilterSection) 0.dp else 10.dp,
                                bottom = if (blogManageMode) 96.dp else 20.dp
                            )
                        ) {
                        itemsIndexed(displayItems, key = { index, displayItem ->
                            when (displayItem) {
                                is SpaceDisplayItem.Single -> when (val item = displayItem.item) {
                                    is SpaceListItem.PrivateMessage -> "pm-${item.touid}-$index"
                                    is SpaceListItem.Notice -> "notice-${item.url}-$index"
                                    is SpaceListItem.Friend -> "friend-${item.uid}-$index"
                                    is SpaceListItem.Doing -> "doing-${item.uid}-${item.time}-$index"
                                    is SpaceListItem.Blog -> "blog-${item.blogId}-$index"
                                    is SpaceListItem.UserThread -> "thread-${item.tid}-${item.url}-$index"
                                }
                                is SpaceDisplayItem.ThreadGroup -> "group-${displayItem.tid}-$index"
                                is SpaceDisplayItem.FriendRow -> "friend-row-${displayItem.items.joinToString("-") { it.uid }}-$index"
                            }
                        }) { index, displayItem ->
                            when (displayItem) {
                                is SpaceDisplayItem.Single -> {
                                    val item = displayItem.item
                                    val blog = item as? SpaceListItem.Blog
                                    val isSelected = blog?.blogId in selectedBlogIds
                                    val blockTarget = item.otherUserBlockTarget()?.takeIf {
                                        it.id.toLongOrNull()?.let { id -> id > 0 } == true ||
                                            (it.authorUid.toLongOrNull()?.let { id -> id > 0 } == true &&
                                                it.authorName.isNotBlank())
                                    }
                                    SpaceListItemRow(
                                        item = item,
                                        onClick = {
                                            if (blogManageMode && blog != null) {
                                                selectedBlogIds = if (isSelected) {
                                                    selectedBlogIds - blog.blogId
                                                } else {
                                                    selectedBlogIds + blog.blogId
                                                }
                                            } else {
                                                if (item is SpaceListItem.Notice) viewModel.readNotice(currentRequest, item)
                                                onItemClick(item)
                                            }
                                        },
                                        onDoingReply = { doingReplyTarget = it },
                                        onDoingDelete = { doingDeleteTarget = it },
                                        onOpenProfile = { navController.navigate("NativeUserProfilePage/$it") },
                                        showBlogAuthor = baseRequest.view != "me",
                                        avatarRetryGeneration = avatarRetryGeneration,
                                        blogManageMode = blogManageMode && blog != null,
                                        blogSelected = isSelected,
                                        onDoingLongClick = blockTarget?.let { target -> { spaceBlockTarget = target } },
                                        onBlogLongClick = if (!blogManageMode && item is SpaceListItem.Blog &&
                                            (item.editUrl.isNotBlank() || item.stickUrl.isNotBlank() || item.deleteUrl.isNotBlank())
                                        ) {
                                            {
                                                blogMenuTarget = item
                                                viewModel.loadBlogMenuItem(item) { loaded ->
                                                    if (blogMenuTarget?.blogId == loaded.blogId) {
                                                        blogMenuTarget = loaded
                                                    }
                                                }
                                            }
                                        } else if (!blogManageMode && blockTarget != null) {
                                            { spaceBlockTarget = blockTarget }
                                        } else null
                                    )
                                }
                                is SpaceDisplayItem.ThreadGroup -> {
                                    UserThreadGroupCard(
                                        group = displayItem,
                                        onTitleClick = {
                                            onItemClick(
                                                displayItem.items.first().copy(
                                                    url = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=${displayItem.tid}&mobile=no",
                                                    postId = ""
                                                )
                                            )
                                        },
                                        onItemClick = onItemClick
                                    )
                                }
                                is SpaceDisplayItem.FriendRow -> {
                                    FriendGridRow(
                                        items = displayItem.items,
                                        columns = friendColumns,
                                        onItemClick = onItemClick
                                    )
                                }
                            }
                            if (index >= displayItems.lastIndex - 2 && state.hasMore &&
                                !state.isLoading && state.error == null) {
                                LaunchedEffect(currentRequest, state.nextUrl ?: state.page) {
                                    viewModel.loadMore(currentRequest, append = true)
                                }
                            }
                        }
                        if (state.isLoadingMore) {
                            item(key = "loading-more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                }
                            }
                        }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = blogManageMode,
                        enter = androidx.compose.animation.slideInVertically(
                            initialOffsetY = { it + 100 }
                        ),
                        exit = androidx.compose.animation.slideOutVertically(
                            targetOffsetY = { it + 100 }
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 24.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 3.dp,
                            border = BorderStroke(
                                2.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val allSelected = currentBlogs.isNotEmpty() &&
                                    currentBlogs.all { it.blogId in selectedBlogIds }
                                BlogManageActionButton(
                                    label = if (allSelected) "取消" else "全选",
                                    icon = Icons.Default.SelectAll,
                                    enabled = !viewModel.actionBusy,
                                    onClick = {
                                        selectedBlogIds = if (allSelected) emptySet()
                                        else currentBlogs.map { it.blogId }.toSet()
                                    }
                                )
                                BlogManageActionButton(
                                    label = "全站",
                                    icon = Icons.Default.Public,
                                    enabled = selectedBlogIds.isNotEmpty() && !viewModel.actionBusy,
                                    onClick = {
                                        viewModel.submitBlogBatchAction(
                                            currentRequest,
                                            currentBlogs.filter { it.blogId in selectedBlogIds },
                                            BlogBatchOperation.PUBLIC
                                        ) { message, success ->
                                            YamiboToast.show(message = message)
                                            if (success) selectedBlogIds = emptySet()
                                        }
                                    }
                                )
                                BlogManageActionButton(
                                    label = "好友",
                                    icon = Icons.Default.Group,
                                    enabled = selectedBlogIds.isNotEmpty() && !viewModel.actionBusy,
                                    onClick = {
                                        viewModel.submitBlogBatchAction(
                                            currentRequest,
                                            currentBlogs.filter { it.blogId in selectedBlogIds },
                                            BlogBatchOperation.FRIENDS
                                        ) { message, success ->
                                            YamiboToast.show(message = message)
                                            if (success) selectedBlogIds = emptySet()
                                        }
                                    }
                                )
                                BlogManageActionButton(
                                    label = "自己",
                                    icon = Icons.Default.Lock,
                                    enabled = selectedBlogIds.isNotEmpty() && !viewModel.actionBusy,
                                    onClick = {
                                        viewModel.submitBlogBatchAction(
                                            currentRequest,
                                            currentBlogs.filter { it.blogId in selectedBlogIds },
                                            BlogBatchOperation.PRIVATE
                                        ) { message, success ->
                                            YamiboToast.show(message = message)
                                            if (success) selectedBlogIds = emptySet()
                                        }
                                    }
                                )
                                BlogManageActionButton(
                                    label = "删除",
                                    icon = Icons.Default.Delete,
                                    enabled = selectedBlogIds.isNotEmpty() && !viewModel.actionBusy,
                                    danger = true,
                                    onClick = {
                                        blogDeleteTargets = currentBlogs.filter {
                                            it.blogId in selectedBlogIds
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                spaceBlockTarget?.let { NativeBlockMenuV2(it) { spaceBlockTarget = null } }
                blogMenuTarget?.let { target ->
                    BlogActionMenu(
                        target = target,
                        onDismiss = { blogMenuTarget = null },
                        busy = viewModel.actionBusy,
                        onBlock = target.otherUserBlockTarget()?.takeIf {
                            it.id.toLongOrNull()?.let { id -> id > 0 } == true
                        }?.let { blockTarget ->
                            {
                                blogMenuTarget = null
                                spaceBlockTarget = blockTarget
                            }
                        },
                        onAction = { action ->
                            when (action) {
                                BlogMenuActionType.EDIT -> {
                                    blogMenuTarget = null
                                    onActionClick(target.editUrl)
                                }
                                BlogMenuActionType.DELETE -> {
                                    blogMenuTarget = null
                                    blogDeleteTargets = listOf(target)
                                }
                                BlogMenuActionType.PIN -> {
                                    viewModel.submitBlogBatchAction(
                                        currentRequest,
                                        listOf(target),
                                        BlogBatchOperation.PIN
                                    ) { message, success ->
                                        YamiboToast.show(message = message)
                                        if (success) blogMenuTarget = null
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    doingReplyTarget?.let { target ->
        DoingReplyDialog(
            target = target,
            busy = viewModel.actionBusy,
            onDismiss = { if (!viewModel.actionBusy) doingReplyTarget = null },
            onSubmit = { message ->
                viewModel.submitDoingAction(currentRequest, target.actionUrl, message) { result, success ->
                    YamiboToast.show(message = result)
                    if (success) doingReplyTarget = null
                }
            }
        )
    }
    doingDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!viewModel.actionBusy) doingDeleteTarget = null },
            title = { Text(target.title) },
            text = { Text("确定删除${target.label}吗？") },
            confirmButton = {
                YamiboDialogTextButton(
                    enabled = !viewModel.actionBusy,
                    onClick = {
                        viewModel.submitDoingAction(currentRequest, target.actionUrl) { result, success ->
                            YamiboToast.show(message = result)
                            if (success) doingDeleteTarget = null
                        }
                    }
                ) { Text(if (viewModel.actionBusy) "删除中" else "删除", color = yamiboDangerColor()) }
            },
            dismissButton = {
                TextButton(enabled = !viewModel.actionBusy, onClick = { doingDeleteTarget = null }) {
                    Text("取消")
                }
            }
        )
    }
    if (showCreateDoingDialog) {
        DoingCreateDialog(
            busy = viewModel.actionBusy,
            onDismiss = { if (!viewModel.actionBusy) showCreateDoingDialog = false },
            onSubmit = { text ->
                viewModel.createDoing(currentRequest, text) { message, success ->
                    YamiboToast.show(message = message)
                    if (success) showCreateDoingDialog = false
                }
            }
        )
    }
    if (blogDeleteTargets.isNotEmpty()) {
        val count = blogDeleteTargets.size
        AlertDialog(
            onDismissRequest = {
                if (!viewModel.actionBusy) blogDeleteTargets = emptyList()
            },
            title = { Text(if (count == 1) "删除日志" else "批量删除日志") },
            text = {
                Text(
                    if (count == 1) "确定删除《${blogDeleteTargets.first().title}》吗？"
                    else "确定删除选中的 $count 篇日志吗？删除后无法恢复。"
                )
            },
            confirmButton = {
                YamiboDialogTextButton(
                    enabled = !viewModel.actionBusy,
                    onClick = {
                        viewModel.submitBlogBatchAction(
                            currentRequest,
                            blogDeleteTargets,
                            BlogBatchOperation.DELETE
                        ) { message, success ->
                            YamiboToast.show(message = message)
                            if (success) {
                                selectedBlogIds = emptySet()
                                blogDeleteTargets = emptyList()
                            }
                        }
                    }
                ) {
                    Text(
                        if (viewModel.actionBusy) "删除中" else "删除",
                        color = yamiboDangerColor()
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !viewModel.actionBusy,
                    onClick = { blogDeleteTargets = emptyList() }
                ) { Text("取消") }
            }
        )
    }
}

private sealed class SpaceDisplayItem {
    data class Single(val item: SpaceListItem) : SpaceDisplayItem()
    data class ThreadGroup(
        val tid: String,
        val title: String,
        val forumName: String,
        val items: List<SpaceListItem.UserThread>
    ) : SpaceDisplayItem()
    data class FriendRow(val items: List<SpaceListItem.Friend>) : SpaceDisplayItem()
}

private fun groupSpaceItems(items: List<SpaceListItem>): List<SpaceDisplayItem> {
    val groups = linkedMapOf<String, MutableList<SpaceListItem.UserThread>>()
    val order = mutableListOf<String>()
    val singles = linkedMapOf<String, SpaceListItem>()

    items.forEachIndexed { index, item ->
        if (item is SpaceListItem.UserThread) {
            val key = "thread:${item.tid}"
            if (key !in groups) order += key
            groups.getOrPut(key) { mutableListOf() }.add(item)
        } else {
            val key = "single:$index"
            order += key
            singles[key] = item
        }
    }

    return order.map { key ->
        if (key.startsWith("thread:")) {
            val group = groups.getValue(key)
            val first = group.first()
            SpaceDisplayItem.ThreadGroup(first.tid, first.title, first.forumName, group.toList())
        } else {
            SpaceDisplayItem.Single(singles.getValue(key))
        }
    }
}

internal fun SpaceListItem.spaceBlockTarget(): NativeForumBlockTarget? = when (this) {
    is SpaceListItem.Blog -> NativeForumBlockTarget(
        ForumBlockedItem.TYPE_BLOG, blogId, title, authorUid, authorName
    )
    is SpaceListItem.Doing -> NativeForumBlockTarget(
        ForumBlockedItem.TYPE_DOING, doId, content.take(100), uid, name
    )
    else -> null
}

@Composable
private fun SpaceListItemRow(
    item: SpaceListItem,
    onClick: () -> Unit,
    onDoingReply: (DoingActionTarget) -> Unit,
    onDoingDelete: (DoingActionTarget) -> Unit,
    onOpenProfile: (String) -> Unit,
    showBlogAuthor: Boolean,
    avatarRetryGeneration: Int,
    blogManageMode: Boolean,
    blogSelected: Boolean,
    onDoingLongClick: (() -> Unit)?,
    onBlogLongClick: (() -> Unit)?
) {
    when (item) {
        is SpaceListItem.PrivateMessage -> PmItemRow(item, onClick, onOpenProfile)
        is SpaceListItem.Notice -> NoticeItemRow(item, onClick)
        is SpaceListItem.Friend -> FriendItemRow(item, onClick)
        is SpaceListItem.Doing -> DoingItemRow(item, onDoingReply, onDoingDelete, onOpenProfile, onDoingLongClick, avatarRetryGeneration)
        is SpaceListItem.Blog -> BlogItemRow(
            item = item,
            showAuthor = showBlogAuthor,
            avatarRetryGeneration = avatarRetryGeneration,
            onClick = onClick,
            onOpenProfile = onOpenProfile,
            onLongClick = onBlogLongClick,
            isManageMode = blogManageMode,
            isSelected = blogSelected
        )
        is SpaceListItem.UserThread -> UserThreadItemRow(item, onClick)
    }
}

@Composable
internal fun PmItemRow(
    item: SpaceListItem.PrivateMessage,
    onClick: () -> Unit,
    onOpenProfile: (String) -> Unit
) {
    AccountListCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpaceAvatar(item.avatarUrl, 46, Modifier.nativeProfileClickable(item.touid, onOpenProfile))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).nativeProfileClickable(item.touid, onOpenProfile)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (item.isUnread) {
                        UnreadMessageDot()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = item.time,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append(item.summary)
                        if (item.messageCount.isNotBlank()) {
                            if (isNotBlank()) append("  ·  ")
                            append("共 ")
                            append(item.messageCount)
                            append(" 条")
                        }
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun NoticeItemRow(item: SpaceListItem.Notice, onClick: () -> Unit) {
    AccountListCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpaceAvatar(item.avatarUrl, 42)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    if (item.isUnread) {
                        UnreadMessageDot()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = item.time,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1
                    )
                }
                if (item.summary.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.summary,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendGridRow(
    items: List<SpaceListItem.Friend>,
    columns: Int,
    onItemClick: (SpaceListItem.Friend) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
    ) {
        items.forEach { item ->
            FriendGridCard(
                item = item,
                onClick = { onItemClick(item) },
                modifier = Modifier.weight(1f)
            )
        }
        repeat((columns - items.size).coerceAtLeast(0)) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun FriendGridCard(
    item: SpaceListItem.Friend,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AccountListCard(modifier = modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpaceAvatar(item.avatarUrl, 42)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.statusText.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.statusText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendItemRow(item: SpaceListItem.Friend, onClick: () -> Unit) {
    FriendGridCard(item = item, onClick = onClick, modifier = Modifier.fillMaxWidth())
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun DoingItemRow(
    item: SpaceListItem.Doing,
    onReply: (DoingActionTarget) -> Unit,
    onDelete: (DoingActionTarget) -> Unit,
    onProfile: (String) -> Unit,
    onLongClick: (() -> Unit)?,
    avatarRetryGeneration: Int = 0
) {
    AccountListCard(
        modifier = if (onLongClick != null) Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick)
            else Modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            SpaceCompactAuthorHeader(
                avatarUrl = item.avatarUrl,
                authorName = item.name,
                time = item.time,
                avatarRetryGeneration = avatarRetryGeneration,
                onOpenProfile = item.uid.takeIf { it.all { char -> char in '0'..'9' } && (it.toLongOrNull() ?: 0L) > 0L }
                    ?.let { uid -> { onProfile(uid) } }
            ) {
                if (item.replyUrl.isNotBlank()) {
                    SpaceCompactActionButton(
                        label = "回复",
                        onClick = {
                            onReply(
                                DoingActionTarget(
                                    "回复 ${item.name}",
                                    "这条记录",
                                    item.replyUrl
                                )
                            )
                        }
                    )
                }
                if (item.deleteUrl.isNotBlank()) {
                    SpaceCompactActionButton(
                        label = "删除",
                        danger = true,
                        onClick = {
                            onDelete(
                                DoingActionTarget(
                                    "删除记录",
                                    "这条记录",
                                    item.deleteUrl
                                )
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            ForumInlineText(
                text = item.content,
                images = item.contentImages,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
            if (item.comments.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item.comments.forEach { comment ->
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(comment.authorName.ifBlank { "未知用户" },
                                        Modifier.weight(1f, fill = false).clickable(enabled = comment.authorUid.isNotBlank()) {
                                            onProfile(comment.authorUid)
                                        }, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium)
                                    if (comment.replyToName.isNotBlank()) {
                                        Text(" 回复 ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(comment.replyToName,
                                            Modifier.weight(1f, fill = false).clickable(enabled = comment.replyToUid.isNotBlank()) {
                                                onProfile(comment.replyToUid)
                                            }, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                        if (comment.repliesToRecord) Text("（楼主）", fontSize = 12.sp)
                                    }
                                }
                                ForumInlineText(
                                    text = comment.content,
                                    images = comment.contentImages,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = comment.time,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (comment.replyUrl.isNotBlank()) {
                                        SpaceCompactActionButton(
                                            label = "回复",
                                            onClick = {
                                                onReply(
                                                    DoingActionTarget(
                                                        "回复 ${comment.authorName}",
                                                        "这条评论",
                                                        comment.replyUrl
                                                    )
                                                )
                                            }
                                        )
                                    }
                                    if (comment.deleteUrl.isNotBlank()) {
                                        SpaceCompactActionButton(
                                            label = "删除",
                                            danger = true,
                                            onClick = {
                                                onDelete(
                                                    DoingActionTarget(
                                                        "删除评论",
                                                        "这条评论",
                                                        comment.deleteUrl
                                                    )
                                                )
                                            }
                                        )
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

@Composable
internal fun SpaceCompactAuthorHeader(
    avatarUrl: String?,
    authorName: String,
    time: String,
    onOpenProfile: (() -> Unit)?,
    avatarRetryGeneration: Int? = 0,
    actions: @Composable () -> Unit = {}
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val profileClick = if (onOpenProfile != null) Modifier.clickable(onClickLabel = "查看个人主页", onClick = onOpenProfile)
            else Modifier
        SpaceAvatar(avatarUrl, 36, Modifier.clip(CircleShape).then(profileClick),
            avatarRetryGeneration = avatarRetryGeneration)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            Text(
                text = authorName,
                modifier = profileClick,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (onOpenProfile != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (time.isNotBlank()) {
                Text(
                    text = time,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

@Composable
internal fun SpaceCompactActionButton(
    label: String,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false,
            color = if (danger) {
                yamiboDangerColor().copy(alpha = 0.82f)
            } else {
                MaterialTheme.colorScheme.primary
            }
        )
    }
}

internal data class DoingActionTarget(
    val title: String,
    val label: String,
    val actionUrl: String
)

@Composable
internal fun ForumInlineText(
    text: String,
    images: List<ForumInlineImage>,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    cacheOnly: Boolean = false
) {
    if (images.isEmpty()) {
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = lineHeight,
            color = color,
            modifier = modifier
        )
        return
    }

    var missing by remember(images, cacheOnly) { mutableStateOf(emptySet<String>()) }
    val inlineContent = linkedMapOf<String, InlineTextContent>()
    val annotatedText = buildAnnotatedString {
        var cursor = 0
        images.sortedBy(ForumInlineImage::offset).forEachIndexed { index, image ->
            // 缓存未命中或转换简繁后占位文字已错位时，保留原文。
            if (cacheOnly && (image.url in missing || image.offset < cursor ||
                !text.startsWith(image.alternateText, image.offset))) return@forEachIndexed
            val start = image.offset.coerceIn(cursor, text.length)
            if (start > cursor) append(text.substring(cursor, start))
            val id = "forum-image-$index"
            inlineContent[id] = InlineTextContent(
                placeholder = Placeholder(
                    width = fontSize * 1.35f,
                    height = fontSize * 1.35f,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(image.url)
                        .apply { if (cacheOnly) networkCachePolicy(CachePolicy.DISABLED) }
                        .crossfade(false)
                        .build(),
                    onError = { if (cacheOnly) missing = missing + image.url },
                    contentDescription = image.alternateText,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            appendInlineContent(id, image.alternateText)
            cursor = (start + image.alternateText.length).coerceAtMost(text.length)
        }
        if (cursor < text.length) append(text.substring(cursor))
    }
    Text(
        text = annotatedText,
        inlineContent = inlineContent,
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = color,
        modifier = modifier
    )
}

@Composable
internal fun DoingCreateDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    YamiboTextEditorDialog(
        title = "发布记录",
        subtitle = "写下此刻的想法",
        placeholder = "输入记录内容",
        confirmLabel = "发布",
        busy = busy,
        minLines = 3,
        maxLines = 6,
        showForumSmilies = true,
        onDismiss = onDismiss,
        onConfirm = onSubmit
    )
}

@Composable
private fun DoingReplyDialog(
    target: DoingActionTarget,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    YamiboTextEditorDialog(
        title = target.title,
        placeholder = "请输入回复内容",
        confirmLabel = "发表回复",
        busy = busy,
        maximumLength = 200,
        minLines = 4,
        maxLines = 8,
        showForumSmilies = true,
        onDismiss = onDismiss,
        onConfirm = onSubmit
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BlogItemRow(
    item: SpaceListItem.Blog,
    showAuthor: Boolean,
    avatarRetryGeneration: Int,
    onClick: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onLongClick: (() -> Unit)?,
    isManageMode: Boolean,
    isSelected: Boolean
) {
    val hapticFeedback = LocalHapticFeedback.current
    val cardModifier = Modifier
        .fillMaxWidth()
    AccountListCard(
        modifier = if (onLongClick != null) {
            cardModifier.combinedClickable(
                onClick = onClick,
                onLongClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
        } else {
            cardModifier.clickable(onClick = onClick)
        },
        selected = isManageMode && isSelected
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isManageMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = if (isManageMode) 2.dp else AccountListCardSpacing.ContentHorizontal,
                    top = AccountListCardSpacing.ContentVertical,
                    end = if (item.isPinned) 42.dp else AccountListCardSpacing.ContentHorizontal,
                    bottom = AccountListCardSpacing.ContentVertical
                ),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (showAuthor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SpaceAvatar(
                        url = item.authorAvatarUrl,
                        size = 36,
                        avatarRetryGeneration = avatarRetryGeneration,
                        modifier = Modifier.clip(CircleShape).nativeProfileClickable(item.authorUid, onOpenProfile)
                    )
                    Spacer(Modifier.width(9.dp))
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.authorName.ifBlank { "未知好友" },
                            modifier = Modifier.weight(1f, fill = false).nativeProfileClickable(item.authorUid, onOpenProfile),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.time.isNotBlank()) {
                            Text(
                                text = " · " + item.time,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (item.visibilityText.isNotBlank() || item.category.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        BlogMetadataBadges(item)
                    }
                }
            }
            if (!showAuthor &&
                (item.visibilityText.isNotBlank() || item.category.isNotBlank())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BlogMetadataBadges(item)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.title,
                        style = forumListTitleStyle(),
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = item.title,
                    style = forumListTitleStyle(),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (item.summary.isNotBlank()) {
                Text(
                    text = item.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!showAuthor && item.time.isNotBlank()) {
                Text(
                    text = item.time,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        }
        if (item.isPinned) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = "已置顶",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(19.dp)
                    .rotate(35f)
            )
        }
        }
    }
}

@Composable
private fun BlogMetadataBadges(item: SpaceListItem.Blog) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item.visibilityText.takeIf(String::isNotBlank)?.let { visibility ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = visibility,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
        item.category.takeIf(String::isNotBlank)?.let { category ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = category,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private enum class BlogMenuActionType {
    PIN,
    EDIT,
    DELETE
}

@Composable
private fun BlogManageActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val activeColor = if (danger) yamiboDangerColor()
    else MaterialTheme.colorScheme.onSurfaceVariant
    val color = activeColor.copy(alpha = if (enabled) 1f else 0.38f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(3.dp))
        Text(text = label, modifier = Modifier.yamiboCapsuleLabelAlignment(), color = color, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun BlogActionMenu(
    target: SpaceListItem.Blog,
    onDismiss: () -> Unit,
    busy: Boolean,
    onBlock: (() -> Unit)?,
    onAction: (BlogMenuActionType) -> Unit
) {
    val metadataLines = listOf(
        "分类：" + target.category.ifBlank { "未分类" },
        "标签：" + target.tags.joinToString("、").ifBlank { "无" }
    )

    Dialog(onDismissRequest = onDismiss) {
        YamiboDialogSurface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Column(
                modifier = Modifier.yamiboMenuContentInsets(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (target.title.isNotBlank()) {
                    Text(
                        text = target.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                metadataLines.forEach { line ->
                    Text(
                        text = line,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
                if (target.title.isNotBlank() || metadataLines.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                if (target.stickUrl.isNotBlank()) {
                    BlogMenuAction(
                        label = if (target.isPinned) "取消置顶" else "置顶",
                        icon = Icons.Filled.PushPin,
                        iconRotation = 35f,
                        enabled = !busy,
                        onClick = { onAction(BlogMenuActionType.PIN) }
                    )
                }
                if (target.editUrl.isNotBlank()) {
                    BlogMenuAction(
                        label = "编辑",
                        icon = Icons.Filled.EditNote,
                        enabled = !busy,
                        onClick = { onAction(BlogMenuActionType.EDIT) }
                    )
                }
                if (target.deleteUrl.isNotBlank()) {
                    BlogMenuAction(
                        label = "删除",
                        icon = Icons.Filled.Delete,
                        enabled = !busy,
                        danger = true,
                        onClick = { onAction(BlogMenuActionType.DELETE) }
                    )
                }
                if (onBlock != null) {
                    BlogMenuAction(
                        label = "屏蔽日志",
                        icon = Icons.Filled.Block,
                        enabled = !busy,
                        onClick = onBlock
                    )
                }
            }
        }
    }
}

@Composable
private fun BlogMenuAction(
    label: String,
    icon: ImageVector,
    iconRotation: Float = 0f,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val contentColor = if (danger) yamiboDangerColor()
    else MaterialTheme.colorScheme.primary
    TextButton(
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(iconRotation),
                tint = contentColor
            )
            Spacer(Modifier.width(12.dp))
            Text(label, color = contentColor)
        }
    }
}

@Composable
private fun SpaceCategoryChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primary else colors.surfaceContainer
    ) {
        Text(
            text = name,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun UserThreadGroupCard(
    group: SpaceDisplayItem.ThreadGroup,
    onTitleClick: () -> Unit,
    onItemClick: (SpaceListItem.UserThread) -> Unit
) {
    AccountListCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AccountListCardSpacing.ContentHorizontal,
                    vertical = AccountListCardSpacing.ContentVertical
                )
        ) {
            UserThreadInlineTitle(
                item = group.items.first(),
                modifier = Modifier.clickable(onClick = onTitleClick)
            )
            Spacer(Modifier.height(7.dp))
            group.items.forEachIndexed { index, item ->
                val accent = when (item.entryType) {
                    "点评" -> MaterialTheme.colorScheme.secondary
                    "回复" -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            drawRect(
                                color = accent,
                                topLeft = Offset(0f, 0f),
                                size = Size(3.dp.toPx(), size.height)
                            )
                        }
                        .padding(start = 10.dp)
                        .padding(vertical = 3.dp)
                        .clickable { onItemClick(item) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        if (item.replyExcerpt.isNotBlank()) {
                            Text(
                                text = item.replyExcerpt,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.time.isNotBlank()) {
                            Text(
                                text = item.time,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
                if (index < group.items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 10.dp, top = 3.dp, bottom = 3.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}

@Composable
private fun UserThreadItemRow(item: SpaceListItem.UserThread, onClick: () -> Unit) {
    AccountListCard(modifier = Modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AccountListCardSpacing.ContentHorizontal,
                    vertical = AccountListCardSpacing.ContentVertical
                )
        ) {
            UserThreadInlineTitle(item)
            if (item.replyExcerpt.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.replyExcerpt,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.time,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Spacer(Modifier.weight(1f))
                if (item.viewCount.isNotBlank()) {
                    ForumThreadMetric(
                        item.viewCount, ForumMetric.Views,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
                if (item.replyCount.isNotBlank()) {
                    Spacer(Modifier.width(10.dp))
                    ForumThreadMetric(
                        item.replyCount, ForumMetric.Replies,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun UserThreadInlineTitle(
    item: SpaceListItem.UserThread,
    modifier: Modifier = Modifier
) {
    val inlineContent = linkedMapOf<String, InlineTextContent>()
    val title = buildAnnotatedString {
        fun appendBadge(id: String, text: String, primary: Boolean) {
            inlineContent[id] = InlineTextContent(
                placeholder = Placeholder(
                    width = (text.length * 11 + 14).sp,
                    height = 20.sp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                UserThreadBadge(
                    text = text,
                    primary = primary,
                    modifier = Modifier.fillMaxSize()
                )
            }
            appendInlineContent(id, "[$text]")
            append(" ")
        }

        fun appendStatusIcon(id: String, alternateText: String, content: @Composable () -> Unit) {
            inlineContent[id] = InlineTextContent(
                placeholder = Placeholder(
                    width = 19.sp,
                    height = 18.sp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) { content() }
            appendInlineContent(id, alternateText)
            append(" ")
        }

        if (item.forumName.isNotBlank()) {
            appendBadge("forum", item.forumName, primary = false)
        }
        if (item.isClosed) {
            appendStatusIcon("closed", "[已关闭]") {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "已关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
        if (item.isPoll) {
            appendStatusIcon("poll", "[投票]") {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.HowToVote,
                        contentDescription = "投票",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        append(item.title)
    }

    Text(
        text = title,
        inlineContent = inlineContent,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun UserThreadBadge(
    text: String,
    primary: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = if (primary) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        }
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontSize = 11.sp,
                color = if (primary) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                maxLines = 1,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp
            )
        }
    }
}
