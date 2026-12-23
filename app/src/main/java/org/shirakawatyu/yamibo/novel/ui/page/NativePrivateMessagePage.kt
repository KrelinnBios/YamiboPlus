package org.shirakawatyu.yamibo.novel.ui.page

import android.os.SystemClock
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboOutlinedInputColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageBubble
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage
import org.shirakawatyu.yamibo.novel.ui.component.ForumSmileyGrid
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.vm.PrivateMessageVM
import org.shirakawatyu.yamibo.novel.ui.vm.privateMessageRefreshDelay

private val privateMessageSmileyPattern = Regex("""\[em:([1-9]|[12][0-9]|30):\]""")

internal fun insertPrivateMessageSmiley(value: TextFieldValue, token: String): TextFieldValue {
    if (!privateMessageSmileyPattern.matches(token)) return value
    val start = value.selection.min
    val end = value.selection.max
    return TextFieldValue(value.text.replaceRange(start, end, token), TextRange(start + token.length))
}

internal fun privateMessageSmileyImages(text: String): List<ForumInlineImage> =
    privateMessageSmileyPattern.findAll(text).map { match ->
        ForumInlineImage(
            offset = match.range.first,
            url = "https://bbs.yamibo.com/static/image/smiley/comcom/" + match.groupValues[1] + ".gif",
            alternateText = match.value
        )
    }.toList()

