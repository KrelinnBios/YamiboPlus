package org.shirakawatyu.yamibo.novel.ui.page

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.shirakawatyu.yamibo.novel.R
import org.shirakawatyu.yamibo.novel.bean.forum.UserProfile
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.SupportProjectDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.theme.UnreadBadgeColor
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.state.MinePageState
import org.shirakawatyu.yamibo.novel.ui.vm.NativeMinePageVM
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.widget.ObserveBottomBarScrollState
import org.shirakawatyu.yamibo.novel.util.AutoSignManager
import org.shirakawatyu.yamibo.novel.util.TodaySignStatus
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil

internal const val NATIVE_MINE_LOGIN_RESULT_KEY = "native_mine_login_succeeded"
internal const val NATIVE_MINE_SIGN_RESULT_KEY = "native_mine_sign_returned"
internal const val NATIVE_MINE_MESSAGE_RESULT_KEY = "native_mine_message_returned"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeMinePage(
    navController: NavController,
    onOpenLogin: () -> Unit,
    bottomNavBarVM: BottomNavBarVM,
    bottomBarPadding: Dp,
    viewModel: NativeMinePageVM = viewModel(
        factory = NativeMinePageVM.Factory(LocalContext.current.applicationContext as Application)
    )
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val loginSucceeded by navController.currentBackStackEntry
        ?.savedStateHandle
        ?.getStateFlow(NATIVE_MINE_LOGIN_RESULT_KEY, false)
        ?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val signPageReturned by navController.currentBackStackEntry
        ?.savedStateHandle
        ?.getStateFlow(NATIVE_MINE_SIGN_RESULT_KEY, false)
        ?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val messagePageReturned by navController.currentBackStackEntry
        ?.savedStateHandle
        ?.getStateFlow(NATIVE_MINE_MESSAGE_RESULT_KEY, false)
        ?.collectAsState()
        ?: remember { mutableStateOf(false) }
    val componentColors = yamiboComponentColors()
    val headerColor = componentColors.topBarContainer
    val headerContent = componentColors.topBarContent
    val syncedTodaySignStatus by AutoSignManager.todaySignStatus.collectAsState()
    var todaySignStatus by rememberSaveable { mutableStateOf<TodaySignStatus?>(null) }
    val scrollState = rememberScrollState()
    ObserveBottomBarScrollState(scrollState, bottomNavBarVM)
    val lastSignStatusRefreshUid = rememberSaveable { mutableStateOf<String?>(null) }
    val lastSignStatusRefreshDate = rememberSaveable { mutableStateOf("") }
    var showSupportDialog by remember { mutableStateOf(false) }

    LaunchedEffect(syncedTodaySignStatus) {
        syncedTodaySignStatus?.takeIf {
            it.account == AutoSignManager.getCurrentAccountHash() && it.date == AutoSignManager.getServerTodayPublic()
        }?.let { todaySignStatus = it.status }
    }
    LaunchedEffect(loginSucceeded) {
        if (loginSucceeded) {
            navController.currentBackStackEntry
                ?.savedStateHandle
                ?.set(NATIVE_MINE_LOGIN_RESULT_KEY, false)
            viewModel.refreshProfile()
        }
    }
    LaunchedEffect(signPageReturned) {
        if (signPageReturned) {
            navController.currentBackStackEntry
                ?.savedStateHandle
                ?.set(NATIVE_MINE_SIGN_RESULT_KEY, false)
            todaySignStatus = AutoSignManager.getTodaySignStatus()
        }
    }
    LaunchedEffect(messagePageReturned) {
        if (messagePageReturned) {
            navController.currentBackStackEntry
                ?.savedStateHandle
                ?.set(NATIVE_MINE_MESSAGE_RESULT_KEY, false)
            viewModel.refreshProfile()
        }
    }

    LaunchedEffect(state.profile?.uid) {
        val uid = state.profile?.uid ?: run {
            todaySignStatus = null
            lastSignStatusRefreshUid.value = null
            lastSignStatusRefreshDate.value = ""
            return@LaunchedEffect
        }
        val today = AutoSignManager.getServerTodayPublic()
        // 同一天、同一个 UID 只读本地缓存，不再请求插件页，避免每次打开/切主题闪变。
        if (lastSignStatusRefreshUid.value == uid && lastSignStatusRefreshDate.value == today) {
            return@LaunchedEffect
        }
        todaySignStatus = null
        lastSignStatusRefreshUid.value = uid
        lastSignStatusRefreshDate.value = today
        todaySignStatus = AutoSignManager.getTodaySignStatus()
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, viewModel, bottomNavBarVM) {
        var previousProfile = state.profile
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // 首次加载和下拉刷新已有资料请求。只有恢复旧主页时才单独核对红点。
            val current = viewModel.uiState.value
            val today = AutoSignManager.getServerTodayPublic()
            if (current.profile != null && lastSignStatusRefreshDate.value != today) {
                todaySignStatus = null
                lastSignStatusRefreshUid.value = current.profile.uid
                lastSignStatusRefreshDate.value = today
                todaySignStatus = AutoSignManager.getTodaySignStatus()
            }
            if (current.profile != null && current.profile === previousProfile && !current.isLoading) {
                bottomNavBarVM.refreshMessageBadge()
            }
            viewModel.uiState.collect { previousProfile = it.profile }
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.scrollToTopEvent.collect { index ->
            if (index == 3) scrollState.animateScrollTo(0)
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.categoryHomeEvent.collect { index ->
            if (index == 3) scrollState.animateScrollTo(0)
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.refreshEvent.collect { index ->
            if (index == 3) {
                viewModel.refreshProfile()
                todaySignStatus = AutoSignManager.getTodaySignStatus(forceRefresh = true)
            }
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM.goHomeEvent.collect { route ->
            if (route == "MinePage") scrollState.animateScrollTo(0)
        }
    }
    val isBlockingContent =
        (state.isLoading && state.profile == null) ||
                (state.error != null && state.profile == null)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // TopBar
        Surface(color = headerColor, contentColor = headerContent) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
                    .height(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    color = headerContent,
                    fontSize = 18.sp,
                    text = LanguageModeUtil.uiText("主页"),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Content
        val pullState = rememberPullToRefreshState()
        val refreshingWithContent = state.isLoading && state.profile != null
        PullToRefreshBox(
            isRefreshing = refreshingWithContent,
            onRefresh = { viewModel.refreshProfile() },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        when {
                            isBlockingContent -> Modifier
                            // 没有滚动范围时仍需传递下拉刷新手势，但不拉伸整页。
                            scrollState.maxValue == 0 -> Modifier.verticalScroll(scrollState, overscrollEffect = null)
                            else -> Modifier.verticalScroll(scrollState)
                        }
                    )
                    .padding(bottom = bottomBarPadding)
            ) {
            when {
                state.isLoading && state.profile == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null && state.profile == null -> {
                    YamiboLoadError(
                        title = "个人中心无法打开",
                        onRetry = viewModel::refreshProfile
                    )
                }
                else -> {
                    // Profile header remains compact so the useful actions stay above the fold.
                    state.profile?.let { profile ->
                        UserProfileCard(
                            profile = profile,
                            showMessageBadge = bottomNavBarVM.hasNewMessage,
                            signStatus = todaySignStatus,
                            onOpenProfile = {
                                navController.navigate("NativeUserProfilePage/${Uri.encode(profile.uid)}")
                            },
                            onManualSign = {
                                navController.navigate("NativeSignPage")
                            },
                            onOpenSpaceSection = { section ->
                                when (section) {
                                    "friend" -> navController.navigate("NativeFriendPage")
                                    "doing" -> navController.navigate("NativeDoingPage")
                                    "blog" -> navController.navigate("NativeBlogPage")
                                    "thread" -> navController.navigate(
                                        "NativeUserThreadsPage?tab=thread"
                                    )
                                    "reply" -> navController.navigate(
                                        "NativeUserThreadsPage?tab=reply"
                                    )
                                    "album" -> if (profile.uid.isNotBlank()) {
                                        navController.navigate("NativeAlbums/${Uri.encode(profile.uid)}")
                                    } else {
                                        navController.navigate("NativeAlbums")
                                    }
                                    "wall" -> if (profile.uid.isNotBlank()) {
                                        navController.navigate("NativeWall/${Uri.encode(profile.uid)}")
                                    } else {
                                        navController.navigate("NativeWall")
                                    }
                                    else -> navController.navigate(
                                        "OtherWebPage/" + Uri.encode(
                                            org.shirakawatyu.yamibo.novel.util.reader.ReaderReturnBridge.forceMobileTemplate(
                                                ForumActionUrls.userSpace(profile.uid, section)
                                            )
                                        )
                                    )
                                }
                            },
                            onOpenCredits = {
                                navController.navigate("NativeCreditLogPage")
                            },
                            onOpenMessages = {
                                navController.navigate("NativeMessageCenterPage")
                            },
                            onOpenUserGroup = {
                                navController.navigate("NativeUserGroupPage")
                            }
                        )
                    } ?: if (state.isLoggedIn) {
                        LoggedInProfilePendingCard(onRetry = viewModel::refreshProfile)
                    } else {
                        NotLoggedInCard(onOpenLogin)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    MenuItem(
                        iconRes = R.drawable.ic_mine_history,
                        title = "历史记录",
                        subtitle = "查看阅读记录与最近浏览内容",
                        onClick = { navController.navigate("HistoryPage") }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    MenuItem(
                        iconRes = R.drawable.ic_mine_blocklist,
                        title = "屏蔽管理",
                        subtitle = "管理屏蔽的帖子与用户",
                        onClick = { navController.navigate("NativeBlocklistPage") }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    MenuItem(
                        iconRes = R.drawable.ic_mine_settings,
                        title = "应用设置",
                        subtitle = "主题、语言、网络与阅读偏好",
                        onClick = { navController.navigate("NativeSettingsPage") }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    MenuItem(
                        iconRes = R.drawable.ic_mine_support,
                        title = "支持项目",
                        subtitle = "爱发电、微信赞赏或前往 GitHub 点 Star",
                        onClick = { showSupportDialog = true }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    if (state.isLoggedIn) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.logout() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(LanguageModeUtil.uiText("退出登录"))
                        }
                    }
                }
            }
            }
        }
    }

    if (showSupportDialog) {
        SupportProjectDialog(onDismiss = { showSupportDialog = false })
    }
}

@Composable
private fun UserProfileCard(
    profile: UserProfile,
    showMessageBadge: Boolean,
    signStatus: TodaySignStatus?,
    onOpenProfile: () -> Unit,
    onManualSign: () -> Unit,
    onOpenSpaceSection: (String) -> Unit,
    onOpenCredits: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenUserGroup: () -> Unit
) {
    val totalCredits = profile.totalCredits.takeIf { it > 0 } ?: profile.credits
    val avatarShape = RoundedCornerShape(6.dp)
    val avatarSize = (LocalConfiguration.current.screenWidthDp.dp - 254.dp).coerceIn(72.dp, 124.dp)
    val identityWidth = avatarSize + 8.dp
    AccountListCard(modifier = Modifier.padding(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(identityWidth), contentAlignment = Alignment.Center) {
                    Surface(
                        modifier = Modifier.size(avatarSize).clickable(onClick = onManualSign),
                        shape = avatarShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (signStatus == TodaySignStatus.SIGNED) 3.dp else 2.dp,
                            if (signStatus == TodaySignStatus.SIGNED) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current).data(profile.avatarUrl).crossfade(true).build(),
                            contentDescription = "手动签到",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(avatarShape)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("消息"),
                            iconRes = R.drawable.ic_mine_message,
                            onClick = onOpenMessages,
                            modifier = Modifier.weight(1f),
                            showNewBadge = showMessageBadge
                        )
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("好友"),
                            iconRes = R.drawable.ic_mine_friends,
                            onClick = { onOpenSpaceSection("friend") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("主题"),
                            iconRes = R.drawable.ic_mine_threads,
                            onClick = { onOpenSpaceSection("thread") },
                            modifier = Modifier.weight(1f)
                        )
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("回复"),
                            iconRes = R.drawable.ic_mine_replies,
                            onClick = { onOpenSpaceSection("reply") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("日志"),
                            iconRes = R.drawable.ic_mine_blog,
                            onClick = { onOpenSpaceSection("blog") },
                            modifier = Modifier.weight(1f)
                        )
                        ProfileActionButton(
                            text = LanguageModeUtil.uiText("记录"),
                            iconRes = R.drawable.ic_mine_doing,
                            onClick = { onOpenSpaceSection("doing") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            val username = profile.username.ifEmpty { "未登录" }
            val nameText = LanguageModeUtil.displayText(username)
            val measurer = rememberTextMeasurer()
            val baseStyle = LocalTextStyle.current.copy(fontWeight = FontWeight.Bold)
            val maxNameWidth = with(LocalDensity.current) { identityWidth.roundToPx() }
            val nameFontSize = listOf(18.sp, 17.sp, 16.sp).firstOrNull { size ->
                measurer.measure(
                    text = nameText,
                    style = baseStyle.copy(fontSize = size),
                    softWrap = false,
                    maxLines = 1
                ).size.width <= maxNameWidth
            } ?: 16.sp
            Row(modifier = Modifier.fillMaxWidth()) {
                ProfileIdentity(
                    username, profile, onOpenProfile, onOpenUserGroup, nameFontSize,
                    Modifier.width(identityWidth).alignBy(LastBaseline)
                )
                Spacer(Modifier.width(8.dp))
                ProfileStats(
                    totalCredits, profile, onOpenCredits,
                    Modifier.weight(1f).alignBy(LastBaseline)
                )
            }
        }
    }
}

@Composable
private fun ProfileIdentity(
    username: String,
    profile: UserProfile,
    onOpenProfile: () -> Unit,
    onOpenUserGroup: () -> Unit,
    nameFontSize: TextUnit,
    modifier: Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ProfileTextLink(
            text = username,
            color = MaterialTheme.colorScheme.primary,
            fontSize = nameFontSize,
            bold = true,
            maxLines = Int.MAX_VALUE,
            onClick = onOpenProfile
        )
        Spacer(Modifier.height(4.dp))
        ProfileTextLink(
            text = profile.groupTitle?.ifEmpty { "未设置" } ?: "未设置",
            color = MaterialTheme.colorScheme.secondary,
            bold = true,
            onClick = onOpenUserGroup
        )
    }
}

@Composable
private fun ProfileStats(
    totalCredits: Int,
    profile: UserProfile,
    onOpenCredits: () -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier
    ) {
        ProfileStatText(
            totalCredits.toString(),
            "总积分",
            onOpenCredits,
            Modifier.weight(1f).alignBy(LastBaseline)
        )
        ProfileStatText(
            profile.credits.toString(),
            "积分",
            onOpenCredits,
            Modifier.weight(1f).alignBy(LastBaseline)
        )
        ProfileStatText(
            profile.partner.toString(),
            "对象",
            onOpenCredits,
            Modifier.weight(1f).alignBy(LastBaseline)
        )
    }
}

@Composable
private fun ProfileTextLink(
    text: String,
    onClick: () -> Unit,
    color: androidx.compose.ui.graphics.Color,
    fontSize: TextUnit = 14.sp,
    bold: Boolean = false,
    maxLines: Int = 1
) {
    Text(
        text = LanguageModeUtil.displayText(text),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        color = color,
        fontSize = fontSize,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        textAlign = TextAlign.Center,
        maxLines = maxLines
    )
}

@Composable
private fun ProfileStatText(
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = LanguageModeUtil.uiText(label),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

internal val ProfileActionButtonHeight = 40.dp

@Composable
internal fun ProfileActionButton(
    text: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showNewBadge: Boolean = false,
    enabled: Boolean = true
) {
    Box(modifier = modifier) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(ProfileActionButtonHeight),
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = text,
                    // Align visible CJK glyphs with the icon rather than just the line box.
                    modifier = Modifier.offset(y = (-1).dp),
                    style = LocalTextStyle.current.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
        if (showNewBadge) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 5.dp)
                    .size(8.dp).background(UnreadBadgeColor, CircleShape)
                    .semantics { stateDescription = "有未读消息" }
            )
        }
    }
}

@Composable
private fun NotLoggedInCard(onOpenLogin: () -> Unit) {
    AccountListCard(modifier = Modifier.padding(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp).clickable(onClick = onOpenLogin)) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = LanguageModeUtil.uiText("未登录"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = LanguageModeUtil.uiText("点击登录百合会论坛"),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LoggedInProfilePendingCard(onRetry: () -> Unit) {
    AccountListCard(modifier = Modifier.padding(horizontal = AccountListCardSpacing.Edge, vertical = 12.dp)) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = LanguageModeUtil.uiText("已登录"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = LanguageModeUtil.uiText("个人资料暂未同步"),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onRetry) {
                Text(LanguageModeUtil.uiText("重新同步"))
            }
        }
    }
}

@Composable
private fun MenuItem(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = LanguageModeUtil.uiText(title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = LanguageModeUtil.uiText(subtitle),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
