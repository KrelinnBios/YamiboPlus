package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.theme.pollOptionColors
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboOutlinedInputColors
import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog as AlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.yamiboDialogContentInsets
import org.shirakawatyu.yamibo.novel.ui.component.YamiboChoiceRow
import androidx.compose.material3.CircularProgressIndicator
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDropdownMenu
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDropdownItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import org.shirakawatyu.yamibo.novel.R
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil.ZoomableAsyncImage
import coil.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBanner
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory
import org.shirakawatyu.yamibo.novel.bean.forum.ForumComment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAttachment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock
import org.shirakawatyu.yamibo.novel.bean.forum.flattenedImages
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRatingSummary
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPoll
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPollOption
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRatePopout
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThread
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail
import org.shirakawatyu.yamibo.novel.constant.RequestConfig
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogSurface
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTextEditorDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.state.ForumSort
import org.shirakawatyu.yamibo.novel.ui.state.ForumState
import org.shirakawatyu.yamibo.novel.ui.state.ForumThreadState
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.vm.ForumThreadVM
import org.shirakawatyu.yamibo.novel.ui.vm.ForumVM
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.widget.ObserveBottomBarLazyListScroll
import org.shirakawatyu.yamibo.novel.util.manga.MangaImagePipeline
import org.shirakawatyu.yamibo.novel.util.favorite.FavoriteUtil
import org.shirakawatyu.yamibo.novel.ui.vm.FavoriteVM
import org.shirakawatyu.yamibo.novel.ui.vm.ViewModelFactory
import org.shirakawatyu.yamibo.novel.util.DarkThemeColors
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlockedItem
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager
import org.shirakawatyu.yamibo.novel.util.history.HistoryUtil
import org.shirakawatyu.yamibo.novel.util.reader.ReaderModeDetector
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast

internal object ForumActionUrls {
    private const val ORIGIN = "https://bbs.yamibo.com"
    val search get() = "$ORIGIN/search.php?mod=forum&mobile=no"
    val home get() = "$ORIGIN/forum.php?mobile=no"
    val creditLog get() = "$ORIGIN/home.php?mod=spacecp&ac=credit&op=log&mobile=no"
    val messages get() = "$ORIGIN/home.php?mod=space&do=pm&page=1&mobile=no"
    val reminders get() = "$ORIGIN/home.php?mod=space&do=notice&mobile=no"
    fun messageCenter(hasNewPrompt: Boolean) = if (hasNewPrompt) reminders else messages
    fun board(fid: String) = desktopBoard(fid)
    fun desktopBoard(fid: String) = "$ORIGIN/forum.php?mod=forumdisplay&fid=$fid&mobile=no"
    fun newThread(fid: String, poll: Boolean = false) =
        "$ORIGIN/forum.php?mod=post&action=newthread&fid=$fid&mobile=no" +
            if (poll) "&special=1" else ""
    fun thread(tid: String) = "$ORIGIN/forum.php?mod=viewthread&tid=$tid&mobile=2"
    fun desktopThread(tid: String) = "$ORIGIN/forum.php?mod=viewthread&tid=$tid&mobile=no"
    fun reply(tid: String, fid: String, pid: String? = null, page: Int = 1) = buildString {
        append(ORIGIN).append("/forum.php?mod=post&action=reply&fid=").append(fid)
        append("&tid=").append(tid)
        if (!pid.isNullOrBlank()) append("&repquote=").append(pid)
        append("&page=").append(page.coerceAtLeast(1)).append("&mobile=no")
    }
    fun edit(tid: String, fid: String, pid: String) =
        "$ORIGIN/forum.php?mod=post&action=edit&fid=$fid&tid=$tid&pid=$pid&mobile=no"
    fun comment(tid: String, pid: String) =
        "$ORIGIN/forum.php?mod=misc&action=postreview&tid=$tid&pid=$pid&mobile=no"
    fun rate(tid: String, pid: String) =
        "$ORIGIN/forum.php?mod=misc&action=rate&tid=$tid&pid=$pid&mobile=no"
    fun userSpace(uid: String, section: String) = when (section) {
        "reply" -> "$ORIGIN/home.php?mod=space&uid=$uid&do=thread&view=me&type=reply&mobile=no"
        "postcomment" -> "$ORIGIN/home.php?mod=space&uid=$uid&do=thread&view=me&type=postcomment&mobile=no"
        "thread" -> "$ORIGIN/home.php?mod=space&uid=$uid&do=thread&view=me&mobile=no"
        else -> "$ORIGIN/home.php?mod=space&uid=$uid&do=$section&view=me&mobile=no"
    }
}

internal data class NativeForumBlockTarget(
    val type: String,
    val id: String,
    val title: String,
    val authorUid: String = "",
    val authorName: String = "",
    val threadTitle: String = ""
)

internal fun isBlocked(type: String, id: String, authorUid: String?, enabled: Boolean, items: List<ForumBlockedItem>) =
    enabled && items.any {
        (it.type == type && it.id == id) ||
            (it.type == ForumBlockedItem.TYPE_USER && it.id == authorUid)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeForumPageV2(
    editorResult: androidx.lifecycle.SavedStateHandle,
    onOpenEditor: (String) -> Unit,
    onSearch: () -> Unit,
    onThreadClick: (ForumThread) -> Unit,
    onOpenWeb: (String) -> Unit,
    forumVM: ForumVM = viewModel(),
    bottomNavBarVM: BottomNavBarVM
) {
    val state by forumVM.uiState.collectAsState()
    // A board selected inside the forum is an in-page state, not another NavHost
    // destination. A board opened from a link, by contrast, has its own BBSPage
    // route and must allow Navigation to return to the original page.
    var linkedBoardEntry by rememberSaveable { mutableStateOf(false) }
    val showForumIndex = {
        linkedBoardEntry = false
        forumVM.showForumIndex()
    }
    ForumBoardBackHandler(
        boardSelected = state.selectedForum != null,
        hasLinkedBoardOrigin = linkedBoardEntry,
        onBackToIndex = showForumIndex
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(editorResult, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            editorResult.remove<String>("linked_board")?.let(YamiboPostLinkUtil::boardLink)?.let { (fid, page) ->
                linkedBoardEntry = true
                forumVM.openLinkedBoard(fid, page)
            }
            if (editorResult.remove<Boolean>(EDITOR_SAVED) == true) forumVM.refreshAfterEditor()
        }
    }
    val blocklistEnabled by ForumBlocklistManager.enabled.collectAsState()
    val blockedItems by ForumBlocklistManager.items.collectAsState()
    val listState = rememberLazyListState()
    ObserveBottomBarLazyListScroll(listState, bottomNavBarVM)
    val pullState = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val componentColors = yamiboComponentColors()
    val headerColor = componentColors.topBarContainer
    val headerContent = componentColors.topBarContent
    var blockTarget by remember { mutableStateOf<NativeForumBlockTarget?>(null) }

    LaunchedEffect(Unit) { ForumBlocklistManager.initialize() }
    LaunchedEffect(state.selectedForum?.id) {
        listState.scrollToItem(0)
    }
    LaunchedEffect(state.page, state.sortBy, state.filterType) {
        // 版块主题列表翻页后回到顶部，避免停留在上一页的滚动位置。
        withFrameNanos { }
        listState.scrollToItem(0)
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.goHomeEvent.collect { route ->
            if (route == "BBSPage") {
                listState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.scrollToTopEvent.collect { index ->
            if (index == 2) listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.categoryHomeEvent.collect { index ->
            if (index == 2) {
                showForumIndex()
                listState.animateScrollToItem(0)
            }
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.refreshEvent.collect { index ->
            if (index == 2) {
                forumVM.refresh()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(
                bottom = if (bottomNavBarVM.bottomBarScrollSuppressed) navBottom else navBottom + 50.dp
            )
    ) {
        ForumTopBarV2(
            title = state.selectedForum?.name ?: localizedUiText("论坛"),
            forum = state.selectedForum,
            showLogo = state.selectedForum == null,
            headerColor = headerColor,
            contentColor = headerContent,
            onBack = if (state.selectedForum == null) null else showForumIndex
        ) {
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, "搜索论坛")
            }
            state.selectedForum?.let { forum ->
                val forumFavorited = forumVM.isForumFavorited(forum.id)
                IconButton(onClick = {
                    forumVM.toggleForumFavorite(forum) { success, message ->
                        YamiboToast.show(message = message)
                    }
                }) {
                    Icon(
                        imageVector = if (forumFavorited) Icons.Filled.Favorite
                        else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (forumFavorited) "取消收藏" else "收藏本版",
                        // 与日志详情页收藏按钮一致：始终使用顶栏内容色全亮显示。
                        tint = headerContent
                    )
                }
                var publishMenuOpen by remember(forum.id) { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { publishMenuOpen = true }) {
                        Icon(Icons.Default.Add, localizedUiText("发布菜单"))
                    }
                    YamiboDropdownMenu(publishMenuOpen, { publishMenuOpen = false }) {
                        YamiboDropdownItem(
                            text = { Text(localizedUiText("发布主题")) },
                            onClick = {
                                publishMenuOpen = false
                                onOpenEditor(ForumActionUrls.newThread(forum.id))
                            }
                        )
                        YamiboDropdownItem(
                            text = { Text(localizedUiText("发布投票")) },
                            onClick = {
                                publishMenuOpen = false
                                onOpenEditor(ForumActionUrls.newThread(forum.id, poll = true))
                            }
                        )
                    }
                }
            }
        }
        val refreshingWithContent = state.isLoading && !currentItemsEmptyV2(state)
        if (state.error != null && !currentItemsEmptyV2(state)) {
            TextButton(onClick = forumVM::refresh, modifier = Modifier.fillMaxWidth()) {
                Text("${state.error}，点击重试")
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshingWithContent,
            onRefresh = forumVM::refresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshingWithContent,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = MaterialTheme.colorScheme.surface,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            when {
                state.isLoading && currentItemsEmptyV2(state) -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null && currentItemsEmptyV2(state) -> ForumErrorV2(state.error.orEmpty(), forumVM::refresh)
                state.selectedForum == null -> ForumIndexListV2(
                    state = state,
                    onForumClick = { forum -> linkedBoardEntry = false; forumVM.openForum(forum) },
                    onBannerClick = { threadId -> onOpenWeb(ForumActionUrls.thread(threadId)) },
                    listState = listState
                )
                else -> ForumThreadListV2(
                    state,
                    onThreadClick,
                    { thread ->
                        if (thread.authorId != GlobalData.currentUid) {
                            blockTarget = NativeForumBlockTarget(
                                ForumBlockedItem.TYPE_THREAD,
                                thread.id,
                                thread.subject,
                                thread.authorId.orEmpty(),
                                thread.authorName
                            )
                        }
                    },
                    forumVM::goToPage,
                    listState,
                    blocklistEnabled,
                    blockedItems,
                    forumVM::setSort,
                    forumVM::setFilterType,
                    forumVM::openForum,
                    onOpenProfile = { uid -> onOpenWeb(ForumActionUrls.userSpace(uid, "profile")) }
                )
            }
        }
    }
    blockTarget?.let { NativeBlockMenuV2(it) { blockTarget = null } }
}

/** Consume Android Back only for the board that is state inside the current forum page. */
@Composable
internal fun ForumBoardBackHandler(
    boardSelected: Boolean,
    hasLinkedBoardOrigin: Boolean,
    onBackToIndex: () -> Unit
) {
    BackHandler(enabled = boardSelected && !hasLinkedBoardOrigin, onBack = onBackToIndex)
}

@Composable
private fun ForumTopBarV2(
    title: String,
    forum: ForumBoard? = null,
    showLogo: Boolean = false,
    headerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit
) {
    val configuration = LocalConfiguration.current
    val logoStartPadding = when {
        configuration.screenWidthDp >= 840 -> 24.dp
        configuration.screenWidthDp >= 600 -> 20.dp
        else -> 16.dp
    }
    Surface(color = headerColor, contentColor = contentColor) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = if (showLogo) logoStartPadding else 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack == null && forum != null) Spacer(Modifier.width(48.dp)) else if (onBack != null) IconButton(onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, forumText(36820, 22238))
                }
                if (showLogo) {
                    val context = LocalContext.current
                    val logoRequest = remember(context) {
                        ImageRequest.Builder(context)
                            .data("https://bbs.yamibo.com/template/oyeeh_com_baihe_f_x35/img/300-logo-m.png")
                            .addHeader("User-Agent", RequestConfig.UA)
                            .addHeader("Referer", "https://bbs.yamibo.com/")
                            .build()
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = "百合会论坛",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(48.dp)
                            .padding(top = 7.dp, bottom = 7.dp)
                    )
                    Spacer(Modifier.weight(1f))
                } else if (forum != null) {
                    ForumBoardTitle(title, forum, Modifier.weight(1f))
                } else {
                    Text(
                        title,
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 22.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(content = actions)
            }
        }
    }
}

@Composable
private fun ForumBoardTitle(title: String, forum: ForumBoard, modifier: Modifier = Modifier) {
    var expanded by remember(title) { mutableStateOf(false) }
    val disclosure = LanguageModeUtil.uiText(if (expanded) "已展开板块统计" else "已收起板块统计")
    Box(modifier) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = disclosure }
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Text(
                title, modifier = Modifier.weight(1f, fill = false),
                fontSize = 18.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val arrowRotation by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (expanded) 0f else -90f,
                label = "boardStatsArrow"
            )
            Icon(
                painterResource(R.drawable.ic_arrow_down),
                contentDescription = null,
                modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = arrowRotation }
            )
        }
        YamiboDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Column(
                Modifier.width(IntrinsicSize.Max).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val stats = listOf(
                    forumText(20027, 39064) to forum.threadCount.toString(),
                    forumText(20170, 26085) to forum.todayPostCount.toString(),
                    forumText(25490, 21517) to (forum.rank?.toString() ?: "—")
                )
                stats.forEach { (label, value) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Spacer(Modifier.width(12.dp))
                        Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun currentItemsEmptyV2(state: ForumState) =
    if (state.selectedForum == null) state.categories.isEmpty() else state.threads.isEmpty()

@Composable
private fun ForumIndexListV2(
    state: ForumState,
    onForumClick: (ForumBoard) -> Unit,
    onBannerClick: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    if (state.categories.isEmpty()) return EmptyForumMessageV2("暂无可浏览板块")
    val banners = state.banners
    val hasBanners = banners.isNotEmpty()
    var hadBanners by remember { mutableStateOf(hasBanners) }
    // LazyColumn keeps its keyed first category in place when banners arrive.
    // At the top, reveal the new leading item instead of leaving it above the viewport.
    val revealBanner = hasBanners && !hadBanners && !listState.canScrollBackward &&
        !listState.isScrollInProgress
    LaunchedEffect(hasBanners) {
        hadBanners = hasBanners
        if (revealBanner) listState.requestScrollToItem(0)
    }
    val pagerState = rememberPagerState(pageCount = { banners.size })
    val isBannerDragged by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(banners.size, isBannerDragged) {
        if (banners.size < 2 || isBannerDragged) return@LaunchedEffect
        while (true) {
            delay(4_000L)
            if (!pagerState.isScrollInProgress) {
                pagerState.animateScrollToPage((pagerState.currentPage + 1) % banners.size)
            }
        }
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
    ) {
        if (banners.isNotEmpty()) {
            item("forum-home-banner", contentType = "banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2.63f)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        ForumHomeBannerV2(banners[page], onBannerClick)
                    }
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.55f)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1}/${banners.size}",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        items(state.categories, key = { "category-${it.id}" }) { category ->
            ForumCategoryCardV2(category, onForumClick)
        }
    }
}

