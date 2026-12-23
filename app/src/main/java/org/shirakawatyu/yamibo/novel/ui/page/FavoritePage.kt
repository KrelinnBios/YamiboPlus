package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.component.yamiboCapsuleLabelAlignment
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLabeledFormField
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import org.shirakawatyu.yamibo.novel.ui.component.YamiboManagementCapsule
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog as AlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.yamiboMenuContentInsets
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDropdownMenu
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDropdownItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.shirakawatyu.yamibo.novel.R
import org.shirakawatyu.yamibo.novel.bean.Favorite
import org.shirakawatyu.yamibo.novel.bean.MangaUpdateCheckStrategy
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.item.FavoriteItem
import org.shirakawatyu.yamibo.novel.item.favoriteTypeStripeColor
import org.shirakawatyu.yamibo.novel.openNativeForumPost
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboDangerColor
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogSurface
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.vm.FavoriteVM
import org.shirakawatyu.yamibo.novel.ui.vm.FavoriteTypeResolver
import org.shirakawatyu.yamibo.novel.ui.vm.ViewModelFactory
import org.shirakawatyu.yamibo.novel.ui.widget.ObserveBottomBarLazyListScroll
import org.shirakawatyu.yamibo.novel.ui.widget.TopBar
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.ui.widget.favorite.FavoriteTopSearchField
import org.shirakawatyu.yamibo.novel.util.manga.MangaImagePipeline
import org.shirakawatyu.yamibo.novel.util.manga.MangaProber
import org.shirakawatyu.yamibo.novel.util.manga.MangaTitleCleaner


// 非搜索场景下，确认"暂无收藏"前的等待时间。
// 调大以覆盖冷启动时 DataStore/Flow 首次发射前的空窗，避免闪现"暂无收藏"。
private const val EMPTY_STATE_CONFIRM_DELAY_MS = 1500L
private const val FAVORITE_REFRESH_TOAST_KEY = "favorite_refresh"

