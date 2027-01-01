package org.shirakawatyu.yamibo.novel.ui.vm

import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.parser.ProfileApiParser
import org.shirakawatyu.yamibo.novel.ui.state.BottomNavBarState
import org.shirakawatyu.yamibo.novel.util.YamiboSession

// Check on foreground entry, root navigation and message-center transitions.
internal fun shouldCheckMessageBadge(previous: String?, current: String): Boolean {
    if (current.startsWith("NativePrivateMessagePage/")) return false
    return previous == null || current == "NativeMessageCenterPage" ||
        previous.startsWith("NativePrivateMessagePage/") ||
        previous == "NativeMessageCenterPage" ||
        (previous != current && current in setOf("MangaHomePage", "FavoritePage", "BBSPage", "MinePage"))
}

internal const val MESSAGE_BADGE_POLL_MS = 300_000L
internal const val MESSAGE_BADGE_TICK_MS = 30_000L

internal fun isMessageBadgeRefreshDue(sameAccount: Boolean, lastAttempt: Long, now: Long, force: Boolean): Boolean =
    force || !sameAccount || now - lastAttempt >= MESSAGE_BADGE_POLL_MS * 1_000_000L

internal fun shouldForceMessageBadge(previous: String?, current: String): Boolean =
    previous == null || current == "NativeMessageCenterPage" ||
        previous == "NativeMessageCenterPage" ||
        previous.startsWith("NativePrivateMessagePage/")

internal fun shouldPollMessageBadge(route: String?): Boolean =
    route != null && !route.startsWith("NativePrivateMessagePage/")

class BottomNavBarVM : ViewModel() {
    private val _uiState = MutableStateFlow(BottomNavBarState())
    val uiState = _uiState.asStateFlow()
    private val pageList = listOf("MangaHomePage", "FavoritePage", "BBSPage", "MinePage")
    var isBbsAtRoot by mutableStateOf(true)
    var isMineAtRoot by mutableStateOf(true)

    private val profileApi by lazy { YamiboRetrofit.getInstance().create(ProfileApi::class.java) }
    private val badgeRefreshMutex = Mutex()
    private var lastBadgeAccount: Pair<String, Long>? = null
    private var lastBadgeAttemptAt = 0L
    val hasNewMessage: Boolean
        get() = GlobalData.hasNewMessage

