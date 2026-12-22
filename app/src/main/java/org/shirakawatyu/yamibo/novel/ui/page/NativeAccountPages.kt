package org.shirakawatyu.yamibo.novel.ui.page

import org.shirakawatyu.yamibo.novel.ui.component.YamiboLabeledFormField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import org.shirakawatyu.yamibo.novel.R
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.space.CreditLogEntry
import org.shirakawatyu.yamibo.novel.bean.space.CreditLogPage
import org.shirakawatyu.yamibo.novel.bean.space.ProfileFormItem
import org.shirakawatyu.yamibo.novel.bean.space.UserGroupInfo
import org.shirakawatyu.yamibo.novel.bean.space.UserSpaceProfile
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeUserProfilePage(
    uid: String,
    navController: NavController,
    bottomBarPadding: Dp = 0.dp,
    onOpenCreditLog: () -> Unit = {},
    onOpenUserGroup: () -> Unit = {},
    onOpenPm: (String) -> Unit = {},
    repositoryOverride: SpaceAccountRepository? = null
) {
    val repository = remember(repositoryOverride) { repositoryOverride ?: SpaceAccountRepository() }
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var profile by remember(uid) { mutableStateOf<UserSpaceProfile?>(null) }
    var labels by remember(uid) { mutableStateOf(emptyMap<String, String>()) }
    var profileJob by remember(uid) { mutableStateOf<Job?>(null) }
    var isLoading by remember(uid) { mutableStateOf(true) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember(uid) { mutableStateOf<String?>(null) }
    var editFormData by remember { mutableStateOf<Pair<DiscuzForm, List<ProfileFormItem>>?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }

    val targetUid = uid.ifBlank { GlobalData.currentUid }
    val isSelf = targetUid.isBlank() || targetUid == GlobalData.currentUid

    fun loadProfile() {
        profileJob?.cancel()
        profileJob = scope.launch {
            isLoading = true
            errorMessage = null
            try {
                val (data, translated) = withContext(Dispatchers.IO) {
                    val result = repository.getUserSpaceProfile(targetUid.takeIf(String::isNotBlank))
                    val fields = buildSet {
                        if (result.groupTitle.isNotBlank()) add(result.groupTitle)
                        result.stats.forEach { add(it.first) }
                        result.details.forEach { add(it.first) }
                    }
                    result to LanguageModeUtil.displayLabels(fields)
                }
                labels = translated
                profile = data
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) errorMessage = e.message?.takeIf(String::isNotBlank) ?: "个人资料加载失败"
            } finally {
                if (isActive) isLoading = false
            }
        }
    }

    fun updateFriendship(action: suspend () -> Unit, success: String, failure: String) {
        if (isSubmitting) return
        isSubmitting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                YamiboToast.show(message = success)
                loadProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                YamiboToast.show(message = e.message ?: failure)
            } finally {
                isSubmitting = false
            }
        }
    }
    LaunchedEffect(uid) { loadProfile() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AccountTopBar(
            title = profile?.username?.takeIf(String::isNotBlank) ?: "个人主页",
            onBack = { navController.popBackStack() }
        )

        val currentProfile = profile
        PullToRefreshBox(
            isRefreshing = isLoading && currentProfile != null,
            onRefresh = ::loadProfile,
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isLoading && currentProfile != null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                isLoading && currentProfile == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                errorMessage != null && currentProfile == null -> {
                    YamiboLoadError(
                        title = "个人主页无法打开",
                        message = errorMessage.orEmpty(),
                        onRetry = ::loadProfile
                    )
                }
                currentProfile != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AccountListCardSpacing.Edge,
                            end = AccountListCardSpacing.Edge,
                            top = 12.dp,
                            bottom = bottomBarPadding + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                    ) {
                        val spaceUid = currentProfile.uid.ifBlank { targetUid }
                        item(key = "header") {
                            AccountListCard {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        val size = (LocalConfiguration.current.screenWidthDp - 282).coerceIn(76, 104)
                                        val actionGap = 8.dp
                                        Column(
                                            modifier = Modifier.width(size.dp)
                                                .height(ProfileActionButtonHeight * 3 + actionGap * 2),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            BoxWithConstraints(
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                SpaceAvatar(
                                                    currentProfile.avatarUrl,
                                                    maxHeight.value.toInt().coerceIn(1, size),
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                                )
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                currentProfile.username.ifBlank { "用户 $spaceUid" },
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (spaceUid.isNotBlank()) {
                                                Text(
                                                    "UID $spaceUid", fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (spaceUid.toLongOrNull()?.let { it > 0 } == true) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(actionGap)) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("主题"), R.drawable.ic_mine_threads,
                                                        { navController.navigate("NativeUserThreadsPage?tab=thread&uid=$spaceUid") },
                                                        Modifier.weight(1f)
                                                    )
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("回复"), R.drawable.ic_mine_replies,
                                                        { navController.navigate("NativeUserThreadsPage?tab=reply&uid=$spaceUid") },
                                                        Modifier.weight(1f)
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("日志"), R.drawable.ic_mine_blog,
                                                        { navController.navigate("NativeBlogPage?uid=$spaceUid") },
                                                        Modifier.weight(1f)
                                                    )
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("记录"), R.drawable.ic_mine_doing,
                                                        { navController.navigate("NativeDoingPage?uid=$spaceUid") },
                                                        Modifier.weight(1f)
                                                    )
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("相册"), R.drawable.ic_mine_albums,
                                                        { navController.navigate("NativeAlbums/$spaceUid") }, Modifier.weight(1f)
                                                    )
                                                    ProfileActionButton(
                                                        LanguageModeUtil.uiText("留言板"), R.drawable.ic_mine_wall,
                                                        { navController.navigate("NativeWall/$spaceUid") }, Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (currentProfile.groupTitle.isNotBlank()) {
                                        Text(
                                            text = labels.getValue(currentProfile.groupTitle),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = if (isSelf) Modifier.clickable(onClick = onOpenUserGroup) else Modifier
                                        )
                                    }
                                    currentProfile.stats.chunked(4).forEach { stats ->
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            stats.forEach { (label, value) ->
                                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(labels.getValue(label), fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                    if (currentProfile.signature.isNotBlank()) {
                                        Text(currentProfile.signature, fontSize = 13.sp, lineHeight = 19.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isSelf) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (isSubmitting) return@OutlinedButton
                                                    isSubmitting = true
                                                    scope.launch {
                                                        try {
                                                            editFormData = withContext(Dispatchers.IO) {
                                                                repository.loadProfileEditForm()
                                                            }
                                                            showEditDialog = true
                                                        } catch (e: CancellationException) {
                                                            throw e
                                                        } catch (e: Exception) {
                                                            YamiboToast.show(
                                                                message = e.message ?: "无法加载资料编辑表单"
                                                            )
                                                        } finally {
                                                            isSubmitting = false
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(LanguageModeUtil.uiText("编辑资料"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = onOpenCreditLog,
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(LanguageModeUtil.uiText("积分记录"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = onOpenUserGroup,
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(LanguageModeUtil.uiText("用户组"), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    } else if (currentProfile.befriendUrl != null ||
                                        currentProfile.removeFriendUrl != null ||
                                        currentProfile.pmUrl != null
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            currentProfile.befriendUrl?.let { addUrl ->
                                                ProfileActionButton(
                                                    LanguageModeUtil.uiText("加为好友"), R.drawable.ic_mine_person_add,
                                                    enabled = !isSubmitting,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        updateFriendship(
                                                            { repository.addFriend(addUrl) }, "好友请求已发送", "添加好友失败"
                                                        )
                                                    }
                                                )
                                            }
                                            currentProfile.removeFriendUrl?.let {
                                                ProfileActionButton(
                                                    LanguageModeUtil.uiText("解除好友"), R.drawable.ic_mine_person_remove,
                                                    enabled = !isSubmitting,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        updateFriendship(
                                                            { repository.removeFriend(spaceUid) }, "已解除好友关系", "操作失败"
                                                        )
                                                    }
                                                )
                                            }
                                            currentProfile.pmUrl?.let { pmUrl ->
                                                ProfileActionButton(
                                                    LanguageModeUtil.uiText("发私信"), R.drawable.ic_mine_message,
                                                    { onOpenPm(pmUrl) }, Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (currentProfile.details.isNotEmpty()) {
                            item(key = "details") {
                                AccountSectionCard(title = LanguageModeUtil.uiText("基本资料")) {
                                    currentProfile.details.forEachIndexed { index, (label, value) ->
                                        if (index > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = labels.getValue(label),
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.width(110.dp)
                                            )
                                            Text(
                                                text = value,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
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

    val formPair = editFormData
    if (showEditDialog && formPair != null) {
        ProfileEditDialog(
            form = formPair.first,
            items = formPair.second,
            onDismiss = { showEditDialog = false },
            onSave = { updates ->
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            repository.saveProfile(formPair.first, updates)
                        }
                        showEditDialog = false
                        YamiboToast.show(message = "个人资料已更新")
                        loadProfile()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        YamiboToast.show(message = e.message ?: "保存失败")
                    }
                }
            }
        )
    }
}

@Composable
private fun ProfileEditDialog(
    form: DiscuzForm,
    items: List<ProfileFormItem>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String?>) -> Unit
) {
    val editableItems = remember(items) {
        items.filter { it.regionPrefix == null && it.name.isNotBlank() && it.options.isEmpty() }
    }
    val drafts = remember(editableItems) {
        mutableStateMapOf<String, String>().apply {
            editableItems.forEach { put(it.name, it.value) }
        }
    }

    YamiboAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(LanguageModeUtil.displayText("编辑资料")) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (editableItems.isEmpty()) {
                    Text(
                        text = LanguageModeUtil.displayText("当前无可编辑的文本资料项"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                } else {
                    editableItems.forEach { item ->
                        YamiboLabeledFormField(
                            value = drafts[item.name].orEmpty(),
                            onValueChange = { drafts[item.name] = it },
                            label = LanguageModeUtil.displayText(item.label.ifBlank { item.name }),
                            singleLine = !item.isLongText,
                            maxLines = if (item.isLongText) 4 else 1,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            YamiboDialogTextButton(onClick = { onSave(drafts.toMap()) }) {
                Text(LanguageModeUtil.displayText("保存"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageModeUtil.displayText("取消"))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeCreditLogPage(
    navController: NavController,
    bottomBarPadding: Dp = 0.dp
) {
    val repository = remember { SpaceAccountRepository() }
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var pageData by remember { mutableStateOf<CreditLogPage?>(null) }
    var currentUrl by remember { mutableStateOf<String?>(null) }
    var currentPage by remember { mutableIntStateOf(1) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var creditJob by remember { mutableStateOf<Job?>(null) }
    fun load(targetUrl: String? = currentUrl, page: Int = currentPage) {
        creditJob?.cancel()
        creditJob = scope.launch {
            isLoading = true
            errorMessage = null
            try {
                pageData = withContext(Dispatchers.IO) {
                    repository.getCreditLog(url = targetUrl, page = page)
                }
                currentUrl = targetUrl
                currentPage = pageData?.page ?: page
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) {
                    val message = e.message?.takeIf(String::isNotBlank) ?: "积分记录加载失败"
                    if (pageData == null) errorMessage = message else YamiboToast.show(message = message)
                }
            } finally {
                if (isActive) isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { load(null, 1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AccountTopBar(
            title = "积分与对象记录",
            onBack = { navController.popBackStack() }
        )

        val tabs = pageData?.tabs.orEmpty()
        if (tabs.isNotEmpty()) {
            val selectedTab = tabs.indexOfFirst { it.active }.coerceAtLeast(0)
            YamiboTabRow(
                labels = tabs.map { it.name },
                selectedIndex = selectedTab,
                onSelect = { index -> load(targetUrl = tabs[index].url, page = 1) }
            )
        }

        val current = pageData
        PullToRefreshBox(
            isRefreshing = isLoading && current != null,
            onRefresh = { load(currentUrl, currentPage) },
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isLoading && current != null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                isLoading && current == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                errorMessage != null && current == null -> {
                    YamiboLoadError(
                        title = "积分记录无法打开",
                        message = errorMessage.orEmpty(),
                        onRetry = { load(currentUrl, currentPage) }
                    )
                }
                current != null -> {
                    if (current.entries.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = LanguageModeUtil.displayText("暂无积分变更记录"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = AccountListCardSpacing.Edge,
                                end = AccountListCardSpacing.Edge,
                                top = 12.dp,
                                bottom = bottomBarPadding + 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                        ) {
                            items(current.entries) { entry ->
                                CreditEntryCard(entry)
                            }
                            if (current.totalPages > 1 || current.previousUrl != null || current.nextUrl != null) {
                                item(key = "credit-pagination") {
                                    AccountPaginationBar(
                                        page = current.page,
                                        hasPrev = current.previousUrl != null || current.page > 1,
                                        hasNext = current.nextUrl != null || current.page < current.totalPages,
                                        enabled = !isLoading,
                                        onPrev = {
                                            val prevUrl = current.previousUrl
                                            if (prevUrl != null) load(prevUrl, (current.page - 1).coerceAtLeast(1))
                                            else load(null, (current.page - 1).coerceAtLeast(1))
                                        },
                                        onNext = {
                                            val nextUrl = current.nextUrl
                                            if (nextUrl != null) load(nextUrl, current.page + 1)
                                            else load(null, current.page + 1)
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

@Composable
private fun CreditEntryCard(entry: CreditLogEntry) {
    AccountListCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = entry.name.ifBlank { "积分变更" },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (entry.change.isNotBlank()) {
                    Text(
                        text = entry.change,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (entry.detail.isNotBlank()) {
                Text(
                    text = entry.detail,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (entry.time.isNotBlank()) {
                Text(
                    text = entry.time,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeUserGroupPage(
    navController: NavController,
    bottomBarPadding: Dp = 0.dp
) {
    val repository = remember { SpaceAccountRepository() }
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var groupInfo by remember { mutableStateOf<UserGroupInfo?>(null) }
    var currentUrl by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun load(targetUrl: String? = currentUrl) {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                groupInfo = withContext(Dispatchers.IO) { repository.getUserGroupInfo(targetUrl) }
                currentUrl = targetUrl
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message?.takeIf(String::isNotBlank) ?: "用户组信息加载失败"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) { load(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AccountTopBar(
            title = "用户组与权限",
            onBack = { navController.popBackStack() }
        )

        val tabs = groupInfo?.tabs.orEmpty().mapNotNull { tab ->
            val name = tab.name.trim()
            val label = when {
                Regex("^(我的)?(用户组|用戶組|使用者組)(\\s*[:：]|$)").containsMatchIn(name) -> "用户组"
                name in setOf("购买用户组", "購買用戶組", "購買使用者組") -> "购买用户组"
                name in setOf("我的论坛权限", "我的論壇權限", "我的論壇許可權", "论坛权限", "站点权限") -> "论坛权限"
                else -> return@mapNotNull null
            }
            label to tab
        }.groupBy { it.first }.values.map { matches -> matches.firstOrNull { it.second.active } ?: matches.first() }
        if (tabs.size > 1) {
            val selectedTab = tabs.indexOfFirst { it.second.active }.coerceAtLeast(0)
            YamiboTabRow(
                labels = tabs.map { it.first },
                selectedIndex = selectedTab,
                onSelect = { index -> load(tabs[index].second.url) }
            )
        }

        val current = groupInfo
        PullToRefreshBox(
            isRefreshing = isLoading && current != null,
            onRefresh = { load(currentUrl) },
            state = pullState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isLoading && current != null,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }
        ) {
            when {
                isLoading && current == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                errorMessage != null && current == null -> {
                    YamiboLoadError(
                        title = "用户组页面无法打开",
                        message = errorMessage.orEmpty(),
                        onRetry = { load(currentUrl) }
                    )
                }
                current != null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = AccountListCardSpacing.Edge,
                            end = AccountListCardSpacing.Edge,
                            top = 12.dp,
                            bottom = bottomBarPadding + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                    ) {
                        if (current.isForumPermissions) {
                            if (current.boardPermissions.isEmpty()) {
                                item(key = "forum-permissions-empty") {
                                    AccountSectionCard(title = LanguageModeUtil.displayText("论坛权限")) {
                                        Text(
                                            LanguageModeUtil.displayText("暂无可显示的权限明细。可以下拉刷新重试。"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            items(current.boardPermissions) { board ->
                                AccountSectionCard(title = LanguageModeUtil.displayText(board.boardName)) {
                                    board.permissions.forEachIndexed { index, (label, value) ->
                                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                LanguageModeUtil.displayText(label),
                                                modifier = Modifier.weight(1f),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                LanguageModeUtil.displayText(value),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!current.isForumPermissions) item(key = "group-header") {
                            AccountSectionCard(title = LanguageModeUtil.displayText(current.currentGroupTitle)) {
                                if (current.summaryLines.isEmpty()) {
                                    Text(
                                        text = LanguageModeUtil.displayText("当前用户组已生效"),
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    current.summaryLines.forEach { line ->
                                        Text(
                                            text = line,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (!current.isForumPermissions && current.permissions.isNotEmpty()) {
                            item(key = "group-permissions") {
                                AccountSectionCard(title = LanguageModeUtil.displayText("组别权限详情")) {
                                    current.permissions.forEachIndexed { index, (label, value) ->
                                        if (index > 0) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = LanguageModeUtil.displayText(label),
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = LanguageModeUtil.displayText(value),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = when (value) {
                                                    "支持" -> MaterialTheme.colorScheme.primary
                                                    "不支持" -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    else -> MaterialTheme.colorScheme.onSurface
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
}

@Composable
internal fun AccountTopBar(
    title: String,
    onBack: () -> Unit
) {
    val componentColors = yamiboComponentColors()
    Surface(
        color = componentColors.topBarContainer,
        contentColor = componentColors.topBarContent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    tint = componentColors.topBarContent
                )
            }
            Text(
                text = LanguageModeUtil.displayText(title),
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = componentColors.topBarContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AccountSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    AccountListCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}

@Composable
internal fun AccountPaginationBar(
    page: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    enabled: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val colors = ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.primary,
        disabledContainerColor = MaterialTheme.colorScheme.surface,
        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    )
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            enabled = enabled && hasPrev,
            onClick = onPrev,
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = colors,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) { Text("上一页") }
        Button(
            enabled = false,
            onClick = {},
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surface,
                disabledContentColor = MaterialTheme.colorScheme.primary
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) { Text(page.toString()) }
        Button(
            enabled = enabled && hasNext,
            onClick = onNext,
            modifier = Modifier.padding(horizontal = 4.dp),
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            colors = colors,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) { Text("下一页") }
    }
}