@Composable
private fun ForumHomeBannerV2(
    banner: ForumBanner,
    onBannerClick: (String) -> Unit
) {
    val context = LocalContext.current
    val request = remember(context, banner.imageUrl) {
        ImageRequest.Builder(context)
            .data(banner.imageUrl)
            .crossfade(true)
            .addHeader("User-Agent", RequestConfig.UA)
            .addHeader("Referer", "https://bbs.yamibo.com/")
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = "百合会论坛头图",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = banner.threadId != null) {
                banner.threadId?.let(onBannerClick)
            },
        loading = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)
            )
        },
        error = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun ForumCategoryCardV2(
    category: ForumCategory,
    onForumClick: (ForumBoard) -> Unit
) {
    var expandedForumId by rememberSaveable(category.id) { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        category.name,
                        Modifier.weight(1f),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "${category.forums.size} ${localizedUiText("个板块")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            category.forums.forEach { forum ->
                val hasSubforums = forum.subforums.isNotEmpty()
                val isExpanded = expandedForumId == forum.id

                ForumBoardRowV2(
                    forum = forum,
                    onClick = { onForumClick(forum) },
                    onLongClick = if (hasSubforums) {
                        { expandedForumId = toggleExpandedForumId(expandedForumId, forum.id) }
                    } else null
                )
                if (isExpanded && hasSubforums) {
                    forum.subforums.forEach { sub ->
                        ForumSubBoardRowV2(sub) { onForumClick(sub) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ForumBoardRowV2(
    forum: ForumBoard,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val hapticFeedback = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(
            onClick = onClick,
            onLongClickLabel = onLongClick?.let { "展开或折叠子板块" },
            onLongClick = onLongClick?.let { action ->
                {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    action()
                }
            }
        ).padding(start = 12.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForumBoardIconV2(
            forum = forum,
            size = 38.dp,
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(forum.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (forum.description.isNotBlank()) Text(
                forum.description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (forum.todayPostCount > 0) SmallTagV2("${localizedUiText("今日")} ${forum.todayPostCount}")
    }
}

@Composable
private fun ForumSubBoardRowV2(forum: ForumBoard, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 38.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ForumBoardIconV2(
            forum = forum,
            size = 28.dp,
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(forum.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
        }
        if (forum.todayPostCount > 0) SmallTagV2("${localizedUiText("今日")} ${forum.todayPostCount}")
    }
}

private fun forumBoardIconRes(forum: ForumBoard): Int {
    val name = forum.name
    return when {
        name.contains("管理") -> R.drawable.ic_board_admin
        name.contains("指南") || name.contains("帮助") || name.contains("幫助") -> R.drawable.ic_board_guide
        name.contains("动漫") || name.contains("動漫") || name.contains("漫画") || name.contains("漫畫") ->
            R.drawable.ic_board_anime
        name.contains("文学") || name.contains("文學") || name.contains("小说") || name.contains("小說") ->
            R.drawable.ic_board_book
        name.contains("游戏") || name.contains("遊戲") -> R.drawable.ic_board_game
        name.contains("贴图") || name.contains("貼圖") || name.contains("图源") || name.contains("圖源") ->
            R.drawable.ic_board_photo
        name.contains("影视") || name.contains("影視") -> R.drawable.ic_board_movie
        name.contains("资源") || name.contains("資源") || name.contains("交流") -> R.drawable.ic_board_folder
        name.contains("海域") || name.contains("水") -> R.drawable.ic_board_sea
        else -> R.drawable.ic_board_chat
    }
}

@Composable
internal fun rememberCenteredLazyListState(
    selectedIndex: Int,
    itemCount: Int,
    resetKey: Any? = Unit
): androidx.compose.foundation.lazy.LazyListState {
    val listState = rememberLazyListState()
    LaunchedEffect(resetKey, selectedIndex, itemCount) {
        if (itemCount <= 0) return@LaunchedEffect
        val target = selectedIndex.coerceIn(0, itemCount - 1)
        if (target == 0) {
            listState.animateScrollToItem(0)
            return@LaunchedEffect
        }
        val info = listState.layoutInfo
        if (info.viewportEndOffset == info.viewportStartOffset ||
            info.visibleItemsInfo.none { it.index == target }
        ) {
            listState.scrollToItem(target)
        }
        val updated = listState.layoutInfo
        val item = updated.visibleItemsInfo.firstOrNull { it.index == target }
            ?: return@LaunchedEffect
        val viewportCenter = (updated.viewportStartOffset + updated.viewportEndOffset) / 2f
        listState.animateScrollBy(item.offset + item.size / 2f - viewportCenter)
    }
    return listState
}

@Composable
private fun ForumBoardIconV2(forum: ForumBoard, size: Dp, cornerRadius: Dp) {
    Image(
        painter = painterResource(forumBoardIconRes(forum)),
        contentDescription = null,
        modifier = Modifier.size(size).clip(RoundedCornerShape(cornerRadius))
    )
}

@Composable
private fun ForumThreadListV2(
    state: ForumState,
    onThreadClick: (ForumThread) -> Unit,
    onThreadLongClick: (ForumThread) -> Unit,
    onGoToPage: (Int) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    blocklistEnabled: Boolean,
    blockedItems: List<ForumBlockedItem>,
    onSortChange: (ForumSort) -> Unit,
    onFilterChange: (String?) -> Unit,
    onForumClick: (ForumBoard) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val visible = remember(state.threads, blocklistEnabled, blockedItems) {
        state.threads.filterNot {
            isBlocked(ForumBlockedItem.TYPE_THREAD, it.id, it.authorId, blocklistEnabled, blockedItems)
        }
    }
    var stickyExpanded by remember(state.selectedForum?.id) {
        mutableStateOf(STICKY_THREADS_INITIAL_EXPANDED)
    }
    val groupedThreads = remember(visible) { groupForumThreads(visible) }
    val sticky = groupedThreads.sticky
    val regular = groupedThreads.regular
    val forum = state.selectedForum
    val availableTypes = state.availableTypes
    // 快速刷新时 Compose 可能跳过加载中的一帧，以实际成功的刷新为准。
    val avatarRetryGeneration = state.avatarRetryGeneration
    val sortListState = rememberCenteredLazyListState(
        selectedIndex = ForumSort.entries.indexOf(state.sortBy).coerceAtLeast(0),
        itemCount = ForumSort.entries.size,
        resetKey = forum?.id
    )
    val typeEntries = remember(availableTypes) { availableTypes.entries.toList() }
    val selectedTypeIndex = remember(state.filterType, typeEntries) {
        val id = state.filterType
        if (id == null) 0
        else {
            val idx = typeEntries.indexOfFirst { it.key == id }
            if (idx >= 0) idx + 1 else 0
        }
    }
    val typeListState = rememberCenteredLazyListState(
        selectedIndex = selectedTypeIndex,
        itemCount = if (typeEntries.isEmpty()) 0 else typeEntries.size + 1,
        resetKey = forum?.id
    )
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
    ) {
        forum?.let { f ->
            f.headImageUrl?.takeIf(String::isNotBlank)?.let { imageUrl ->
                item("forum-head-image", contentType = "forum-head-image") {
                    ForumHeadImageV2(forum = f, imageUrl = imageUrl)
                }
            }
            item("forum-filters", contentType = "forum-filters") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (f.subforums.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = localizedUiText("子板块"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(f.subforums, key = { "subforum-${it.id}" }) { sub ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onForumClick(sub) },
                                        label = {
                                            Text(if (sub.threadCount > 0) "${sub.name} · ${sub.threadCount} ${localizedUiText("主题")}" else sub.name)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    LazyRow(state = sortListState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ForumSort.entries, key = { "sort-${it.name}" }) { sort ->
                            FilterChip(
                                selected = state.sortBy == sort,
                                onClick = { onSortChange(sort) },
                                label = { Text(localizedUiText(sort.label)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                    if (typeEntries.isNotEmpty()) {
                        LazyRow(state = typeListState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item("type-all") {
                                FilterChip(
                                    selected = state.filterType == null,
                                    onClick = { onFilterChange(null) },
                                    label = { Text(localizedUiText("全部")) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                            items(typeEntries, key = { "type-${it.key}" }) { (typeId, typeName) ->
                                FilterChip(
                                    selected = state.filterType == typeId,
                                    onClick = { onFilterChange(typeId) },
                                    label = { Text(typeName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        if (sticky.isNotEmpty()) item("sticky-header", contentType = "sticky-header") {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { stickyExpanded = !stickyExpanded },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${localizedUiText("置顶帖子")} (${sticky.size})",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        if (stickyExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = if (stickyExpanded) "收起置顶帖子" else "展开置顶帖子"
                    )
                }
            }
        }
        if (stickyExpanded) items(sticky, key = { "sticky-${it.id}" }) { thread ->
            ForumThreadCardV2(thread, { onThreadClick(thread) }, { onThreadLongClick(thread) }, onOpenProfile, avatarRetryGeneration)
        }
        items(
            regular,
            key = { thread -> "thread-${thread.id}" },
            contentType = { "regular-thread" }
        ) { thread ->
            ForumThreadCardV2(thread, { onThreadClick(thread) }, { onThreadLongClick(thread) }, onOpenProfile, avatarRetryGeneration)
        }
        if (visible.isNotEmpty()) {
            item("forum-pagination", contentType = "forum-pagination") {
                ForumPaginationV2(
                    page = state.page,
                    totalPages = state.totalPages,
                    enabled = !state.isLoading,
                    onGoToPage = onGoToPage
                )
            }
        }
        if (visible.isEmpty() && !state.isLoading) item("empty-threads") {
            EmptyForumMessageV2(
                if (state.threads.isEmpty()) "这个板块暂时没有主题" else "主题已按屏蔽设置隐藏"
            )
        }
        state.error?.let { item("page-error") { InlineErrorV2(it) } }
    }
}

@Composable
private fun ForumHeadImageV2(forum: ForumBoard, imageUrl: String) {
    val context = LocalContext.current
    val request = remember(context, forum.id, imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(true)
            .addHeader("User-Agent", RequestConfig.UA)
            .addHeader("Referer", "https://bbs.yamibo.com/")
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = "${forum.name}版块头图",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp, max = 180.dp)
            .clip(RoundedCornerShape(12.dp)),
        loading = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)
            )
        },
        error = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Image, contentDescription = null)
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ForumPaginationV2(
    page: Int,
    totalPages: Int,
    enabled: Boolean,
    onGoToPage: (Int) -> Unit
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var pageInput by rememberSaveable(page) { mutableStateOf(page.toString()) }
    val requestedPage = pageInput.toIntOrNull()
    val validPage = requestedPage?.takeIf { it in 1..totalPages.coerceAtLeast(1) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            enabled = enabled && page > 1,
            onClick = { onGoToPage(page - 1) },
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = forumPaginationButtonColors(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(forumText(19978, 19968, 39029))
        }
        Button(
            enabled = enabled,
            onClick = {
                pageInput = page.toString()
                showPicker = true
            },
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = forumPaginationButtonColors(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(page.toString()) }
        Button(
            enabled = enabled && page < totalPages,
            onClick = { onGoToPage(page + 1) },
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = forumPaginationButtonColors(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(forumText(19979, 19968, 39029))
        }
    }
    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(forumText(36339, 36716, 39029, 30721)) },
            text = {
                val pageLabel = localizedUiText("页码")
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = pageLabel },
                    shape = RoundedCornerShape(16.dp),
                    colors = yamiboOutlinedInputColors(),
                    value = pageInput,
                    onValueChange = { value -> pageInput = value.filter(Char::isDigit) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = {
                        Text(
                            text = "/ ${totalPages.coerceAtLeast(1)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            },
            confirmButton = {
                YamiboDialogTextButton(
                    enabled = validPage != null,
                    onClick = {
                        validPage?.let(onGoToPage)
                        showPicker = false
                    }
                ) { Text(forumText(36339, 36716)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(forumText(21462, 28040)) }
            }
        )
    }
}
@Composable
private fun ForumThreadCardV2(
    thread: ForumThread,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenProfile: (String) -> Unit,
    avatarRetryGeneration: Int = 0
) {
    val openAuthor = forumAuthorAction(thread.authorId, onOpenProfile)
    Surface(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (thread.isSticky || thread.isDigest) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AuthorAvatarV2(
                    name = thread.authorName,
                    avatarUrl = thread.avatarUrl,
                    size = 36,
                    onOpenProfile = openAuthor,
                    retryGeneration = avatarRetryGeneration
                )
                Spacer(Modifier.width(9.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        thread.authorName.ifBlank { localizedUiText("匿名") },
                        modifier = Modifier.weight(1f, fill = false).forumAuthorClickable(openAuthor),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        " · ",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Text(
                        thread.createdAt,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (thread.isSticky || thread.typeName?.isNotBlank() == true) {
                    Spacer(Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (thread.isSticky) SmallTagV2("置顶")
                        thread.typeName?.takeIf(String::isNotBlank)?.let { SmallTagV2(it) }
                    }
                }
            }
            val pollLabel = localizedUiText("投票帖")
            Text(
                text = buildAnnotatedString {
                    if (thread.isPoll) appendInlineContent("poll", pollLabel)
                    append(thread.subject)
                },
                inlineContent = if (thread.isPoll) mapOf("poll" to InlineTextContent(
                    Placeholder(21.sp, 16.sp, PlaceholderVerticalAlign.TextCenter)
                ) {
                    Icon(
                        Icons.Filled.HowToVote,
                        contentDescription = pollLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }) else emptyMap(),
                style = forumListTitleStyle(),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ForumThreadMetric(thread.viewCount.toString(), ForumMetric.Views)
                Spacer(Modifier.width(12.dp))
                ForumThreadMetric(thread.replyCount.toString(), ForumMetric.Replies)
                Spacer(Modifier.weight(1f))
                Text(
                    if (thread.lastPoster.isBlank()) localizedUiText("暂无回复") else "${localizedUiText("最后回复")} ${thread.lastPoster}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun forumPaginationButtonColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor = MaterialTheme.colorScheme.primary,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeThreadPageV2(
    editorResult: androidx.lifecycle.SavedStateHandle,
    onOpenEditor: (String) -> Unit,
    onEditorReturned: () -> Unit,
    threadId: String,
    onOpenVerification: (String) -> Unit,
    targetPostId: String = "",
    initialPage: Int = 0,
    forumName: String? = null,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenManga: (String) -> Unit = {},
    onOpenReader: (String) -> Unit = {},
    bottomNavBarVM: BottomNavBarVM,
    vm: ForumThreadVM = viewModel(
        key = "NativeThreadPageV2-$threadId-$targetPostId-$initialPage",
        factory = ForumThreadVM.factory(threadId, targetPostId, initialPage)
    )
) {
    val state by vm.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(editorResult, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (editorResult.remove<Boolean>(EDITOR_SAVED) == true) {
                vm.reloadEditedPage()
                onEditorReturned()
            }
        }
    }
    val cookie by GlobalData.cookieFlow.collectAsState(initial = "")
    val enabled by ForumBlocklistManager.enabled.collectAsState()
    val blockedItems by ForumBlocklistManager.items.collectAsState()
    val context = LocalContext.current
    val favoriteVM: FavoriteVM = viewModel(
        factory = ViewModelFactory(context.applicationContext)
    )
    val listState = rememberLazyListState()
    ObserveBottomBarLazyListScroll(listState, bottomNavBarVM)
    val pullState = rememberPullToRefreshState()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val componentColors = yamiboComponentColors()
    var menuOpen by remember { mutableStateOf(false) }
    var blockTarget by remember { mutableStateOf<NativeForumBlockTarget?>(null) }
    var ratingDialog by remember { mutableStateOf<ForumPost?>(null) }
    var commentDialog by remember(threadId) { mutableStateOf<ForumPost?>(null) }
    var rateDialog by remember { mutableStateOf<ForumPost?>(null) }
    val threadScope = rememberCoroutineScope()
    var replyPinForm by remember(threadId) {
        mutableStateOf<org.shirakawatyu.yamibo.novel.util.forum.ForumReplyPinForm?>(null)
    }
    var replyPinBusy by remember(threadId) { mutableStateOf(false) }
    var replyTargetKey by rememberSaveable(threadId) { mutableStateOf<String?>(null) }
    var cachedQuotePost by remember { mutableStateOf<ForumPost?>(null) }
    var imagePreview by remember { mutableStateOf<ForumImagePreview?>(null) }
    val isLoggedIn = GlobalData.currentUid.isNotBlank()
    val forumId = state.thread?.forumId.orEmpty()
    val posts = state.posts.mapNotNull { post ->
        if (isBlocked(ForumBlockedItem.TYPE_POST, post.id, post.author.id, enabled, blockedItems)) {
            null
        } else {
            val comments = post.comments.filterNot {
                isBlocked(ForumBlockedItem.TYPE_USER, it.authorUid.orEmpty(), it.authorUid, enabled, blockedItems)
            }
            val ratingSummary = post.ratingSummary?.let { summary ->
                val ratings = summary.ratings.filterNot {
                    isBlocked(ForumBlockedItem.TYPE_USER, it.authorUid.orEmpty(), it.authorUid, enabled, blockedItems)
                }
                if (ratings.isEmpty()) null else summary.copy(ratings = ratings)
            }
            post.copy(comments = comments, ratingSummary = ratingSummary)
        }
    }
    val displayPosts = posts
    val postIds = displayPosts.map(ForumPost::id)
    var displayedPage by rememberSaveable(threadId, targetPostId) { mutableStateOf(0) }
    var historyRecorded by remember(threadId) { mutableStateOf(false) }

    var waitingForVerification by rememberSaveable(threadId) { mutableStateOf(false) }
    val verify = state.verificationUrl?.let { url ->
        {
            waitingForVerification = true
            onOpenVerification(url)
        }
    }
    // 新增观察者会立即收到当前生命周期事件。只有主动打开验证页后才允许重试一次。
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && waitingForVerification) {
                waitingForVerification = false
                if (vm.uiState.value.verificationUrl != null) vm.retryFailedLoad()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.page, postIds, state.canSavePosition, state.isLoading) {
        val thread = state.thread ?: return@LaunchedEffect
        if (state.isLoading || state.posts.isEmpty()) return@LaunchedEffect
        val page = state.page
        if (displayedPage != page) {
            // 从子页面返回时保留 LazyListState。只有首次打开时定位，手动翻页回到页首。
            withFrameNanos { }
            val target = if (displayedPage == 0) state.initialPostId else ""
            listState.scrollToItem(threadPostIndex(displayPosts, target))
            displayedPage = page
        }
        if (thread.subject.isBlank()) return@LaunchedEffect
        val url = ForumActionUrls.thread(thread.id)
        if (!historyRecorded) {
            withContext(Dispatchers.IO) {
                HistoryUtil.addOrUpdateHistory(url, thread.subject, thread.author.name, thread.forumName)
            }
            historyRecorded = true
        }
        if (!state.canSavePosition || postIds.isEmpty() || state.error != null) return@LaunchedEffect

        // 使用实际可见的楼层 key，跳过摘要、分页按钮和错误提示。
        var visiblePostId: String? = null
        try {
            snapshotFlow {
                val first = listState.firstVisibleItemIndex
                val id = listState.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                    (item.key as? String)?.takeIf { item.index >= first && it in postIds }
                }
                id to listState.isScrollInProgress
            }.collectLatest { (id, scrolling) ->
                if (id == null) return@collectLatest
                visiblePostId = id
                if (scrolling) return@collectLatest
                delay(600)
                HistoryUtil.saveThreadPosition(url, page, id)
            }
        } finally {
            visiblePostId?.let { id ->
                withContext(NonCancellable) { HistoryUtil.saveThreadPosition(url, page, id) }
            }
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.scrollToTopEvent.collect { index ->
            if (index == 2) listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.refreshEvent.collect { index ->
            if (index == 2) vm.refresh()
        }
    }

    // 点击帖子图片：漫画帖直接唤起原生漫画阅读器，普通帖打开原生图片预览
    fun openPostImage(post: ForumPost, url: String) {
        val urls = buildList {
            addAll(post.blocks.flattenedImages)
            post.attachments.filter { it.isImage }.forEach { add(it.url) }
        }.distinct()
        if (urls.isEmpty()) return
        val index = urls.indexOf(url).coerceAtLeast(0)
        val thread = state.thread
        val isMangaThread = thread != null && (
            thread.forumId in MANGA_FORUM_IDS ||
                thread.forumName.contains("漫画") ||
                thread.forumName.contains("图源")
            )
        if (isMangaThread) {
            MangaImagePipeline.handoffPrefetch(
                context = context.applicationContext,
                urls = urls,
                clickedIndex = index,
                cookie = cookie
            )
            GlobalData.tempMangaUrls = urls
            GlobalData.tempMangaIndex = index
            GlobalData.tempHtml = state.threadHtml
            GlobalData.tempTitle = thread.subject
            onOpenManga(threadId)
        } else {
            imagePreview = ForumImagePreview(
                urls = urls,
                index = index,
                title = thread?.subject.orEmpty()
            )
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .padding(
                bottom = if (bottomNavBarVM.bottomBarScrollSuppressed) navBottom else navBottom + 50.dp
            )
    ) {
        ForumTopBarV2(
            title = state.thread?.forumName
                ?.takeIf(String::isNotBlank)
                ?.takeUnless { it.startsWith("[") && it.endsWith("]") }
                ?: forumName?.takeIf(String::isNotBlank)
                ?: localizedUiText("论坛"),
            headerColor = componentColors.topBarContainer,
            contentColor = componentColors.topBarContent,
            onBack = onBack
        ) {
            val threadUrl = ForumActionUrls.thread(threadId)
            val favorites by FavoriteUtil.getFavoriteFlow().collectAsState(initial = emptyList())
            val threadFavoriteUrl = remember(threadUrl) { FavoriteUtil.normalizeUrl(threadUrl) }
            val isFavorited = favorites.any { it.url == threadFavoriteUrl }
            // 小说帖：在收藏按钮左侧展示阅读入口，跳转原生小说阅读器
            if (ReaderModeDetector.isNovelForum(state.thread?.forumName)) {
                IconButton(onClick = {
                    val readerUrl =
                        "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=$threadId&mobile=no"
                    if (threadId.isBlank()) {
                        YamiboToast.show(message = "帖子信息加载中，请稍后再试")
                    } else {
                        onOpenReader(readerUrl)
                    }
                }) {
                    Icon(
                        Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = "阅读模式",
                        tint = componentColors.topBarContent
                    )
                }
            }
            IconButton(onClick = {
                favoriteVM.toggleFavorite(
                    threadUrl,
                    state.thread?.subject.orEmpty(),
                    threadId
                ) { message -> YamiboToast.show(message = message) }
            }) {
                Icon(
                    imageVector = if (isFavorited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorited) "取消收藏" else "收藏本主题",
                    // 与日志详情页收藏按钮一致：始终使用顶栏内容色全亮显示。
                    tint = componentColors.topBarContent
                )
            }
            IconButton(onClick = {
                GlobalData.lastClipboardUrl = YamiboPostLinkUtil.extractPostUrl(threadUrl) ?: threadUrl
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                clipboard.setPrimaryClip(
                    android.content.ClipData.newPlainText("yamibo_link", threadUrl)
                )
                YamiboToast.show(message = "已复制链接")
            }) {
                Icon(Icons.Filled.Share, "复制链接")
            }
            Box {
                IconButton({ menuOpen = true }) { Icon(Icons.Default.MoreVert, "更多") }
                YamiboDropdownMenu(menuOpen, { menuOpen = false }) {
                    YamiboDropdownItem(
                        text = { Text(if (state.onlyOriginalPoster) "查看全部" else "只看楼主") },
                        onClick = { menuOpen = false; vm.toggleOriginalPosterOnly() }
                    )
                    YamiboDropdownItem(
                        text = { Text(if (state.reverseOrder) "正序浏览" else "倒序浏览") },
                        onClick = { menuOpen = false; vm.toggleReverseOrder() }
                    )
                    if (false) YamiboDropdownItem(
                        text = { Text("返回首页") },
                        onClick = {
                            menuOpen = false
                            favoriteVM.toggleFavorite(
                                ForumActionUrls.thread(threadId),
                                state.thread?.subject.orEmpty(),
                                threadId
                            ) { message -> YamiboToast.show(message = message) }
                        }
                    )
                }
            }
        }
        val refreshingWithContent = state.isLoading && state.posts.isNotEmpty()
        if (state.error != null && state.posts.isNotEmpty()) {
            TextButton(onClick = verify ?: vm::retryFailedLoad, modifier = Modifier.fillMaxWidth()) {
                Text(if (verify != null) "在浏览器中验证，返回后重试" else "${state.error}，点击重试")
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshingWithContent,
            onRefresh = vm::refresh,
            state = pullState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshingWithContent,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                state.isLoading && state.posts.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null && state.posts.isEmpty() -> ForumErrorV2(
                    message = state.error.orEmpty(),
                    onRetry = vm::retryFailedLoad,
                    onVerify = verify
                )
                else -> ThreadBodyV2(
                    state,
                    displayPosts,
                    cookie,
                    listState,
                    onOpenLink,
                    vm::goToPage,
                    { post -> ratingDialog = post },
                    { poll, optionIds ->
                        vm.votePoll(poll, optionIds) { message ->
                            YamiboToast.show(message = message)
                        }
                    },
                    { post ->
                        if (isLoggedIn) commentDialog = post
                        else YamiboToast.show(message = "请先登录后再使用点评功能")
                    },
                    { post ->
                        if (isLoggedIn) rateDialog = post
                        else YamiboToast.show(message = "请先登录后再使用评分功能")
                    },
                    { post ->
                        if (isLoggedIn) {
                            cachedQuotePost = post
                            replyTargetKey = post?.id.orEmpty()
                        } else YamiboToast.show(message = "请先登录后再使用回复功能")
                    },
                    { post ->
                        val fid = state.thread?.forumId.orEmpty()
                        if (fid.isBlank()) {
                            YamiboToast.show(message = "板块信息缺失，请刷新页面")
                        } else {
                            onOpenEditor(ForumActionUrls.edit(post.threadId, fid, post.id))
                        }
                    },
                    { post ->
                        val threadUrl = ForumActionUrls.thread(post.threadId)
                        GlobalData.lastClipboardUrl = YamiboPostLinkUtil.extractPostUrl(threadUrl) ?: threadUrl
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText("yamibo_link", threadUrl)
                        )
                        YamiboToast.show(message = "已复制链接")
                    },
                    { post ->
                        if (!replyPinBusy) {
                            replyPinBusy = true
                            threadScope.launch {
                                try {
                                    replyPinForm = vm.loadReplyPinForm(post)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    YamiboToast.show(message = e.message ?: "无法打开楼层置顶操作")
                                } finally {
                                    replyPinBusy = false
                                }
                            }
                        }
                    },
                    { post, url -> openPostImage(post, url) }
                ) { post ->
                    if (post.author.id != GlobalData.currentUid) blockTarget = NativeForumBlockTarget(
                        ForumBlockedItem.TYPE_POST,
                        post.id,
                        "${post.floor} 楼",
                        post.author.id.orEmpty(),
                        post.author.name,
                        state.thread?.subject.orEmpty()
                    )
                }
            }
            if (displayPosts.isNotEmpty() && (listState.canScrollBackward || listState.canScrollForward)) {
                val down = !listState.canScrollBackward ||
                    (listState.canScrollForward && listState.lastScrolledForward)
                SmallFloatingActionButton(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 8.dp),
                    shape = CircleShape,
                    onClick = {
                        threadScope.launch {
                            val last = listState.layoutInfo.totalItemsCount - 1
                            if (last >= 0) listState.animateScrollToItem(if (down) last else 0)
                        }
                    }
                ) {
                    Icon(
                        if (down) Icons.Default.VerticalAlignBottom else Icons.Default.VerticalAlignTop,
                        localizedUiText(if (down) "跳到本页底部" else "回到本页顶部")
                    )
                }
            }
        }
        Surface(Modifier.fillMaxWidth(), shadowElevation = 4.dp) {
            Button(
                onClick = {
                    if (isLoggedIn) {
                        cachedQuotePost = null
                        replyTargetKey = ""
                    } else YamiboToast.show(message = "请先登录后再使用回复功能")
                },
                enabled = forumId.isNotBlank() && state.thread?.isClosed != true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(localizedUiText(if (state.thread?.isClosed == true) "主题已关闭" else "回复主题")) }
        }
    }
    blockTarget?.let { NativeBlockMenuV2(it) { blockTarget = null } }
    replyPinForm?.let { form ->
        fun submit(pin: Boolean) {
            if (replyPinBusy) return
            replyPinBusy = true
            threadScope.launch {
                try {
                    vm.submitReplyPin(form, pin)
                    replyPinForm = null
                    YamiboToast.show(message = if (pin) "已置顶回复" else "已取消置顶")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    replyPinForm = null
                    YamiboToast.show(message = e.message ?: "未能确认操作，请刷新帖子")
                } finally {
                    replyPinBusy = false
                }
            }
        }
        AlertDialog(
            onDismissRequest = { if (!replyPinBusy) replyPinForm = null },
            title = { Text(localizedUiText("回帖置顶")) },
            text = { Text(localizedUiText("只影响这条回复，不会置顶整个主题。")) },
            confirmButton = {
                YamiboDialogTextButton(onClick = { submit(!form.isPinned) }, enabled = !replyPinBusy) {
                    Text(localizedUiText(if (form.isPinned) "取消置顶" else "置顶"))
                }
            },
            dismissButton = {
                TextButton(onClick = { replyPinForm = null }, enabled = !replyPinBusy) {
                    Text(localizedUiText("关闭"))
                }
            }
        )
    }
    ratingDialog?.let { post ->
        post.ratingSummary?.let { summary ->
            ForumRatingsDialog(
                summary = summary,
                loadAll = { onResult -> vm.loadAllRatings(post, onResult) },
                onDismiss = { ratingDialog = null }
            )
        }
    }
    commentDialog?.let { post ->
        val account = remember(post) { GlobalData.currentUid }
        val session = remember(post) { GlobalData.sessionGeneration }
        ForumCommentDialog(
            post = post,
            onDismiss = { commentDialog = null },
            onSubmit = { message ->
                check(account.isNotBlank() && account == GlobalData.currentUid && session == GlobalData.sessionGeneration) {
                    "登录状态已变化，请重新打开点评框"
                }
                vm.submitComment(post, message)
                YamiboToast.show(message = "点评已发表")
            }
        )
    }
    rateDialog?.let { post ->
        ForumRateDialog(
            post = post,
            loadPopout = { onResult -> vm.loadRatePopout(post, onResult) },
            onDismiss = { rateDialog = null },
            onSubmit = { score, reason, formHash ->
                vm.submitRate(post, score, reason, formHash) { result ->
                    YamiboToast.show(message = result)
                }
            }
        )
    }
    replyTargetKey?.let { key ->
        val quotePost = key.takeIf(String::isNotBlank)?.let { targetId ->
            state.posts.firstOrNull { it.id == targetId }
                ?: cachedQuotePost?.takeIf { it.id == targetId }
        }
        val quoteId = quotePost?.id ?: key.takeIf(String::isNotBlank)
        var sending by remember(key) { mutableStateOf(false) }
        val imageContext = LocalContext.current.applicationContext
        val selectedImages = vm.selectedReplyImages(quoteId)
        val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            vm.addReplyImages(quoteId, uris)
        }
        ForumReplyDialog(
            quotePost = quotePost,
            draftKey = "$threadId:${quoteId.orEmpty()}",
            initialText = vm.getReplyDraft(quoteId),
            onTextChange = { vm.updateReplyDraft(quoteId, it) },
            onDiscard = { vm.clearReplyDraft(quoteId); vm.clearReplyImages(quoteId) },
            selectedImages = selectedImages,
            onPickImages = { if (selectedImages.size < 4) imagePicker.launch("image/*") else YamiboToast.show(message = "最多选择 4 张图片") },
            onRemoveImage = { vm.removeReplyImage(quoteId, it) },
            busy = sending,
            onDismiss = { replyTargetKey = null },
            onSubmit = { message ->
                if (!sending) {
                    sending = true
                    vm.submitReply(message, quotePost, imageContext) { success, result ->
                        sending = false
                        if (success) replyTargetKey = null
                        YamiboToast.show(message = result)
                    }
                }
            }
        )
    }
    imagePreview?.let { preview ->
        ForumImagePreviewDialog(preview, cookie) { imagePreview = null }
    }
}

internal fun threadPostIndex(posts: List<ForumPost>, postId: String): Int {
    if (postId.isBlank()) return 0
    val index = posts.indexOfFirst { it.id == postId }
    if (index < 0) return 0
    return if (posts.any(ForumPost::isOriginalPost)) index else index + 1
}

@Composable
private fun ThreadBodyV2(
    state: ForumThreadState,
    posts: List<ForumPost>,
    cookie: String,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onOpenLink: (String) -> Unit,
    onGoToPage: (Int) -> Unit,
    onOpenRatings: (ForumPost) -> Unit,
    onVotePoll: (ForumPoll, List<String>) -> Unit,
    onComment: (ForumPost) -> Unit,
    onRate: (ForumPost) -> Unit,
    onReply: (ForumPost?) -> Unit,
    onEdit: (ForumPost) -> Unit,
    onShare: (ForumPost) -> Unit,
    onPinReply: (ForumPost) -> Unit,
    onOpenImage: (ForumPost, String) -> Unit,
    onLongClick: (ForumPost) -> Unit
) {
    val hasOriginalPost = posts.any { it.isOriginalPost }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = AccountListCardSpacing.Edge, end = AccountListCardSpacing.Edge,
            top = 12.dp, bottom = 60.dp
        ),
        verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
    ) {
        if (!hasOriginalPost) {
            state.thread?.let { thread ->
                item("thread-summary") {
                    AccountListCard {
                        ThreadSummaryV2(thread, state.onlyOriginalPoster)
                    }
                }
            }
        }
        items(posts, key = { post -> post.id }) { post ->
            ForumPostCardV2(
                post = post,
                thread = state.thread.takeIf { post.isOriginalPost },
                onlyOriginalPoster = state.onlyOriginalPoster,
                cookie = cookie,
                avatarRetryGeneration = state.avatarRetryGeneration,
                onOpenLink = onOpenLink,
                onOpenImage = { url -> onOpenImage(post, url) },
                onLongClick = { onLongClick(post) },
                onReply = { onReply(post) },
                onEdit = { onEdit(post) },
                onComment = { onComment(post) },
                onRate = { onRate(post) },
                onShare = { onShare(post) },
                onPinReply = if (!post.isOriginalPost && GlobalData.currentUid.isNotBlank() &&
                    state.thread?.author?.id == GlobalData.currentUid
                ) ({ onPinReply(post) }) else null,
                onOpenRatings = onOpenRatings,
                onVotePoll = onVotePoll
            )
        }
        if (posts.isNotEmpty()) {
            item("thread-pagination", contentType = "thread-pagination") {
                ForumPaginationV2(
                    page = state.page,
                    totalPages = state.totalPages,
                    enabled = !state.isLoading,
                    onGoToPage = onGoToPage
                )
            }
        }
    }
}

@Composable
private fun ThreadSummaryV2(
    thread: ForumThreadDetail,
    onlyOriginalPoster: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            text = thread.subject,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ForumThreadMetric(thread.viewCount.toString(), ForumMetric.Views)
                ForumThreadMetric(thread.replyCount.toString(), ForumMetric.Replies)
            }
            if (thread.lastPoster.isNotBlank()) {
                Text(
                    text = "${localizedUiText("最后回复")} ${thread.lastPoster}",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End
                )
            }
        }
        if (onlyOriginalPoster) SmallTagV2("只看楼主")
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ForumPostCardV2(
    post: ForumPost,
    thread: ForumThreadDetail?,
    onlyOriginalPoster: Boolean,
    cookie: String,
    avatarRetryGeneration: Int = 0,
    onOpenLink: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onLongClick: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onComment: () -> Unit,
    onRate: () -> Unit,
    onShare: () -> Unit,
    onPinReply: (() -> Unit)?,
    onOpenRatings: (ForumPost) -> Unit,
    onVotePoll: (ForumPoll, List<String>) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = onLongClick),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (post.isOriginalPost || post.isPinnedReply) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column {
            thread?.let { ThreadSummaryV2(it, onlyOriginalPoster) }
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val openAuthor = forumAuthorAction(post.author.id) { uid ->
                        onOpenLink(ForumActionUrls.userSpace(uid, "profile"))
                    }
                    AuthorAvatarV2(
                        name = post.author.name,
                        avatarUrl = post.author.avatarUrl,
                        size = 40,
                        onOpenProfile = openAuthor,
                        retryGeneration = avatarRetryGeneration
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            post.author.name,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.forumAuthorClickable(openAuthor)
                        )
                        Text(post.createdAt, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                    if (GlobalData.currentUid.isNotBlank() && post.author.id == GlobalData.currentUid) {
                        SmallActionText("编辑", onEdit, horizontalPadding = 8.dp)
                    }
                    SmallTagV2(if (post.isOriginalPost) "楼主" else "${post.floor} ${localizedUiText("楼")}")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    ForumPostContentV2(post, cookie, onOpenLink, onOpenImage, onReply, avatarRetryGeneration)
                }
                post.poll?.let { poll ->
                    Spacer(Modifier.height(6.dp))
                    ForumPollV2(poll) { optionIds -> onVotePoll(poll, optionIds) }
                }
                post.ratingSummary?.let { summary ->
                    ForumPostRatingV2(summary) { onOpenRatings(post) }
                }
                if (post.comments.isNotEmpty()) {
                    ForumCommentsV2(post.comments, avatarRetryGeneration = avatarRetryGeneration) { uid ->
                        onOpenLink(ForumActionUrls.userSpace(uid, "profile"))
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ForumPostFooter(post.editedAt) {
                    if (post.author.id != GlobalData.currentUid) SmallActionText("评分", onRate)
                    SmallActionText("点评", onComment)
                    SmallActionText("回复", onReply)
                    if (!post.isOriginalPost) SmallActionText("分享", onShare)
                    if (onPinReply != null) {
                        SmallActionText(if (post.isPinnedReply) "取消置顶" else "置顶", onPinReply)
                    }
                }
            }
        }
    }
}

@Composable
private fun PollOptionIndicator(selected: Boolean, multiple: Boolean) {
    val shape = if (multiple) RoundedCornerShape(6.dp) else CircleShape
    Box(
        modifier = Modifier
            .size(20.dp)
            .background(
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = shape
            )
            .then(
                if (!selected) Modifier.border(1.8.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f), shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun PollOptionRow(
    option: ForumPollOption,
    selected: Boolean,
    canVote: Boolean,
    showVoteStats: Boolean,
    multiple: Boolean,
    onClick: () -> Unit
) {
    val percent = (option.percent ?: 0f).coerceIn(0f, 100f)
    val optionColors = pollOptionColors(
        scheme = MaterialTheme.colorScheme,
        selected = selected,
        canVote = canVote
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (canVote) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(10.dp),
        color = optionColors.container,
        border = optionColors.border?.let { borderColor ->
            BorderStroke(if (canVote && selected) 1.5.dp else 1.dp, borderColor)
        }
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canVote) {
                    PollOptionIndicator(selected = selected, multiple = multiple)
                    Spacer(Modifier.width(10.dp))
                }
                if (!option.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = option.imageUrl,
                        contentDescription = option.text,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = option.text,
                    modifier = Modifier.weight(1f),
                    color = optionColors.content
                )
                if (showVoteStats) {
                    Spacer(Modifier.width(8.dp))
                    val percentText = if (percent % 1f == 0f) {
                        percent.toInt().toString()
                    } else {
                        percent.toString()
                    }
                    Text(
                        text = percentText + "% (" + (option.voteCount ?: 0) + localizedUiText("票") + ")",
                        color = optionColors.secondaryContent,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            if (showVoteStats) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(percent / 100f)
                            .height(5.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun ForumPollV2(
    poll: ForumPoll,
    onVote: ((List<String>) -> Unit)? = null
) {
    var selectedOptionIds by remember(poll) { mutableStateOf(emptySet<String>()) }
    val showVoteStats = poll.options.any { it.percent != null || it.voteCount != null }
    val canVote = !poll.hasVoted &&
        poll.formHash.isNullOrBlank().not() &&
        poll.actionUrl.isNullOrBlank().not() &&
        poll.options.all { !it.id.isNullOrBlank() } &&
        onVote != null
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = localizedUiText("投票"),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (poll.isMultipleChoice && poll.maxChoices > 1) {
                        localizedUiText("多选投票（最多 ${poll.maxChoices} 项）")
                    } else localizedUiText(poll.typeText),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                poll.participantCount?.let { count ->
                    Text(
                        text = "${localizedUiText("共有")} $count ${localizedUiText("人参与")}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (poll.participantCount != null && poll.remainingText != null) {
                    Spacer(Modifier.width(12.dp))
                }
                poll.remainingText?.let { remaining ->
                    Text(
                        text = remaining,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            poll.options.forEach { option ->
                val optionId = option.id
                PollOptionRow(
                    option = option,
                    selected = optionId != null && selectedOptionIds.contains(optionId),
                    canVote = canVote,
                    showVoteStats = showVoteStats,
                    multiple = poll.isMultipleChoice,
                    onClick = {
                        optionId?.let { id ->
                            selectedOptionIds = if (id in selectedOptionIds) {
                                selectedOptionIds - id
                            } else if (poll.isMultipleChoice) {
                                if (selectedOptionIds.size < poll.maxChoices.coerceAtLeast(1)) {
                                    selectedOptionIds + id
                                } else {
                                    YamiboToast.show(message = "最多可选 ${poll.maxChoices} 项")
                                    selectedOptionIds
                                }
                            } else {
                                setOf(id)
                            }
                        }
                    }
                )
            }
            if (canVote) {
                Button(
                    onClick = { onVote.invoke(selectedOptionIds.toList()) },
                    enabled = selectedOptionIds.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(localizedUiText("提交投票"))
                }
            } else if (!showVoteStats) {
                Text(
                    text = localizedUiText("投票后显示结果"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            poll.statusText?.let { status ->
                Text(
                    text = status,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun ForumPostRatingV2(
    summary: ForumPostRatingSummary,
    onOpenRatings: (ForumPostRatingSummary) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpenRatings(summary) },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    forumText(35780, 20998),
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                if (summary.ratings.size > RATINGS_PREVIEW_LIMIT) {
                    Text(
                        text = localizedUiText("查看全部评分"),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (summary.participantText.isNotBlank()) {
                    Text(
                        summary.participantText,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (summary.scoreText.isNotBlank()) {
                    Text(
                        summary.scoreText,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    forumText(29702, 30001),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (summary.ratings.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                previewForumItems(summary.ratings, RATINGS_PREVIEW_LIMIT).forEach { rating ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            rating.userName.ifBlank { forumText(21311, 21517) },
                            Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            rating.score,
                            Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            rating.reason,
                            Modifier.weight(1f),
                            textAlign = TextAlign.End,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

/** 点评随楼层一起加载，展开时直接显示已有条目。 */
@Composable
internal fun ForumCommentsV2(
    comments: List<ForumComment>,
    avatarRetryGeneration: Int = 0,
    onOpenProfile: (String) -> Unit
) {
    var expanded by remember(comments) { mutableStateOf(false) }
    val visible = previewForumItems(comments, COMMENTS_PREVIEW_LIMIT, expanded)
    val hasMore = comments.size > COMMENTS_PREVIEW_LIMIT
    val commentStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${localizedUiText("点评")}（${comments.size}）",
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                if (hasMore) {
                    Text(
                        text = localizedUiText(if (expanded) "收起" else "查看更多点评"),
                        modifier = Modifier.clickable { expanded = !expanded },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            visible.forEach { comment ->
                Row(verticalAlignment = Alignment.Top) {
                    val openAuthor = forumAuthorAction(comment.authorUid, onOpenProfile)
                    AuthorAvatarV2(
                        name = comment.authorName,
                        avatarUrl = comment.authorAvatarUrl,
                        size = 28,
                        onOpenProfile = openAuthor,
                        retryGeneration = avatarRetryGeneration
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = comment.authorName,
                                fontWeight = FontWeight.SemiBold,
                                style = commentStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).forumAuthorClickable(openAuthor)
                            )
                            if (comment.createdAt.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = comment.createdAt,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        Spacer(Modifier.height(1.dp))
                        ForumInlineText(
                            text = comment.message,
                            images = comment.messageImages,
                            cacheOnly = true,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = commentStyle.fontSize,
                            lineHeight = commentStyle.lineHeight
                        )
                    }
                }
            }
        }
    }
}

internal const val RATINGS_PREVIEW_LIMIT = 3
internal const val COMMENTS_PREVIEW_LIMIT = 3

internal fun <T> previewForumItems(
    items: List<T>,
    limit: Int,
    expanded: Boolean = false
): List<T> = if (expanded || items.size <= limit) items else items.take(limit)

@Composable
internal fun ForumPostContentV2(
    post: ForumPost,
    cookie: String,
    onOpenLink: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onReply: () -> Unit = {},
    retryGeneration: Int = 0
) {
    if (post.blocks.isEmpty() && post.attachments.isEmpty() && post.signatureBlocks.isEmpty()) {
        Text("该楼层没有可显示的内容", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    ForumPostBlocksV2(post.blocks, cookie, onOpenLink, onOpenImage, onReply)
    val inlineImages = post.blocks.flattenedImages.toHashSet()
    if (post.blocks.isNotEmpty() && post.attachments.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
    }
    post.attachments.forEach { attachment ->
        if (attachment.isImage && attachment.url !in inlineImages) {
            ForumPostImageV2(attachment.url, attachment.filename, cookie, onOpenImage)
        } else if (!attachment.isImage) {
            ForumAttachmentRowV2(attachment, onOpenLink)
        }
    }
    if (post.signatureBlocks.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(8.dp))
        Text(
            localizedUiText("个性签名"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        ForumPostBlocksV2(post.signatureBlocks, cookie, onOpenLink, onOpenImage, onReply, retryGeneration)
    }
}

@Composable
private fun ForumPostBlocksV2(
    blocks: List<ForumPostBlock>,
    cookie: String,
    onOpenLink: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onReply: () -> Unit,
    retryGeneration: Int = 0
) {
    blocks.forEachIndexed { index, block ->
        val previous = blocks.getOrNull(index - 1)
        if (previous != null && (previous !is ForumPostBlock.Text || block !is ForumPostBlock.Text)) {
            Spacer(Modifier.height(10.dp))
        }
        when (block) {
            is ForumPostBlock.Text -> ForumPostTextV2(block, cookie, onOpenLink)
            is ForumPostBlock.Image -> ForumPostImageV2(block.url, block.description, cookie, onOpenImage, retryGeneration)
            is ForumPostBlock.Quote -> ForumPostQuoteV2(block.text)
            is ForumPostBlock.Code -> ForumPostCodeV2(block.text)
            is ForumPostBlock.Collapse -> ForumPostCollapseV2(block, cookie, onOpenLink, onOpenImage, onReply, retryGeneration)
            is ForumPostBlock.Locked -> ForumPostLockedV2(block.text, onReply)
            is ForumPostBlock.Notice -> ForumPostNoticeV2(block.text)
            is ForumPostBlock.Media -> ForumPostMediaV2(block.url, onOpenLink)
        }
    }
}

@Composable
private fun ForumPostQuoteV2(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp
        )
    }
}

@Composable
private fun ForumPostCodeV2(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = text,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun ForumPostCollapseV2(
    block: ForumPostBlock.Collapse,
    cookie: String,
    onOpenLink: (String) -> Unit,
    onOpenImage: (String) -> Unit,
    onReply: () -> Unit,
    retryGeneration: Int
) {
    var expanded by rememberSaveable(block.title) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = block.title,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            if (expanded && block.blocks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ForumPostBlocksV2(block.blocks, cookie, onOpenLink, onOpenImage, onReply, retryGeneration)
            }
        }
    }
}

@Composable
private fun ForumPostLockedV2(text: String, onReply: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onReply),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun ForumPostNoticeV2(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ForumPostMediaV2(url: String, onOpenLink: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpenLink(url) },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.AttachFile, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "媒体内容：$url",
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun NativeBlockMenuV2(target: NativeForumBlockTarget, onDismiss: () -> Unit) {
    val contentName = when (target.type) {
        ForumBlockedItem.TYPE_THREAD -> "主题"
        ForumBlockedItem.TYPE_BLOG -> "日志"
        ForumBlockedItem.TYPE_DOING -> "记录"
        else -> "楼层"
    }
    val spaceContent = target.type == ForumBlockedItem.TYPE_BLOG || target.type == ForumBlockedItem.TYPE_DOING
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        YamiboDialogSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
        ) {
            Column(Modifier.yamiboDialogContentInsets(20.dp)) {
                Text(
                    "加入屏蔽名单",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "$contentName：${target.title}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (target.authorName.isNotBlank()) {
                    Text(
                        "用户：${target.authorName}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))

                if (target.authorUid.toLongOrNull()?.let { it > 0 } == true &&
                    target.authorUid != GlobalData.currentUid && target.authorName.isNotBlank()
                ) {
                    BlockActionRowV2(
                        icon = Icons.Default.Person,
                        title = "屏蔽用户",
                        description = if (spaceContent) "隐藏该用户的内容，并同步到论坛黑名单" else "隐藏该用户的主题和楼层",
                        onClick = {
                            ForumBlocklistManager.add(
                                ForumBlockedItem.TYPE_USER,
                                target.authorUid,
                                target.authorName,
                                target.authorUid,
                                target.authorName
                            )
                            onDismiss()
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }

                if (!spaceContent || target.id.toLongOrNull()?.let { it > 0 } == true) BlockActionRowV2(
                    icon = Icons.Default.Block,
                    title = "屏蔽$contentName",
                    description = if (spaceContent) "只在本机隐藏这条$contentName" else "只隐藏当前$contentName",
                    onClick = {
                        ForumBlocklistManager.add(
                            target.type,
                            target.id,
                            target.title,
                            target.authorUid,
                            target.authorName,
                            target.threadTitle
                        )
                        onDismiss()
                    }
                )
                Spacer(Modifier.height(4.dp))
                YamiboDialogTextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("取消")
                }
            }
        }
    }
}

@Composable
private fun BlockActionRowV2(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
            )
        }
    }
}

private fun forumAuthorAction(uid: String?, onOpenProfile: (String) -> Unit): (() -> Unit)? {
    val numericUid = uid?.takeIf { it.all(Char::isDigit) && (it.toLongOrNull() ?: 0L) > 0L } ?: return null
    return { onOpenProfile(numericUid) }
}

private fun Modifier.forumAuthorClickable(onOpenProfile: (() -> Unit)?): Modifier =
    if (onOpenProfile != null) clickable(onClick = onOpenProfile) else this

@Composable
internal fun AuthorAvatarV2(
    name: String,
    avatarUrl: String?,
    size: Int,
    onOpenProfile: (() -> Unit)? = null,
    retryGeneration: Int = 0
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.dp.roundToPx() }
    val candidates = remember(avatarUrl) { spaceAvatarCandidates(avatarUrl) }
    var state by remember(avatarUrl, sizePx) { mutableStateOf(AvatarLoadState()) }
    var reloadNonce by remember(avatarUrl, sizePx) { mutableIntStateOf(0) }
    var appliedRetryGeneration by remember(avatarUrl, sizePx) { mutableIntStateOf(retryGeneration) }
    LaunchedEffect(retryGeneration) {
        if (appliedRetryGeneration != retryGeneration) {
            appliedRetryGeneration = retryGeneration
            // Retry an exhausted or blocked chain, not an already visible/cached or in-progress avatar.
            val next = state.onRefresh(candidates.size)
            if (next != state) {
                state = next
                reloadNonce++
            }
        }
    }
    LaunchedEffect(state, candidates) {
        if (state.shouldRetry(candidates.size)) {
            delay(1500)
            val next = state.onRetry(candidates.size)
            if (next != state) {
                state = next
                reloadNonce++
            }
        }
    }
    val activeState = state
    val target = if (activeState.blocked) null else candidates.getOrNull(activeState.attempt)
    val request = remember(context, target, sizePx, reloadNonce) {
        target?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(sizePx, sizePx)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
    }
    Surface(Modifier.size(size.dp).forumAuthorClickable(onOpenProfile), CircleShape, MaterialTheme.colorScheme.surfaceVariant) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!activeState.loaded) {
                Text(name.take(1).ifBlank { "?" }, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (request != null) {
                key(reloadNonce) {
                    AsyncImage(
                        model = request,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        onError = { error ->
                            if (state == activeState) {
                                val failure = error.result.throwable
                                ForumImageSessionPolicy.recordAvatarFailure(avatarUrl, failure)
                                state = state.onFailure(
                                    retryable = ForumImageSessionPolicy.isRetryableAvatarFailure(failure),
                                    stop = ForumImageSessionPolicy.shouldStopImageFallback(failure)
                                )
                            }
                        },
                        onSuccess = { if (state == activeState) state = state.copy(loaded = true) },
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallTagV2(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                localizedUiText(text),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp
            )
        }
    }
}

/** Give the actions priority; clip the timestamp before taking width away from the buttons. */
@Composable
internal fun ForumPostFooter(
    editedAt: String?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (editedAt.isNullOrBlank()) {
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                text = localizedUiText("修改于") + " " + editedAt,
                modifier = Modifier.weight(1f).padding(end = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) { actions() }
    }
}

@Composable
internal fun SmallActionText(text: String, onClick: () -> Unit, horizontalPadding: Dp = 4.dp) {
    Text(
        localizedUiText(text),
        modifier = Modifier.clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EmptyForumMessageV2(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(localizedUiText(message), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LoadingMoreV2() {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun InlineErrorV2(message: String) {
    Text(localizedUiText(message), Modifier.fillMaxWidth().padding(14.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
}

@Composable
private fun ForumErrorV2(
    message: String,
    onRetry: () -> Unit,
    onVerify: (() -> Unit)? = null
) {
    YamiboLoadError(
        title = "论坛暂时无法打开",
        message = message,
        onRetry = onVerify ?: onRetry,
        buttonText = if (onVerify == null) "刷新页面" else "在浏览器中验证"
    )
}

@Composable
private fun ForumPostTextV2(
    block: ForumPostBlock.Text,
    cookie: String,
    onOpenLink: (String) -> Unit
) {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceLum = surfaceColor.luminance()
    val accountScope = remember(GlobalData.sessionGeneration, GlobalData.currentUid, cookie) {
        ForumImageSessionPolicy.accountCacheScope(
            uid = GlobalData.currentUid,
            sessionGeneration = GlobalData.sessionGeneration,
            cookie = cookie
        )
    }
    val inlineContent = remember(block, cookie, accountScope) {
        val map = linkedMapOf<String, InlineTextContent>()
        block.parts.forEachIndexed { index, part ->
            val smiley = part.smileyUrl ?: return@forEachIndexed
            val id = "smiley_$index"
            map[id] = InlineTextContent(
                Placeholder(width = 20.sp, height = 20.sp, placeholderVerticalAlign = PlaceholderVerticalAlign.Center)
            ) {
                AsyncImage(
                    model = ForumImageSessionPolicy.applyImageRequestPolicy(
                        builder = ImageRequest.Builder(context)
                            .data(smiley)
                            .addHeader("User-Agent", RequestConfig.UA),
                        url = smiley,
                        cookie = cookie,
                        accountScope = accountScope
                    ).build(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        map
    }
    val annotated = remember(block, linkColor, surfaceLum) {
        buildAnnotatedString {
            block.parts.forEachIndexed { index, part ->
                if (part.smileyUrl != null) {
                    appendInlineContent("smiley_$index", part.text)
                } else {
                    val safeColor = part.color?.let { rgb ->
                        val candidate = Color(0xFF000000L or rgb.toLong())
                        val l1 = maxOf(candidate.luminance(), surfaceLum) + 0.05f
                        val l2 = minOf(candidate.luminance(), surfaceLum) + 0.05f
                        if (l1 / l2 >= 3.0f) candidate else null
                    }
                    val decoration = when {
                        part.url != null && part.strike ->
                            TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                        part.url != null -> TextDecoration.Underline
                        part.strike -> TextDecoration.LineThrough
                        else -> null
                    }
                    val hasStyle = part.url != null || part.bold || part.italic || decoration != null || safeColor != null
                    if (part.url != null) pushStringAnnotation("URL", part.url)
                    if (hasStyle) {
                        pushStyle(
                            SpanStyle(
                                color = when {
                                    part.url != null -> linkColor
                                    safeColor != null -> safeColor
                                    else -> Color.Unspecified
                                },
                                fontWeight = if (part.bold) FontWeight.Bold else null,
                                fontStyle = if (part.italic) FontStyle.Italic else null,
                                textDecoration = decoration
                            )
                        )
                    }
                    append(part.text)
                    if (hasStyle) pop()
                    if (part.url != null) pop()
                }
            }
        }
    }
    var layoutResult by remember(annotated) { mutableStateOf<TextLayoutResult?>(null) }
    val hasLinks = remember(block) { block.parts.any { it.url != null } }
    Text(
        text = annotated,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, lineHeight = 25.sp),
        onTextLayout = { layoutResult = it },
        modifier = if (hasLinks) {
            Modifier.pointerInput(annotated) {
                detectTapGestures { offset ->
                    val position = layoutResult?.getOffsetForPosition(offset) ?: return@detectTapGestures
                    annotated.getStringAnnotations("URL", position, position).firstOrNull()?.item?.let(onOpenLink)
                }
            }
        } else Modifier
    )
}

@Composable
private fun ForumPostImageV2(
    url: String,
    description: String,
    cookie: String,
    onOpenImage: (String) -> Unit,
    retryGeneration: Int = 0
) {
    val context = LocalContext.current
    val accountScope = remember(GlobalData.sessionGeneration, GlobalData.currentUid, cookie) {
        ForumImageSessionPolicy.accountCacheScope(
            uid = GlobalData.currentUid,
            sessionGeneration = GlobalData.sessionGeneration,
            cookie = cookie
        )
    }
    var retryNonce by remember(url, accountScope) { mutableIntStateOf(0) }
    val request = remember(context, url, cookie, accountScope, retryNonce) {
        ForumImageSessionPolicy.applyImageRequestPolicy(
            builder = ImageRequest.Builder(context).data(url).crossfade(true)
                .addHeader("User-Agent", RequestConfig.UA)
                .bitmapConfig(Bitmap.Config.RGB_565),
            url = url,
            cookie = cookie,
            accountScope = accountScope,
            forceNetworkRefresh = retryNonce > 0
        ).build()
    }
    Surface(
        Modifier.fillMaxWidth(),
        RoundedCornerShape(10.dp),
        MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        key(retryNonce) {
            SubcomposeAsyncImage(
                model = request,
                contentDescription = description.ifBlank { "帖子图片" },
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenImage(url) },
                loading = {
                    Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
                    }
                },
                error = {
                    // 仅在失败占位已显示后收到帖子刷新，才重试同一张签名图。
                    val failedAt = remember { retryGeneration }
                    if (failedAt != retryGeneration) LaunchedEffect(retryGeneration) { retryNonce++ }
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Image, null)
                        Text("图片加载失败", style = MaterialTheme.typography.bodySmall)
                    }
                }
            )
        }
    }
}

@Composable
private fun ForumAttachmentRowV2(attachment: ForumPostAttachment, onOpenLink: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpenLink(attachment.url) },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AttachFile, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(attachment.filename, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
@Composable
private fun ForumRatingsDialog(
    summary: ForumPostRatingSummary,
    loadAll: ((Result<List<ForumPostRating>>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val blocklistEnabled by ForumBlocklistManager.enabled.collectAsState()
    val blockedItems by ForumBlocklistManager.items.collectAsState()
    var ratings by remember { mutableStateOf<List<ForumPostRating>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loadAll { result ->
            result
                .onSuccess { fullRatings ->
                    val visibleRatings = fullRatings.filterNot {
                        isBlocked(
                            ForumBlockedItem.TYPE_USER,
                            it.authorUid.orEmpty(),
                            it.authorUid,
                            blocklistEnabled,
                            blockedItems
                        )
                    }
                    // 完整评分接口的部分模板不返回理由，使用帖子预览中已有的理由补齐；
                    // 完整接口有值时优先保留服务端返回值。
                    val merged = visibleRatings.map { rating ->
                        if (rating.reason.isNotBlank()) {
                            rating
                        } else {
                            rating.copy(
                                reason = summary.ratings
                                    .firstOrNull { preview -> preview.userName == rating.userName }
                                    ?.reason
                                    .orEmpty()
                            )
                        }
                    }
                    ratings = merged.ifEmpty { summary.ratings }
                }
                .onFailure { loadError = it.message ?: "评分明细加载失败" }
        }
    }

    val displayRatings = (ratings ?: summary.ratings).filterNot {
        isBlocked(
            ForumBlockedItem.TYPE_USER,
            it.authorUid.orEmpty(),
            it.authorUid,
            blocklistEnabled,
            blockedItems
        )
    }
    val showLoading = ratings == null && loadError == null

    Dialog(onDismissRequest = onDismiss) {
        YamiboDialogSurface(tonalElevation = 0.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .yamiboDialogContentInsets()
            ) {
                Text(
                    text = localizedUiText("查看全部评分"),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = localizedUiText("评分"),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = localizedUiText("用户名"),
                            modifier = Modifier.weight(1.2f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = localizedUiText("时间"),
                            modifier = Modifier.weight(1.25f),
                            textAlign = TextAlign.End,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    when {
                        showLoading -> {
                            Box(
                                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        }
                        displayRatings.isEmpty() -> {
                            Text(
                                text = localizedUiText(loadError ?: "暂无评分明细"),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                textAlign = TextAlign.Center,
                                color = if (loadError != null) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> {
                            displayRatings.forEach { rating ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = rating.score.ifBlank { "—" },
                                        modifier = Modifier.weight(1f),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = rating.userName.ifBlank { localizedUiText("未知用户") },
                                        modifier = Modifier.weight(1.2f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = rating.createdAt.orEmpty().ifBlank { "—" },
                                        modifier = Modifier.weight(1.25f),
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                                    )
                                }
                                if (rating.reason.isNotBlank()) {
                                    Text(
                                        text = rating.reason,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    if (summary.scoreText.isNotBlank() || summary.participantText.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (summary.scoreText.isNotBlank()) {
                                        localizedUiText("总计") + ": " + summary.scoreText
                                    } else {
                                        summary.participantText
                                    },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (
                                    summary.scoreText.isNotBlank() &&
                                    summary.participantText.isNotBlank()
                                ) {
                                    Text(
                                        text = summary.participantText,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                                    )
                                }
                            }
                        }
                    }
                }
                YamiboDialogTextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 4.dp)
                ) {
                    Text(localizedUiText("关闭"))
                }
            }
        }
    }
}

@Composable
internal fun ForumCommentDialog(
    post: ForumPost,
    onDismiss: () -> Unit,
    onSubmit: suspend (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var busy by remember(post.id) { mutableStateOf(false) }
    var error by remember(post.id) { mutableStateOf<String?>(null) }
    YamiboTextEditorDialog(
        title = "点评 · " + post.floor + " 楼",
        subtitle = error ?: "点评内容会显示在该楼层下方",
        draftKey = post.id,
        busy = busy,
        placeholder = "请输入点评内容",
        confirmLabel = "发表点评",
        minLines = 4,
        maxLines = 8,
        showForumSmilies = true,
        onDismiss = { if (!busy) onDismiss() },
        onConfirm = { message ->
            if (!busy) {
                busy = true
                error = null
                scope.launch {
                    try {
                        onSubmit(message)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: java.io.IOException) {
                        error = "网络异常，未确认点评结果，请先刷新帖子核对"
                        return@launch
                    } catch (e: Exception) {
                        error = e.message?.takeIf { it.isNotBlank() } ?: "点评失败，请稍后重试"
                        return@launch
                    } finally {
                        busy = false
                    }
                    onDismiss()
                }
            }
        }
    )
}

/** 漫画相关板块 ID：30=中文百合漫画区，37=百合漫画图源区 */
private val MANGA_FORUM_IDS = setOf("30", "37")

/** Discuz 回复最短字数（与论坛 minpostsize 默认一致）。 */
private const val MIN_REPLY_CHARS = 21

/** 原生图片预览参数 */
internal data class ForumImagePreview(
    val urls: List<String>,
    val index: Int,
    val title: String,
    val fallbackUrls: List<String> = emptyList()
)

@Composable
internal fun ForumRateDialog(
    post: ForumPost,
    loadPopout: ((Result<ForumRatePopout>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (score: Int, reason: String, formHash: String?) -> Unit
) {
    var popout by remember { mutableStateOf<ForumRatePopout?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedScore by remember { mutableStateOf<Int?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    LaunchedEffect(post.id, reloadKey) {
        popout = null
        loadError = null
        loadPopout { result ->
            result
                .onSuccess { loaded ->
                    popout = loaded
                    val list = loaded.availableScores.sortedBy { it.score }
                    if (selectedScore == null || list.none { it.score == selectedScore }) {
                        selectedScore = list.firstOrNull { it.score > 0 }?.score ?: list.firstOrNull()?.score
                    }
                }
                .onFailure { loadError = it.message ?: "评分信息加载失败" }
        }
    }

    val scores = remember(popout) { popout?.availableScores.orEmpty().sortedBy { it.score } }
    var selectedReason by remember(post.id) { mutableStateOf("") }
    YamiboTextEditorDialog(
        title = "${localizedUiText("评分")} · ${post.floor} ${localizedUiText("楼")}",
        placeholder = localizedUiText("评分理由（可选）"),
        confirmLabel = localizedUiText("提交评分"),
        minimumLength = 0,
        minLines = 2,
        maxLines = 4,
        inputVisible = scores.isNotEmpty(),
        confirmEnabled = selectedScore != null,
        onDismiss = onDismiss,
        onConfirm = { reason ->
            selectedScore?.let { score ->
                onSubmit(score, reason, popout?.formHash)
                onDismiss()
            }
        },
        beforeInput = { setReason ->
            when {
                loadError != null -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { reloadKey++ }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = localizedUiText("重新加载"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                popout == null -> Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                scores.isEmpty() -> Text(
                    text = localizedUiText("今日评分额度已用完或暂无可用分值"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> {
                    RatingPickerRow(
                        title = "评分分值",
                        selectedLabel = scores.firstOrNull { it.score == selectedScore }?.label ?: localizedUiText("请选择"),
                        options = scores.map { it.label },
                        selectedIndex = scores.indexOfFirst { it.score == selectedScore },
                        onSelect = { index -> selectedScore = scores[index].score }
                    )
                    val reasons = popout?.defaultReasons.orEmpty()
                    if (reasons.isNotEmpty()) {
                        RatingPickerRow(
                            title = "预设理由",
                            selectedLabel = selectedReason.ifBlank { localizedUiText("选择理由") },
                            options = reasons,
                            selectedIndex = reasons.indexOf(selectedReason),
                            onSelect = { index ->
                                selectedReason = reasons[index]
                                setReason(reasons[index])
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun RatingPickerRow(
    title: String,
    selectedLabel: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    YamiboChoiceRow(
        title = title,
        selectedLabel = selectedLabel,
        options = options,
        selectedIndex = selectedIndex,
        onSelect = onSelect
    )
}
@Composable
private fun ForumReplyDialog(
    quotePost: ForumPost?,
    draftKey: String,
    initialText: String,
    onTextChange: (String) -> Unit,
    onDiscard: () -> Unit,
    selectedImages: List<Uri>,
    onPickImages: () -> Unit,
    onRemoveImage: (Uri) -> Unit,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val quoteSubtitle = quotePost?.let { post ->
        val authorName = post.author.name.trim()
        if (authorName.isNotEmpty()) {
            "引用 #${post.floor} 楼 · $authorName"
        } else {
            "将以引用该楼层的形式发表回复"
        }
    }
    YamiboTextEditorDialog(
        title = if (quotePost == null) {
            localizedUiText("回复主题")
        } else {
            localizedUiText("回复") + " #" + quotePost.floor + " " + localizedUiText("楼")
        },
        draftKey = draftKey,
        initialText = initialText,
        onTextChange = onTextChange,
        onDiscard = onDiscard,
        subtitle = quoteSubtitle,
        placeholder = localizedUiText("请输入回复内容"),
        confirmLabel = localizedUiText("发表回复"),
        busy = busy,
        minimumLength = if (quotePost == null) MIN_REPLY_CHARS else 1,
        minLines = 5,
        maxLines = 12,
        showForumSmilies = true,
        showCancelAction = false,
        onPickImages = onPickImages,
        beforeInput = {
            if (selectedImages.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(selectedImages, key = { _, uri -> uri.toString() }) { index, uri ->
                        Box(Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))) {
                            AsyncImage(uri, "已选图片 ${index + 1}", Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop)
                            Surface(modifier = Modifier.align(Alignment.TopEnd),
                                shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
                                IconButton(enabled = !busy, onClick = { onRemoveImage(uri) },
                                    modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Close, "移除图片 ${index + 1}",
                                        modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        onDismiss = onDismiss,
        onConfirm = onSubmit
    )
}

@Composable
internal fun ForumImagePreviewDialog(
    preview: ForumImagePreview,
    cookie: String,
    onDismiss: () -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = preview.index,
        pageCount = { preview.urls.size }
    )
    val scope = rememberCoroutineScope()
    var showChrome by remember { mutableStateOf(true) }
    var isMultiTouch by remember { mutableStateOf(false) }
    val zoomedPages = remember(preview.urls) { mutableStateMapOf<Int, Boolean>() }
    var viewportWidth by remember { mutableIntStateOf(0) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val dialogView = LocalView.current
        val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow, showChrome) {
            val window = dialogWindow ?: return@LaunchedEffect
            // 仅设置图片预览自己的窗口，关闭时不改变论坛页面系统栏状态。
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            val controller = WindowCompat.getInsetsController(window, dialogView)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (showChrome) controller.show(WindowInsetsCompat.Type.systemBars())
            else controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { viewportWidth = it.width }
                .pointerInput(Unit) {
                    // 同漫画阅读器：双指手势优先交给图片缩放，而非外层翻页器。
                    try {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                isMultiTouch = event.changes.count { it.pressed } > 1
                            }
                        }
                    } finally {
                        isMultiTouch = false
                    }
                }
        ) {
            val imagePage: @Composable (Int) -> Unit = { page ->
                ZoomableForumImage(
                    url = preview.urls[page],
                    fallbackUrl = preview.fallbackUrls.getOrElse(page) { "" },
                    cookie = cookie,
                    onZoomChanged = { zoomedPages[page] = it },
                    onTap = { offset, isZoomed ->
                        when (forumImagePreviewTap(showChrome, isZoomed, preview.urls.size, offset.x, viewportWidth)) {
                            ForumImageTapAction.ToggleChrome -> showChrome = !showChrome
                            ForumImageTapAction.Previous -> scope.launch {
                                pagerState.animateScrollToPage((pagerState.targetPage - 1).coerceAtLeast(0))
                            }
                            ForumImageTapAction.Next -> scope.launch {
                                pagerState.animateScrollToPage((pagerState.targetPage + 1).coerceAtMost(preview.urls.lastIndex))
                            }
                        }
                    }
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                if (preview.urls.size == 1) {
                    imagePage(0)
                } else if (preview.urls.isNotEmpty()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 16.dp,
                        userScrollEnabled = canSwipeForumImages(
                            preview.urls.size, isMultiTouch, zoomedPages[pagerState.currentPage] == true
                        )
                    ) { page -> imagePage(page) }
                }
            }
            if (showChrome) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .statusBarsPadding()
                        .padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "退出图片预览", tint = Color.White)
                    }
                    Text(
                        text = preview.title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${preview.urls.size}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (preview.urls.size > 1) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    (pagerState.currentPage - 1).coerceAtLeast(0)
                                )
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上一张",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    (pagerState.currentPage + 1).coerceAtMost(preview.urls.size - 1)
                                )
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下一张",
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableForumImage(
    url: String,
    fallbackUrl: String = "",
    cookie: String,
    onZoomChanged: (Boolean) -> Unit,
    onTap: (Offset, Boolean) -> Unit
) {
    val context = LocalContext.current
    val accountScope = remember(GlobalData.sessionGeneration, GlobalData.currentUid, cookie) {
        ForumImageSessionPolicy.accountCacheScope(
            uid = GlobalData.currentUid,
            sessionGeneration = GlobalData.sessionGeneration,
            cookie = cookie
        )
    }
    var useFallback by remember(url, fallbackUrl, accountScope) { mutableStateOf(false) }
    var retryNonce by remember(url, fallbackUrl, accountScope) { mutableIntStateOf(0) }
    val canUseFallback = fallbackUrl.isNotBlank() && fallbackUrl != url
    val activeUrl = if (useFallback && canUseFallback) fallbackUrl else url
    var isImageError by remember(activeUrl, accountScope, retryNonce) { mutableStateOf(false) }
    var timedOut by remember(activeUrl, accountScope, retryNonce) { mutableStateOf(false) }
    var canAttemptFallback by remember(activeUrl, accountScope, retryNonce) { mutableStateOf(true) }
    val zoomState = key(activeUrl, accountScope, retryNonce) {
        rememberZoomableImageState(
            rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 6f))
        )
    }
    LaunchedEffect(zoomState) {
        snapshotFlow { (zoomState.zoomableState.zoomFraction ?: 0f) > 0.001f }
            .collect { onZoomChanged(it) }
    }
    LaunchedEffect(zoomState, zoomState.isImageDisplayed) {
        if (!zoomState.isImageDisplayed) {
            delay(30_000)
            if (!zoomState.isImageDisplayed) timedOut = true
        }
    }

    // As in the horizontal manga reader, keep Coil's loading/failed states outside Telephoto.
    // Retain the same authenticated request policy, scoped cache, fallback and explicit retry.
    val request = remember(context, activeUrl, cookie, accountScope, retryNonce) {
        ForumImageSessionPolicy.applyImageRequestPolicy(
            builder = ImageRequest.Builder(context).data(activeUrl).crossfade(true)
                .addHeader("User-Agent", RequestConfig.UA),
            url = activeUrl,
            cookie = cookie,
            accountScope = accountScope,
            forceNetworkRefresh = retryNonce > 0
        ).listener(
            onStart = { isImageError = false },
            onSuccess = { _, _ -> isImageError = false },
            onError = { _, result ->
                canAttemptFallback = !ForumImageSessionPolicy.shouldStopImageFallback(result.throwable)
                isImageError = true
            }
        ).build()
    }

    LaunchedEffect(isImageError, activeUrl, retryNonce) {
        if (isImageError && !useFallback && canUseFallback && canAttemptFallback) useFallback = true
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        key(activeUrl, accountScope, retryNonce) {
            // 同漫画阅读器的原生 Telephoto，按实际图片边界拖动，支持双指及双击缩放。
            ZoomableAsyncImage(
                model = request,
                contentDescription = "图片预览",
                modifier = Modifier.fillMaxSize(),
                state = zoomState,
                contentScale = ContentScale.Fit,
                onClick = { offset ->
                    onTap(offset, (zoomState.zoomableState.zoomFraction ?: 0f) > 0.001f)
                }
            )
        }

        val waitingForFallback = isImageError && !useFallback && canUseFallback && canAttemptFallback
        val displayState = forumImageDisplayState(zoomState.isImageDisplayed, isImageError, timedOut, waitingForFallback)
        if (displayState == ForumImageDisplayState.LOADING) {
            CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 2.dp, color = Color.White)
        } else if (displayState == ForumImageDisplayState.ERROR) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Image, null, tint = Color.White)
                Text(if (timedOut && !isImageError) "图片加载超时" else "图片加载失败",
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    useFallback = false
                    retryNonce++
                }) {
                    Text("点击重试", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun forumText(vararg codePoints: Int): String =
    localizedUiText(codePoints.map(Int::toChar).toCharArray().concatToString())