@Composable
fun NativePrivateMessagePage(
    navController: NavController,
    url: String,
    repositoryOverride: SpaceRepository? = null
) {
    val vm: PrivateMessageVM = viewModel(
        key = "PrivateMessage-" + url,
        factory = PrivateMessageVM.Factory(url, repositoryOverride)
    )
    val conversation by vm.conversation
    val isLoading by vm.isLoading
    val isLoadingMore by vm.isLoadingMore
    val error by vm.error
    val isSending by vm.isSending
    val colors = yamiboComponentColors()
    var input by remember(url) { mutableStateOf(TextFieldValue()) }
    var showSmilies by remember(url) { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()
    val peerUid = conversation?.touid
    val openPeerProfile: (String) -> Unit = { uid -> navController.navigate("NativeUserProfilePage/$uid") }
    val peerAvatar = conversation?.messages
        ?.firstOrNull { !it.isSelf && !it.avatarUrl.isNullOrBlank() }
        ?.avatarUrl ?: peerUid?.takeIf { it.matches(Regex("[1-9][0-9]*")) }
        ?.let { "https://bbs.yamibo.com/uc_server/avatar.php?uid=$it&size=small" }

    var incomingCount by rememberSaveable(url) { mutableIntStateOf(0) }
    var lastMessageAt by remember(vm) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    fun resumeIfPaused() {
        val now = SystemClock.elapsedRealtime()
        if (privateMessageRefreshDelay(now - lastMessageAt) == null) lastMessageAt = now
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, vm) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            lastMessageAt = SystemClock.elapsedRealtime()
            // 收发消息后重新计时。暂停后只等待用户操作，不再定时唤醒。
            snapshotFlow { lastMessageAt }.collectLatest { start ->
                while (isActive) {
                    val interval = privateMessageRefreshDelay(SystemClock.elapsedRealtime() - start) ?: break
                    delay(interval)
                    if (privateMessageRefreshDelay(SystemClock.elapsedRealtime() - start) == null) break
                    val received = vm.refreshIncoming()
                    if (received > 0) {
                        // 此时列表尚未重新布局，仍可判断新消息到达前是否在底部。
                        if (listState.canScrollForward) incomingCount += received
                        lastMessageAt = SystemClock.elapsedRealtime()
                    }
                }
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward }.collect { canScroll ->
            if (!canScroll) incomingCount = 0
        }
    }
    LaunchedEffect(conversation?.messages?.size, incomingCount == 0) {
        if (incomingCount > 0) return@LaunchedEffect
        val count = conversation?.messages?.size ?: 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(vm) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.pressed && !it.previousPressed }) resumeIfPaused()
                    }
                }
            }
    ) {
        Surface(color = colors.topBarContainer, contentColor = colors.topBarContent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.topBarContent
                    )
                }
                if (!peerAvatar.isNullOrBlank()) {
                    SpaceAvatar(peerAvatar, 32, Modifier.nativeProfileClickable(peerUid, openPeerProfile))
                    Spacer(Modifier.width(9.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = conversation?.title?.ifBlank { "私信" } ?: "私信",
                        modifier = Modifier.nativeProfileClickable(peerUid, openPeerProfile),
                        color = colors.topBarContent,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (conversation != null) {
                        Text(
                            text = "私信",
                            color = colors.topBarContent.copy(alpha = 0.68f),
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        when {
            isLoading && conversation == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            conversation == null -> {
                YamiboLoadError(
                    title = "私信无法打开",
                    message = error?.takeIf { it.contains("登录") } ?: "会话加载失败，请稍后重试",
                    onRetry = { vm.load() }
                )
            }
            else -> {
                val current = conversation ?: return@Column
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 14.dp,
                            bottom = 18.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isLoading && current.messages.lastOrNull()?.pending != true) {
                            item(key = "page-loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                        if (current.messages.isEmpty() && !isLoading) {
                            item(key = "empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "暂无私信记录",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = current.messages,
                            key = { index, message ->
                                "pm-" + index + "-" + message.time + "-" + message.content.hashCode()
                            }
                        ) { index, bubble ->
                            MessageBubble(bubble, peerUid, openPeerProfile)
                            val nextUrl = current.nextUrl
                            if (index >= current.messages.lastIndex - 4 && nextUrl != null &&
                                !isLoading && !isSending && error == null
                            ) {
                                LaunchedEffect(nextUrl) {
                                    vm.loadMore(nextUrl)
                                }
                            }
                        }
                        if (isLoadingMore) {
                            item(key = "loading-more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                    if (incomingCount > 0) {
                        Surface(
                            onClick = { incomingCount = 0 },
                            modifier = Modifier.align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 12.dp)
                                .semantics { contentDescription = "$incomingCount 条新消息，跳到最新消息" },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            shadowElevation = 3.dp
                        ) {
                            Box(
                                Modifier.widthIn(min = 32.dp).heightIn(min = 32.dp)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(incomingCount.toString(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                error?.let { message ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                            TextButton(
                                enabled = !isSending && !isLoading && !isLoadingMore,
                                onClick = { vm.failedPage?.let(vm::loadMore) ?: vm.load() }
                            ) { Text(if (vm.failedPage != null) "重试翻页" else "刷新会话") }
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        if (showSmilies) {
                            Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                ForumSmileyGrid(
                                    enabled = !isSending && current.formHash.isNotBlank(),
                                    onSelect = { token ->
                                        input = insertPrivateMessageSmiley(input, token)
                                        resumeIfPaused()
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                enabled = !isSending && current.formHash.isNotBlank(),
                                onClick = {
                                    showSmilies = !showSmilies
                                    if (showSmilies) keyboard?.hide()
                                    resumeIfPaused()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.SentimentSatisfied,
                                    contentDescription = if (showSmilies) "\u6536\u8d77\u8868\u60c5" else "\u8bba\u575b\u8868\u60c5",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            OutlinedTextField(
                                value = input,
                                onValueChange = {
                                    input = it
                                    resumeIfPaused()
                                },
                                enabled = !isSending && current.formHash.isNotBlank(),
                                placeholder = { Text(if (current.formHash.isBlank()) "暂无发送权限" else "发送私信") },
                                minLines = 1,
                                maxLines = 5,
                                shape = RoundedCornerShape(22.dp),
                                colors = yamiboOutlinedInputColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            val canSend = input.text.isNotBlank() && !isSending && current.formHash.isNotBlank()
                            FilledIconButton(
                                enabled = canSend || isSending,
                                onClick = {
                                    if (!isSending) {
                                        val draft = input.text
                                        vm.send(draft) {
                                            incomingCount = 0
                                            lastMessageAt = SystemClock.elapsedRealtime()
                                            if (input.text == draft) input = TextFieldValue()
                                        }
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                if (isSending) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "发送"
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
private fun MessageBubble(
    bubble: PrivateMessageBubble,
    peerUid: String?,
    onOpenProfile: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (bubble.isSelf) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!bubble.isSelf) {
            SpaceAvatar(bubble.avatarUrl, 36, Modifier.nativeProfileClickable(peerUid, onOpenProfile))
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier.widthIn(max = 300.dp),
            horizontalAlignment = if (bubble.isSelf) Alignment.End else Alignment.Start
        ) {
            if (!bubble.isSelf && bubble.authorName.isNotBlank()) {
                Text(
                    text = bubble.authorName,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, bottom = 3.dp)
                        .nativeProfileClickable(peerUid, onOpenProfile)
                )
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = if (bubble.isSelf) 18.dp else 5.dp,
                    topEnd = if (bubble.isSelf) 5.dp else 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                color = if (bubble.isSelf) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (bubble.isSelf) {
                    null
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                }
            ) {
                SelectionContainer {
                    ForumInlineText(
                        text = bubble.content,
                        images = if (bubble.pending && bubble.contentImages.isEmpty()) {
                            privateMessageSmileyImages(bubble.content)
                        } else bubble.contentImages,
                        color = if (bubble.isSelf) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }
            }
            if (bubble.pending || bubble.time.isNotBlank()) {
                Text(
                    text = if (bubble.pending) "待确认" else bubble.time,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                )
            }
        }
    }
}