/**
 * 收藏页面，展示用户的收藏列表，支持刷新和拖拽排序。
 *
 * @param favoriteVM 用于管理收藏数据的 ViewModel，默认通过 viewModel() 获取实例。
 * @param navController 导航控制器，用于跳转到其他页面。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FavoritePage(
    favoriteVM: FavoriteVM = viewModel(factory = ViewModelFactory(LocalContext.current.applicationContext)),
    navController: NavController
) {
    val uiState by favoriteVM.uiState.collectAsState()
    val favoriteList = uiState.favoriteList
    val categoryCounts = uiState.categoryCounts
    val isRefreshing = uiState.isRefreshing
    val isInManageMode = uiState.isInManageMode
    val selectedItemUrls = uiState.selectedItems
    val updateCheckNovels = uiState.updateCheckNovels
    val updateCheckMangas = uiState.updateCheckMangas
    val updateCheckOthers = uiState.updateCheckOthers
    val failedUpdateUrls = uiState.failedUpdateUrls
    val novelCheckMap = remember(updateCheckNovels) { updateCheckNovels.associateBy { it.url } }
    val mangaCheckMap = remember(updateCheckMangas) { updateCheckMangas.associateBy { it.url } }
    val otherCheckMap = remember(updateCheckOthers) { updateCheckOthers.associateBy { it.url } }
    var cacheInfoMap = uiState.cacheInfoMap
    var pendingBatchCheck by remember { mutableStateOf(false) }
    var isManualRefreshSession by remember { mutableStateOf(false) }
    var pendingNewFavoriteCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { favoriteVM.refreshCacheInfo() }
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing && pendingBatchCheck) {
            pendingBatchCheck = false
            // 各分类下下拉刷新只检查当前分类的收藏。
            favoriteVM.checkAllFavoritesForUpdates(favoriteVM.currentCategory)
        }
    }
    // 刷新提示统一走全局 YamiboToast 胶囊（与设置页检查版本更新同样式同位置）：
    // 链路进行中（列表同步 + 批量更新检查）用超长时长常驻「正在刷新…」，
    // 结束后结果文案顶替同一个胶囊短暂展示。
    val refreshChainActive = isRefreshing || pendingBatchCheck || uiState.isBatchChecking
    val refreshMessage = when {
        uiState.isBatchChecking && uiState.batchTotalCount > 0 ->
            "正在检查收藏 ${uiState.batchCheckedCount}/${uiState.batchTotalCount}"
        isRefreshing && uiState.refreshTotalCount > 0 ->
            "正在同步收藏 ${uiState.refreshLoadedCount}/${uiState.refreshTotalCount}"
        refreshChainActive -> "正在刷新收藏"
        else -> null
    }
    LaunchedEffect(refreshMessage) {
        if (refreshMessage != null) {
            YamiboToast.showPersistent(FAVORITE_REFRESH_TOAST_KEY, refreshMessage)
        } else {
            YamiboToast.dismiss(FAVORITE_REFRESH_TOAST_KEY)
        }
    }
    LaunchedEffect(uiState.batchRefreshResult) {
        uiState.batchRefreshResult?.let { result ->
            YamiboToast.dismiss(FAVORITE_REFRESH_TOAST_KEY)
            YamiboToast.show(message = result)
            favoriteVM.clearBatchRefreshResult()
            if (isManualRefreshSession) {
                delay(YamiboToast.LENGTH_SHORT)
                if (pendingNewFavoriteCount > 0) {
                    YamiboToast.show(message = "发现 " + pendingNewFavoriteCount + " 条新收藏")
                }
                pendingNewFavoriteCount = 0
                isManualRefreshSession = false
            }
        }
    }
    DisposableEffect(Unit) {
        favoriteVM.onFavoritePageVisibilityChanged(true)
        onDispose {
            favoriteVM.onFavoritePageVisibilityChanged(false)
            YamiboToast.dismiss(FAVORITE_REFRESH_TOAST_KEY)
        }
    }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var itemActionTarget by remember { mutableStateOf<Favorite?>(null) }
    var singleDeleteTarget by remember { mutableStateOf<Favorite?>(null) }
    var mangaUpdateCheckTarget by remember { mutableStateOf<Favorite?>(null) }
    var showMangaConfigDialog by remember { mutableStateOf(false) }
    var mangaConfigPresetStrategy by remember { mutableStateOf(MangaUpdateCheckStrategy.TAG) }
    var mangaConfigPresetKeyword by remember { mutableStateOf("") }
    var mangaConfigPresetBookName by remember { mutableStateOf("") }
    var mangaConfigTagAvailable by remember { mutableStateOf(false) }
    val openMangaConfig: (Favorite) -> Unit = { fav ->
        mangaUpdateCheckTarget = fav
        favoriteVM.getDirectoryList { dirs ->
            val t = Regex("tid=(\\d+)").find(fav.url)?.groupValues?.get(1)
            val existing = mangaCheckMap[fav.url]
            val matchedDir = if (existing != null) {
                dirs.find { it.cleanBookName == existing.cleanBookName }
                    ?: dirs.find { dir -> dir.chapters.any { it.tid == t } }
            } else {
                dirs.find { dir -> dir.chapters.any { it.tid == t } }
            }

            val tagAvailable =
                matchedDir?.strategy == org.shirakawatyu.yamibo.novel.bean.DirectoryStrategy.TAG
            mangaConfigTagAvailable = tagAvailable

            mangaConfigPresetStrategy = when {
                !tagAvailable -> MangaUpdateCheckStrategy.SEARCH
                existing != null -> existing.strategy
                else -> MangaUpdateCheckStrategy.TAG
            }
            mangaConfigPresetKeyword = existing?.searchKeyword ?: matchedDir?.searchKeyword ?: ""
            mangaConfigPresetBookName = existing?.cleanBookName ?: matchedDir?.cleanBookName ?: ""
            showMangaConfigDialog = true
        }
    }
    val context = LocalContext.current
    val bottomNavBarVM: BottomNavBarVM =
        viewModel(viewModelStoreOwner = context as ComponentActivity)
    var probingUrl by remember { mutableStateOf<String?>(null) }
    var probingJob by remember { mutableStateOf<Job?>(null) }
    BackHandler(enabled = probingUrl != null) {
        probingJob?.cancel()
        probingJob = null
        probingUrl = null
    }
    val hapticFeedback = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()
    ObserveBottomBarLazyListScroll(lazyListState, bottomNavBarVM)
    var previousFavoriteUrls by remember { mutableStateOf(favoriteList.map { it.url }.toSet()) }
    var keepTopAfterUnpin by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val openMangaFavorite: (Favorite) -> Unit =
        remember(context, navController, coroutineScope) {
            { favorite ->
                val targetUrl = favorite.lastMangaUrl
                    ?.takeIf { MangaTitleCleaner.extractTidFromUrl(it) != null }
                    ?: favorite.url
                val encodedTarget = java.net.URLEncoder.encode(targetUrl, "utf-8")
                val encodedOriginal = java.net.URLEncoder.encode(favorite.url, "utf-8")
                probingJob?.cancel()
                probingUrl = targetUrl
                probingJob = coroutineScope.launch {
                    val myJob = coroutineContext[Job]
                    var navigationHandled = false
                    val openFallback = {
                        if (!navigationHandled) {
                            navigationHandled = true
                            val tid = MangaTitleCleaner.extractTidFromUrl(targetUrl)
                            if (tid != null) {
                                navController.navigate("NativeThreadPage/$tid")
                            } else {
                                navController.navigate(
                                    "MangaWebPage/${android.net.Uri.encode(targetUrl)}/${android.net.Uri.encode(favorite.url)}" +
                                            "?fastForward=false&initialPage=${favorite.lastPage}"
                                )
                            }
                            if (probingJob === myJob) {
                                probingUrl = null
                                probingJob = null
                            }
                        }
                    }

                    try {
                        val probeCompleted = withTimeoutOrNull(12_000L) {
                            MangaProber().probeUrl(
                                context = context,
                                url = targetUrl,
                                forceRefresh = false,
                                onSuccess = probeSuccess@{ urls, title, html ->
                                    if (navigationHandled) return@probeSuccess
                                    val normalizedUrls = urls
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                        .distinct()
                                    if (normalizedUrls.isEmpty()) {
                                        openFallback()
                                        return@probeSuccess
                                    }

                                    navigationHandled = true
                                    val targetIndex = favorite.lastPage.coerceIn(
                                        0,
                                        normalizedUrls.lastIndex
                                    )

                                    MangaImagePipeline.handoffPrefetch(
                                        context = context.applicationContext,
                                        urls = normalizedUrls,
                                        clickedIndex = targetIndex
                                    )

                                    GlobalData.tempMangaUrls = normalizedUrls
                                    GlobalData.tempHtml = html
                                    GlobalData.tempTitle = title
                                    GlobalData.tempMangaIndex = targetIndex

                                    navController.navigate(
                                        "NativeMangaPage?url=$encodedTarget&originalUrl=$encodedOriginal"
                                    )
                                    if (probingJob === myJob) {
                                        probingUrl = null
                                        probingJob = null
                                    }
                                },
                                onFallback = openFallback
                            )
                            true
                        } == true
                        if (!probeCompleted) openFallback()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        openFallback()
                    } finally {
                        if (!navigationHandled && probingJob === myJob) {
                            probingUrl = null
                            probingJob = null
                        }
                    }
                }
            }
        }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                favoriteVM.lastPauseTime = System.currentTimeMillis()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                val isQuickReturn = favoriteVM.lastPauseTime != 0L &&
                        (System.currentTimeMillis() - favoriteVM.lastPauseTime < 2400L)

                coroutineScope.launch {
                    delay(350)

                    if (!isQuickReturn) {
                        when (favoriteVM.getEffectiveResumeStrategy()) {
                            FavoriteVM.RefreshStrategy.SKIP -> {
                            }

                            FavoriteVM.RefreshStrategy.SMART -> {
                                favoriteVM.refreshList(showLoading = false, isSmartSync = true)
                            }

                            FavoriteVM.RefreshStrategy.FULL -> {
                                favoriteVM.refreshList(showLoading = false, isSmartSync = false)
                            }
                        }
                    }

                    favoriteVM.nextResumeStrategy = FavoriteVM.RefreshStrategy.FULL

                    if (!isQuickReturn) {
                        favoriteVM.getCacheInfo { info -> cacheInfoMap = info }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }


    var previousCategory by remember { mutableIntStateOf(favoriteVM.currentCategory) }
    var previousManageMode by remember { mutableStateOf(uiState.isInManageMode) }


    LaunchedEffect(
        favoriteList,
        favoriteVM.currentCategory,
        uiState.isInManageMode,
        refreshChainActive,
        isManualRefreshSession
    ) {
        if (keepTopAfterUnpin) {
            lazyListState.scrollToItem(0)
            keepTopAfterUnpin = false
        }

        val isSameCategory = favoriteVM.currentCategory == previousCategory
        val isSameManageMode = uiState.isInManageMode == previousManageMode
        if (isSameCategory && isSameManageMode && isManualRefreshSession && refreshChainActive) {
            // 新拉取的收藏最初通常还是 type=0（等待后台识别），此时就要计入提示；
            // 若只统计 1/2，等类型识别完成时 URL 已进入 previousFavoriteUrls，会永久漏报。
            val addedVisibleFavorites = favoriteList.count { favorite ->
                favorite.url !in previousFavoriteUrls && favorite.type in 0..3
            }
            if (addedVisibleFavorites > 0) {
                pendingNewFavoriteCount += addedVisibleFavorites
            }
        }

        previousFavoriteUrls = favoriteList.map { it.url }.toSet()
        previousCategory = favoriteVM.currentCategory
        previousManageMode = uiState.isInManageMode
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchBarExpanded by rememberSaveable { mutableStateOf(false) }
    val isSearching = searchQuery.isNotBlank()

    LaunchedEffect(bottomNavBarVM, lazyListState) {
        bottomNavBarVM.categoryHomeEvent.collect { index ->
            if (index == 1) {
                searchQuery = ""
                isSearchBarExpanded = false
                lazyListState.animateScrollToItem(0)
            }
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.refreshEvent.collect { index ->
            if (index == 1) {
                isManualRefreshSession = true
                pendingNewFavoriteCount = 0
                favoriteVM.refreshList(showLoading = true, isSmartSync = false)
                pendingBatchCheck = true
            }
        }
    }
    LaunchedEffect(bottomNavBarVM, lazyListState) {
        bottomNavBarVM.goHomeEvent.collect { route ->
            if (route == "FavoritePage") {
                searchQuery = ""
                isSearchBarExpanded = false
                lazyListState.animateScrollToItem(0)
            }
        }
    }

    BackHandler(enabled = isSearchBarExpanded && probingUrl == null) {
        searchQuery = ""
        isSearchBarExpanded = false
    }

    // 分类数据
    val categoryOptions = listOf(
        Triple(-1, "全部", Color.Transparent),
        Triple(1, "小说", favoriteTypeStripeColor(1)),
        Triple(2, "漫画", favoriteTypeStripeColor(2)),
        Triple(3, "其他", favoriteTypeStripeColor(3))
    )

    var currentCategoryId by rememberSaveable { mutableIntStateOf(favoriteVM.currentCategory) }
    val currentCat = categoryOptions.find { it.first == currentCategoryId } ?: categoryOptions[0]

    val searchTerms = remember(searchQuery) {
        searchQuery
            .trim()
            .split("\\s+".toRegex())
            .filter { it.isNotBlank() }
    }

    val searchedFavoriteList = remember(favoriteList, searchTerms) {
        if (searchTerms.isEmpty()) {
            favoriteList
        } else {
            favoriteList.filter { fav ->
                val cleanTitle = fav.title
                    .replace(Regex("^(?:【.*?】|\\[.*?\\]|\\s)+"), "")
                    .ifBlank { fav.title }

                // 只搜索收藏标题，避免数字、链接、作者 ID、章节名等隐藏/辅助字段造成误命中。
                searchTerms.all { term ->
                    fav.title.contains(term, ignoreCase = true) ||
                            cleanTitle.contains(term, ignoreCase = true)
                }
            }
        }
    }

    // Use the currently displayed rows, including each row's latest hidden state.
    // A search/category change must never leave unseen or removed items selected for batch actions.
    val selectedFavorites = selectedFavoriteItems(searchedFavoriteList, selectedItemUrls)
    val selectedItems = selectedFavorites.map { it.url }.toSet()
    val hiddenSelectedCount = selectedFavorites.count { it.isHidden }
    LaunchedEffect(isInManageMode, selectedItemUrls, selectedItems) {
        if (isInManageMode && selectedItemUrls != selectedItems) {
            favoriteVM.setSelectedItems(selectedItems)
        }
    }

    var shouldShowEmptyState by remember { mutableStateOf(false) }

    LaunchedEffect(
        searchedFavoriteList.isEmpty(),
        isRefreshing,
        isSearching,
        favoriteList.size,
        currentCategoryId
    ) {
        shouldShowEmptyState = false
        if (searchedFavoriteList.isNotEmpty() || isRefreshing) return@LaunchedEffect

        if (isSearching) {
            // 搜索结果为空应该及时反馈；非搜索的“暂无收藏”则延迟确认，
            // 避免进入页面时 DataStore / Flow 初始空列表造成一瞬间闪屏。
            shouldShowEmptyState = true
        } else {
            delay(EMPTY_STATE_CONFIRM_DELAY_MS)
            shouldShowEmptyState = true
        }
    }

    var lastFilterKey by rememberSaveable { mutableStateOf("$currentCategoryId|$searchQuery") }
    LaunchedEffect(searchQuery, currentCategoryId) {
        val currentKey = "$currentCategoryId|$searchQuery"
        if (currentKey == lastFilterKey) return@LaunchedEffect
        lastFilterKey = currentKey
        if (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0) {
            lazyListState.scrollToItem(0)
        }
    }

    val navBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var lockedNavHeightValue by rememberSaveable { mutableFloatStateOf(0f) }
    if (navBarsPadding.value > lockedNavHeightValue) lockedNavHeightValue = navBarsPadding.value
    val lockedNavHeight = lockedNavHeightValue.dp

    val statusBarsPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var lockedStatusHeightValue by rememberSaveable { mutableFloatStateOf(0f) }
    if (statusBarsPadding.value > lockedStatusHeightValue) lockedStatusHeightValue =
        statusBarsPadding.value
    val lockedStatusHeight = lockedStatusHeightValue.dp
    val componentColors = yamiboComponentColors()
    val topBarContentColor = componentColors.topBarContent
    LaunchedEffect(Unit) {
        favoriteVM.refreshCacheInfo()
    }

    fun favoriteTypeDescriptionLines(favorite: Favorite): List<String> {
        val sourceName = when (favorite.sourceFid) {
            "30" -> "中文百合漫画区"
            "37" -> "百合漫画图源区"
            "49" -> "文學區"
            "55" -> "轻小说/译文区"
            "60" -> "TXT小说区"
            null, "", FavoriteTypeResolver.MANUAL_SOURCE_FID,
            FavoriteTypeResolver.DETECTED_OTHER_SOURCE_FID -> null
            else -> "fid=${favorite.sourceFid}"
        }
        return when (favorite.type) {
            0 -> listOf("类型：未识别，可手动选择小说、漫画或其他")
            1 -> if (sourceName == null) listOf("类型：小说（手动设置）") else listOf("类型：小说", "分区：$sourceName")
            2 -> if (sourceName == null) listOf("类型：漫画（手动设置）") else listOf("类型：漫画", "分区：$sourceName")
            3 -> listOf("类型：其他")
            else -> listOf("类型：未知")
        }
    }
    @Composable
    fun MoreOptionsButton() {
        val enabled = favoriteList.isNotEmpty()
        val hasFailedUpdates = failedUpdateUrls.isNotEmpty()
        var menuExpanded by remember { mutableStateOf(false) }
        Box {
            IconButton(
                onClick = {
                    if (hasFailedUpdates) menuExpanded = true
                    else if (enabled) favoriteVM.toggleManageMode()
                },
                enabled = enabled || hasFailedUpdates,
                modifier = Modifier
                    .size(44.dp)
                    .padding(end = 4.dp)
            ) {
                Icon(
                    imageVector = if (hasFailedUpdates) Icons.Default.Menu else Icons.Default.Checklist,
                    contentDescription = if (hasFailedUpdates) "收藏操作" else "管理收藏",
                    modifier = Modifier.size(if (hasFailedUpdates) 24.dp else 23.dp),
                    tint = if (enabled || hasFailedUpdates) topBarContentColor
                    else topBarContentColor.copy(alpha = 0.38f)
                )
            }
            YamiboDropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                YamiboDropdownItem(
                    text = { Text("管理收藏") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    enabled = enabled,
                    onClick = {
                        menuExpanded = false
                        favoriteVM.toggleManageMode()
                    }
                )
                if (hasFailedUpdates) {
                    YamiboDropdownItem(
                        text = { Text("重试失败项 (${failedUpdateUrls.size})") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            favoriteVM.retryFailedUpdateChecks()
                        }
                    )
                }
            }
        }
    }
    // 管理模式「完成」用 ✔ 图标，与旁边的放大镜图标风格统一。
    @Composable
    fun ManageCloseButton() {
        IconButton(
            onClick = { favoriteVM.toggleManageMode() },
            modifier = Modifier
                .size(44.dp)
                .padding(end = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = localizedUiText("退出管理"),
                modifier = Modifier.size(24.dp),
                tint = topBarContentColor
            )
        }
    }

    // 底栏隐藏时不再保留 50dp 底部占位，避免内容底部留一段空白色块。
    val bottomPadding = if (bottomNavBarVM.bottomBarScrollSuppressed) lockedNavHeight else lockedNavHeight + 50.dp
    Column(
        modifier = Modifier
            .padding(bottom = bottomPadding)
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (lockedStatusHeight > 0.dp) lockedStatusHeight else 28.dp)
                .background(componentColors.topBarContainer)
        )
        TopBar(title = "") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSearchBarExpanded) {
                    IconButton(onClick = {
                        searchQuery = ""
                        isSearchBarExpanded = false
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "退出搜索",
                            tint = topBarContentColor
                        )
                    }
                    FavoriteTopSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        resultCount = searchedFavoriteList.size.takeIf { isSearching },
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp, end = if (isInManageMode) 6.dp else 2.dp)
                    )
                    if (isInManageMode) {
                        ManageCloseButton()
                    } else {
                        MoreOptionsButton()
                    }
                } else {
                    // 左半部：标题或分类切换
                    if (isInManageMode) {
                        Text(
                            text = "管理收藏 (${selectedItems.size})",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            color = topBarContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .weight(1f)
                        )
                    } else {
                        var categoryMenuExpanded by remember { mutableStateOf(false) }
                        val arrowRotation by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = if (categoryMenuExpanded) 0f else -90f,
                            animationSpec = tween(
                                durationMillis = 250,
                                easing = FastOutSlowInEasing
                            ),
                            label = "arrow_rotation_animation"
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .height(40.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { categoryMenuExpanded = true }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = currentCat.second +
                                        " (" + (categoryCounts[currentCat.first] ?: 0) + ")",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = topBarContentColor
                                )
                                Icon(
                                    painterResource(R.drawable.ic_arrow_down),
                                    contentDescription = if (categoryMenuExpanded) "收起分类" else "展开分类",
                                    tint = topBarContentColor,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .graphicsLayer {
                                            transformOrigin = TransformOrigin(
                                                pivotFractionX = 0.5f,
                                                pivotFractionY = 0.5f
                                            )
                                            rotationZ = arrowRotation
                                        }
                                )
                            }

                            // 下拉菜单
                            YamiboDropdownMenu(
                                expanded = categoryMenuExpanded,
                                onDismissRequest = { categoryMenuExpanded = false },
                                offset = DpOffset(x = 0.dp, y = 16.dp)
                            ) {
                                categoryOptions.forEach { (typeId, name, color) ->
                                    YamiboDropdownItem(
                                        contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = name,
                                                    fontSize = 15.sp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = (categoryCounts[typeId] ?: 0).toString(),
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            currentCategoryId = typeId
                                            favoriteVM.setCategory(typeId)
                                            categoryMenuExpanded = false
                                        },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier.size(20.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (typeId == -1) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.List,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .background(
                                                                color,
                                                                androidx.compose.foundation.shape.CircleShape
                                                            )
                                                    )
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // 右半部：操作菜单区域
                    if (isInManageMode) {
                        IconButton(
                            onClick = { isSearchBarExpanded = true },
                            modifier = Modifier
                                .size(44.dp)
                                .padding(end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜索收藏",
                                modifier = Modifier.size(24.dp),
                                tint = if (isSearching) MaterialTheme.colorScheme.primary else topBarContentColor
                            )
                        }
                        ManageCloseButton()
                    } else {
                        IconButton(
                            onClick = { isSearchBarExpanded = true },
                            modifier = Modifier
                                .size(44.dp)
                                .padding(end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜索收藏",
                                modifier = Modifier.size(24.dp),
                                tint = if (isSearching) MaterialTheme.colorScheme.primary else topBarContentColor
                            )
                        }
                        MoreOptionsButton()
                    }

                }
            }
        }

        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isManualRefreshSession = true
                pendingNewFavoriteCount = 0
                favoriteVM.refreshList(showLoading = true, isSmartSync = false)
                pendingBatchCheck = true
            },
            state = pullState,
            modifier = Modifier.weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = MaterialTheme.colorScheme.surface,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {

            // 收藏列表
            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(
                    start = AccountListCardSpacing.Edge,
                    end = AccountListCardSpacing.Edge,
                    top = AccountListCardSpacing.Gap,
                    bottom = 40.dp
                ),
                verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    items = searchedFavoriteList,
                    key = { _, item -> item.url }
                ) { index, item ->
                    val currentOnClick = remember(item, isInManageMode, openMangaFavorite) {
                        {
                            if (isInManageMode) {
                                favoriteVM.toggleItemSelection(item.url)
                            } else {
                                val encodedUrl = java.net.URLEncoder.encode(item.url, "utf-8")
                                val openByType: (Int) -> Unit = { type ->
                                    favoriteVM.updateStrategyBeforeNavigation(type)
                                    when (type) {
                                        1 -> {
                                            favoriteVM.clearNovelUpdateCheckFlag(item.url)
                                            navController.navigate("ReaderPage/$encodedUrl")
                                        }
                                        2 -> {
                                            favoriteVM.clearMangaUpdateCheckFlag(item.url)
                                            openMangaFavorite(item)
                                        }
                                        else -> coroutineScope.launch {
                                            if (!openNativeForumPost(navController, item.url)) {
                                                navController.navigate("OtherWebPage/" + android.net.Uri.encode(item.url))
                                            }
                                        }
                                    }
                                }
                                val knownType = favoriteVM.getReliableFavoriteType(item)

                                if (knownType != 0) {
                                    openByType(knownType)
                                } else {
                                    probingJob?.cancel()
                                    probingUrl = item.url
                                    probingJob = coroutineScope.launch {
                                        val myJob = coroutineContext[Job]
                                        val resolvedType = try {
                                            favoriteVM.resolveFavoriteTypeForOpen(item)
                                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                            throw cancelled
                                        } catch (_: Throwable) {
                                            3
                                        }
                                        if (probingJob === myJob) {
                                            probingUrl = null
                                            probingJob = null
                                        }
                                        openByType(resolvedType)
                                    }
                                }
                            }
                        }
                    }
                    val isSelected = selectedItems.contains(item.url)
                    val hasUpdate = novelCheckMap[item.url]?.hasUpdate == true ||
                            mangaCheckMap[item.url]?.hasUpdate == true ||
                            otherCheckMap[item.url]?.hasUpdate == true
                    val isOpeningFavorite = probingUrl?.let { activeUrl ->
                        activeUrl == item.url || activeUrl == item.lastMangaUrl
                    } == true
                    val isCheckingUpdate =
                        uiState.checkingUpdateUrls.contains(item.url) || isOpeningFavorite
                    val hasUpdateFailure = failedUpdateUrls.contains(item.url)
                    FavoriteItem(
                        item.title,
                        item.lastView,
                        item.lastPage,
                        item.lastChapter,
                        onClick = currentOnClick,
                        onLongClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                            itemActionTarget = item
                        },
                        modifier = Modifier.animateItem(),
                        containerColor = if (index % 2 == 0) componentColors.baseRow else componentColors.alternateRow,
                        isManageMode = isInManageMode,
                        isSelected = isSelected,
                        isHidden = item.isHidden,
                        type = item.type,
                        cacheInfo = cacheInfoMap[item.url],
                        mangaCachedPages = item.mangaCachedPages,
                        mangaCacheBytes = item.mangaCacheBytes,
                        hasUpdate = hasUpdate,
                        hasUpdateCheckFailure = hasUpdateFailure,
                        isCheckingUpdate = isCheckingUpdate,
                        isPinned = item.pinAnchorUrl != null,
                        onRefreshUpdate = if (hasUpdate || hasUpdateFailure) {
                            {
                                favoriteVM.checkUpdateAfterTypeProbe(item)
                            }
                        } else null
                    )
                }
            }

            if (shouldShowEmptyState) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSearching) Icons.Default.Search else Icons.Default.Favorite,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isSearching) "没有匹配的收藏" else "暂无收藏",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            // 悬浮删除操作栏
            androidx.compose.animation.AnimatedVisibility(
                visible = isInManageMode,
                enter = androidx.compose.animation.slideInVertically(
                    initialOffsetY = { it + 100 },
                    animationSpec = tween(300, easing = FastOutSlowInEasing)
                ),
                exit = androidx.compose.animation.slideOutVertically(
                    targetOffsetY = { it + 100 },
                    animationSpec = tween(250, easing = FastOutSlowInEasing)
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp)
            ) {
                val allSelected = searchedFavoriteList.isNotEmpty() &&
                    selectedItems.size >= searchedFavoriteList.size &&
                    searchedFavoriteList.all { selectedItems.contains(it.url) }
                FavoriteManagementCapsule(
                    selectedCount = selectedItems.size,
                    supportsSelectAll = searchedFavoriteList.isNotEmpty(),
                    allSelected = allSelected,
                    hiddenSelectedCount = hiddenSelectedCount,
                    onToggleAll = {
                        favoriteVM.setSelectedItems(
                            if (allSelected) emptySet()
                            else searchedFavoriteList.map { it.url }.toSet()
                        )
                    },
                    onHide = {
                        favoriteVM.setSelectedItems(selectedItems)
                        favoriteVM.hideSelectedItems()
                    },
                    onShow = {
                        favoriteVM.setSelectedItems(selectedItems)
                        favoriteVM.unhideSelectedItems()
                    },
                    onDelete = {
                        favoriteVM.setSelectedItems(selectedItems)
                        showDeleteConfirmDialog = true
                    }
                )
            }

        }

        if (itemActionTarget != null) {
            val target = itemActionTarget!!
            val typeDescriptionLines = favoriteTypeDescriptionLines(target)
            Dialog(
                onDismissRequest = { itemActionTarget = null },
            ) {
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
                        Text(
                            target.title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        typeDescriptionLines.forEach { line ->
                            Text(
                                line,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 0.dp)
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                        // 同一个图钉按钮根据状态切换「置顶」和「取消置顶」。
                        val isPinned = target.pinAnchorUrl != null
                        val pinSuccessMessage = localizedUiText(if (isPinned) "已取消置顶" else "已置顶")
                        val pinFailureMessage = localizedUiText(if (isPinned) "取消置顶失败" else "置顶失败")
                        TextButton(
                            onClick = {
                                itemActionTarget = null
                                if (isPinned) keepTopAfterUnpin = true
                                favoriteVM.setFavoritePinned(target.url, pin = !isPinned) { success ->
                                    if (!success) keepTopAfterUnpin = false
                                    YamiboToast.show(message = if (success) pinSuccessMessage else pinFailureMessage)
                                    if (success && !isPinned) {
                                        coroutineScope.launch {
                                            delay(120)
                                            if (favoriteList.isNotEmpty()) lazyListState.animateScrollToItem(0)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(21.dp)
                                        .rotate(35f)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(localizedUiText(if (isPinned) "取消置顶" else "置顶"))
                            }
                        }
                        if (target.type == 0) {
                            Text(
                                "选择类型",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            TextButton(
                                onClick = {
                                    favoriteVM.setFavoriteTypeManually(target, 1) { message ->
                                        YamiboToast.show(context = context, message = message)
                                    }
                                    itemActionTarget = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Checklist,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text("设为小说")
                                }
                            }
                            TextButton(
                                onClick = {
                                    favoriteVM.setFavoriteTypeManually(target, 2) { message ->
                                        YamiboToast.show(context = context, message = message)
                                    }
                                    itemActionTarget = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Checklist,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text("设为漫画")
                                }
                            }
                            TextButton(
                                onClick = {
                                    favoriteVM.setFavoriteTypeManually(target, 3) { message ->
                                        YamiboToast.show(context = context, message = message)
                                    }
                                    itemActionTarget = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.List,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text("设为其他（过滤）")
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        TextButton(
                            onClick = {
                                when (target.type) {
                                    0 -> favoriteVM.checkUpdateAfterTypeProbe(target)
                                    1 -> favoriteVM.checkNovelUpdate(target)
                                    2 -> {
                                        if (mangaCheckMap[target.url] != null) {
                                            favoriteVM.checkMangaUpdate(target)
                                        } else {
                                            openMangaConfig(target)
                                        }
                                    }
                                    3 -> favoriteVM.checkOtherUpdate(target)
                                }
                                itemActionTarget = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("检查更新")
                            }
                        }
                        TextButton(
                            onClick = {
                                itemActionTarget = null
                                favoriteVM.clearFavoriteCache(target) { message ->
                                    YamiboToast.show(context = context, message = message)
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_cache),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("清理缓存")
                            }
                        }
                        TextButton(
                            onClick = {
                                itemActionTarget = null
                                singleDeleteTarget = target
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = yamiboDangerColor()
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text("删除")
                            }
                        }
                    }
                }
            }
        }
        if (singleDeleteTarget != null) {
            val target = singleDeleteTarget!!
            AlertDialog(
                onDismissRequest = { singleDeleteTarget = null },
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.primary,
                textContentColor = MaterialTheme.colorScheme.onSurface,
                title = { Text("删除收藏", fontSize = 18.sp) },
                text = {
                    Text(
                        "确定删除“${target.title}”吗？",
                        fontSize = 15.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                confirmButton = {
                    YamiboDialogTextButton(
                        onClick = {
                            singleDeleteTarget = null
                            favoriteVM.deleteFavorite(target) { message ->
                                YamiboToast.show(context = context, message = message)
                            }
                        }
                    ) {
                        Text(
                            "确认",
                            color = yamiboDangerColor(),
                            fontSize = 15.sp
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { singleDeleteTarget = null }) {
                        Text("取消", fontSize = 15.sp)
                    }
                }
            )
        }
        // 多选删除确认对话框
        if (showDeleteConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.primary,
                textContentColor = MaterialTheme.colorScheme.onSurface,
                title = {
                    Text(
                        "删除收藏",
                        fontSize = 18.sp
                    )
                },
                text = {
                    Text(
                        "确定要删除这 ${selectedItems.size} 项收藏吗？",
                        fontSize = 15.sp
                    )
                },
                confirmButton = {
                    YamiboDialogTextButton(
                        enabled = selectedItems.isNotEmpty(),
                        onClick = {
                            showDeleteConfirmDialog = false
                            favoriteVM.setSelectedItems(selectedItems)
                            favoriteVM.deleteSelectedFavorites { msg ->
                                YamiboToast.show(context = context, message = msg)
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = yamiboDangerColor())
                    ) {
                        Text("确认", fontSize = 15.sp)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirmDialog = false }) {
                        Text("取消", fontSize = 15.sp)
                    }
                }
            )
        }
        // 漫画手动更新检查配置对话框
        if (showMangaConfigDialog && mangaUpdateCheckTarget != null) {
            val fav = mangaUpdateCheckTarget!!
            val initStrategy = mangaConfigPresetStrategy
            val initKeyword = mangaConfigPresetKeyword
            val initBookName = mangaConfigPresetBookName
            var selectedStrategy by remember(fav.url, initStrategy) { mutableStateOf(initStrategy) }
            var bookName by remember(fav.url, initBookName) { mutableStateOf(initBookName) }
            var keyword1 by remember(fav.url, initKeyword) { mutableStateOf(initKeyword) }
            var keyword2 by remember(fav.url) { mutableStateOf("") }
            var showKeyword2 by remember(fav.url) { mutableStateOf(false) }
            var searchCooldownSec by remember { mutableIntStateOf(0) }

            LaunchedEffect(selectedStrategy, showMangaConfigDialog) {
                while (selectedStrategy == MangaUpdateCheckStrategy.SEARCH && showMangaConfigDialog) {
                    val remaining = favoriteVM.getSearchCooldownRemainingMs()
                    searchCooldownSec = if (remaining > 0) ((remaining + 999) / 1000).toInt() else 0
                    if (searchCooldownSec == 0) break
                    delay(1000)
                }
                searchCooldownSec = 0
            }

            val searchOnCooldown = selectedStrategy == MangaUpdateCheckStrategy.SEARCH && searchCooldownSec > 0

            AlertDialog(
                onDismissRequest = { showMangaConfigDialog = false; mangaUpdateCheckTarget = null },
                containerColor = MaterialTheme.colorScheme.surface,
                titleContentColor = MaterialTheme.colorScheme.primary,
                textContentColor = MaterialTheme.colorScheme.onSurface,
                title = { Text("更新检查") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        val tagAvailable = mangaConfigTagAvailable

                        if (tagAvailable) {
                            Text("更新策略", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = selectedStrategy == MangaUpdateCheckStrategy.TAG,
                                    onClick = { selectedStrategy = MangaUpdateCheckStrategy.TAG }
                                )
                                Text("标签页拉取", modifier = Modifier.clickable { selectedStrategy = MangaUpdateCheckStrategy.TAG })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = selectedStrategy == MangaUpdateCheckStrategy.SEARCH,
                                    onClick = { selectedStrategy = MangaUpdateCheckStrategy.SEARCH }
                                )
                                Text("全局搜索", modifier = Modifier.clickable { selectedStrategy = MangaUpdateCheckStrategy.SEARCH })
                            }
                        } else {
                            Text(
                                "此漫画无标签，将使用「搜索」方式检查更新",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }

                        if (selectedStrategy == MangaUpdateCheckStrategy.SEARCH) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                YamiboLabeledFormField(
                                    value = keyword1,
                                    onValueChange = { keyword1 = it },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    label = "关键词 1"
                                )
                                if (showKeyword2) {
                                    YamiboLabeledFormField(
                                        value = keyword2,
                                        onValueChange = { keyword2 = it },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        label = "关键词 2"
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .padding(bottom = 4.dp)
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { showKeyword2 = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("+", fontSize = 18.sp, fontWeight = FontWeight.Light)
                                    }
                                }
                            }
                            YamiboLabeledFormField(
                                value = bookName,
                                onValueChange = { bookName = it },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                label = "漫画名称"
                            )
                        }

                        if (searchOnCooldown) {
                            Text(
                                "搜索冷却中，请等待 $searchCooldownSec 秒",
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                confirmButton = {
                    YamiboDialogTextButton(
                        onClick = {
                            showMangaConfigDialog = false
                            mangaUpdateCheckTarget?.let { target ->
                                val isSearch = selectedStrategy == MangaUpdateCheckStrategy.SEARCH
                                val combinedKeyword = if (isSearch) {
                                    listOf(keyword1.trim(), keyword2.trim())
                                        .filter { it.isNotEmpty() }
                                        .joinToString(" ")
                                } else ""
                                favoriteVM.checkMangaUpdate(
                                    target,
                                    overrideStrategy = selectedStrategy,
                                    overrideSearchKeyword = combinedKeyword.ifBlank { null },
                                    overrideCleanBookName = if (isSearch) bookName.ifBlank { null } else null
                                )
                            }
                            mangaUpdateCheckTarget = null
                        },
                        enabled = !searchOnCooldown
                    ) { Text(if (searchOnCooldown) "冷却中..." else "开始查询") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        showMangaConfigDialog = false; mangaUpdateCheckTarget = null
                    }) { Text("取消") }
                }
            )
        }
    }
}

internal fun selectedFavoriteItems(displayedFavorites: List<Favorite>, selectedUrls: Set<String>): List<Favorite> =
    displayedFavorites.filter { it.url in selectedUrls }.distinctBy { it.url }

@Composable
internal fun FavoriteManagementCapsule(
    selectedCount: Int,
    supportsSelectAll: Boolean,
    allSelected: Boolean,
    hiddenSelectedCount: Int,
    onToggleAll: () -> Unit,
    onHide: () -> Unit,
    onShow: () -> Unit,
    onDelete: () -> Unit
) {
    val selected = selectedCount > 0
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    YamiboManagementCapsule {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FavoriteManageAction(
                label = if (allSelected) "取消" else "全选",
                tint = neutral, enabled = supportsSelectAll, onClick = onToggleAll
            ) { color ->
                Icon(Icons.Default.SelectAll, null, modifier = Modifier.size(20.dp), tint = color)
            }
            FavoriteManageAction("隐藏", neutral, selected && hiddenSelectedCount < selectedCount, onHide) { color ->
                Icon(painterResource(R.drawable.ic_visibility_off), null, modifier = Modifier.size(20.dp), tint = color)
            }
            FavoriteManageAction("显示", neutral, selected && hiddenSelectedCount > 0, onShow) { color ->
                Icon(painterResource(R.drawable.ic_visibility), null, modifier = Modifier.size(20.dp), tint = color)
            }
            FavoriteManageAction("删除", yamiboDangerColor(), selected, onDelete) { color ->
                Icon(Icons.Default.Delete, null, modifier = Modifier.size(20.dp), tint = color)
            }
        }
    }
}

@Composable
private fun FavoriteManageAction(
    label: String,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    val contentColor = tint.copy(alpha = if (enabled) 1f else 0.38f)
    Row(
        modifier = Modifier.clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon(contentColor)
        Spacer(Modifier.width(4.dp))
        Text(
            text = localizedUiText(label),
            modifier = Modifier.yamiboCapsuleLabelAlignment(),
            color = contentColor,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}