    suspend fun refreshMessageBadge(force: Boolean = true) = badgeRefreshMutex.withLock {
        val uid = GlobalData.currentUid
        val generation = GlobalData.sessionGeneration
        if (uid.isBlank() || uid == "0" || !YamiboSession.hasAuthenticationCookie(GlobalData.currentCookie)) {
            lastBadgeAccount = null
            GlobalData.updateMessageBadge(uid, MessageUnreadStatus(false, false), generation)
            return@withLock
        }
        val account = uid to generation
        val requestedAt = System.nanoTime()
        if (!isMessageBadgeRefreshDue(lastBadgeAccount == account, lastBadgeAttemptAt, requestedAt, force))
            return@withLock
        lastBadgeAccount = account
        lastBadgeAttemptAt = requestedAt

        val unread = withContext(Dispatchers.IO) {
            val api = try {
                profileApi.getUserProfile("no-cache, no-store").use {
                    ProfileApiParser.parseMessageUnreadStatus(it.string(), uid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            // The non-mutating member profile may expose unread markers omitted by
            // the mobile API. Never open the notice list just to check for unread.
            if (api?.privateMessage == true && api.notice == true) api
            else {
                val html = try {
                    profileApi.getUserProfileHtml().use {
                        ProfileApiParser.parseProfileHtml(it.string())
                    }.takeIf { it.uid == uid }?.unreadStatus
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                (api ?: MessageUnreadStatus()).withProfileEvidence(html)
            }
        }
        GlobalData.updateMessageBadge(uid, unread, generation, requestedAt)
    }

    /**
     * 底栏可见性 = 路由许可（由 [org.shirakawatyu.yamibo.novel.ui.state.BottomBarPolicy]
     * 在路由变化时统一设置）&& 无瞬时抑制（页面内全屏、输入法弹出等场景，
     * 由页面通过 [setBottomBarSuppressed] 声明，页面离开时必须清除）。
     * 页面不要再直接改这个结果，避免和集中式策略互相覆盖。
     */
    var routeAllowsBottomBar by mutableStateOf(true)
        private set
    var bottomBarSuppressed by mutableStateOf(false)
        private set
    var bottomBarScrollSuppressed by mutableStateOf(false)
        private set

    /**
     * 必须用 derivedStateOf 包装，否则 Composable 读取时不会订阅
     * [bottomBarScrollSuppressed] / [bottomBarSuppressed] 的状态变化，
     * 滚动收起底栏就永远不会触发重组。
     */
    val showBottomNavBar by derivedStateOf {
        routeAllowsBottomBar && !bottomBarSuppressed && !bottomBarScrollSuppressed
    }

    private val _goHomeEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val goHomeEvent = _goHomeEvent.asSharedFlow()
    private val _categoryHomeEvent = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val categoryHomeEvent = _categoryHomeEvent.asSharedFlow()
    private val _refreshEvent = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val refreshEvent = _refreshEvent.asSharedFlow()
    private val _scrollToTopEvent = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val scrollToTopEvent = _scrollToTopEvent.asSharedFlow()

    fun returnToHome(
        index: Int,
        currentRoute: String?,
        navController: NavController,
        notifyHome: Boolean = true
    ) {
        if (index < 0 || index >= pageList.size) {
            Log.e("BottomNavBarVM", "Invalid navigation index $index")
            return
        }
        val targetRoute = pageList[index]
        val routeChanged = currentRoute != targetRoute
        // 回到底栏对应的首页时恢复默认状态；普通分页回顶不经过这里，仍保持隐藏。
        updateBottomBarScrollSuppressed(false)
        if (routeChanged) {
            routeAllowsBottomBar = true
            val isTransientWebRoute =
                currentRoute?.startsWith("MangaWebPage") == true ||
                        currentRoute?.startsWith("ReaderWebPage") == true ||
                        currentRoute?.startsWith("OtherWebPage") == true
            val returnedToExistingDestination =
                navController.popBackStack(targetRoute, inclusive = false)

            if (!returnedToExistingDestination) {
                navController.navigate(targetRoute) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = !isTransientWebRoute
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        if (!notifyHome) return
        if (routeChanged) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(64L)
                _goHomeEvent.emit(targetRoute)
            }
        } else {
            _goHomeEvent.tryEmit(targetRoute)
        }
    }

    fun requestScrollToTop(index: Int) {
        if (index !in pageList.indices) return
        _scrollToTopEvent.tryEmit(index)
    }

    fun requestCategoryHome(
        index: Int,
        currentRoute: String?,
        navController: NavController
    ) {
        if (index !in pageList.indices) return
        returnToHome(index, currentRoute, navController, notifyHome = false)
        viewModelScope.launch {
            kotlinx.coroutines.delay(64L)
            _categoryHomeEvent.emit(index)
        }
    }

    fun requestRefresh(
        index: Int,
        currentRoute: String?,
        navController: NavController,
        isSelectedTab: Boolean
    ) {
        if (index !in pageList.indices) return
        if (isSelectedTab) {
            _refreshEvent.tryEmit(index)
            return
        }
        returnToHome(index, currentRoute, navController, notifyHome = false)
        viewModelScope.launch {
            kotlinx.coroutines.delay(64L)
            _refreshEvent.emit(index)
        }
    }

    /** 路由变化时由集中式策略（BottomBarPolicy）调用，页面不要直接调用。 */
    fun applyRouteBottomBarPolicy(allows: Boolean) {
        routeAllowsBottomBar = allows
        // 页面销毁时可能留下瞬时抑制状态（例如登录/网页页返回主页面），
        // 进入新的普通路由后必须清除，不能让底栏永久消失。
        if (allows) {
            bottomBarSuppressed = false
            bottomBarScrollSuppressed = false
        }
    }

    /**
     * 页面内瞬时抑制（全屏、输入法弹出等）。抑制只在该页面存活期间有效，
     * 页面 onDispose 时必须调用 updateBottomBarSuppressed(false) 清除。
     */
    fun updateBottomBarSuppressed(suppressed: Boolean) {
        bottomBarSuppressed = suppressed
    }

    /** 普通内容页随滚动方向临时隐藏/显示底栏。 */
    fun updateBottomBarScrollSuppressed(suppressed: Boolean) {
        bottomBarScrollSuppressed = suppressed
    }
}
