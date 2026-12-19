package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.FavoriteBorder
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCard
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog as AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.shirakawatyu.yamibo.novel.bean.space.BlogContentBlock
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.component.YamiboLoadError
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTextEditorDialog
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboDangerColor
import org.shirakawatyu.yamibo.novel.ui.vm.BlogDetailVM
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionSnapshot
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.ui.widget.ObserveBottomBarLazyListScroll

@Composable
fun NativeBlogDetailPage(
    navController: NavController,
    url: String,
    onOpenWeb: (String) -> Unit,
    bottomBarPadding: Dp = 0.dp
) {
    val vm: BlogDetailVM = viewModel(
        key = "BlogDetail-$url",
        factory = BlogDetailVM.Factory(url)
    )
    val detail by vm.detail
    val isLoading by vm.isLoading
    val error by vm.error
    val reactions by vm.reactionSnapshot
    val reactionBusy by vm.reactionBusy
    val reactionMessage by vm.reactionMessage
    val commentBusy by vm.commentBusy
    val colors = yamiboComponentColors()
    val listState = rememberLazyListState()
    val bottomNavBarVM: BottomNavBarVM = viewModel(
        viewModelStoreOwner = LocalContext.current as ComponentActivity
    )
    ObserveBottomBarLazyListScroll(listState, bottomNavBarVM)
    var editorRequest by remember { mutableStateOf<BlogCommentEditorRequest?>(null) }
    var deleteTarget by remember { mutableStateOf<org.shirakawatyu.yamibo.novel.bean.space.BlogComment?>(null) }
    val entry = remember(navController) { navController.currentBackStackEntry }
    fun openEditor(editUrl: String) {
        navController.openEditor(editUrl)
    }
    LaunchedEffect(entry) {
        if (entry == null) return@LaunchedEffect
        entry.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (entry.savedStateHandle.remove<Boolean>(BLOG_REFRESH_ON_RETURN) == true) {
                navController.previousBackStackEntry?.savedStateHandle?.set(BLOG_REFRESH_ON_RETURN, true)
                vm.load()
            }
        }
    }

    // 隐藏底栏时移除其 52dp 占位，但保留系统导航栏安全区。
    val systemNavigationPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomPadding = if (bottomNavBarVM.bottomBarScrollSuppressed) {
        systemNavigationPadding
    } else {
        bottomBarPadding
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = effectiveBottomPadding)
    ) {
        Surface(color = colors.topBarContainer, contentColor = colors.topBarContent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, localizedUiText("返回"), tint = colors.topBarContent)
                }
                Text(
                    text = detail?.title ?: localizedUiText("日志"),
                    color = colors.topBarContent,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val loaded = detail
                if (loaded != null && loaded.favoriteUrl.isNotBlank()) {
                    IconButton(
                        enabled = !commentBusy,
                        onClick = {
                            vm.favoriteBlog { msg, _ -> YamiboToast.show(message = msg) }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FavoriteBorder,
                            contentDescription = "收藏",
                            tint = colors.topBarContent
                        )
                    }
                }
                if (loaded != null && loaded.shareUrl.isNotBlank()) {
                    IconButton(onClick = { onOpenWeb(loaded.shareUrl) }) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "分享",
                            tint = colors.topBarContent
                        )
                    }
                }
                if (loaded != null && loaded.editUrl.isNotBlank()) {
                    IconButton(onClick = { openEditor(loaded.editUrl) }) {
                        Icon(
                            imageVector = Icons.Filled.EditNote,
                            contentDescription = "编辑",
                            tint = colors.topBarContent
                        )
                    }
                }
            }
        }

        when {
            isLoading && detail == null -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            }
            detail == null -> {
                YamiboLoadError(
                    title = "日志无法打开",
                    message = error?.takeIf { it.contains("登录") } ?: "日志内容加载失败，请稍后重试",
                    onRetry = vm::load,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
            else -> {
                val current = detail ?: return@Column
                if (error != null && !isLoading) {
                    TextButton(onClick = vm::load, modifier = Modifier.fillMaxWidth()) {
                        Text(if (error?.contains("登录") == true) "请先登录后再查看日志" else "日志刷新失败，点击重试")
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = AccountListCardSpacing.Edge, end = AccountListCardSpacing.Edge, top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                ) {
                    item {
                        BlogDetailHeader(
                            detail = current,
                            onOpenAuthor = {
                                if (current.ownerUid.isNotBlank()) {
                                    navController.navigate("NativeUserProfilePage/${Uri.encode(current.ownerUid)}")
                                }
                            }
                        )
                    }
                    items(current.blocks) { block ->
                        BlogContentBlockView(block)
                    }
                    item {
                        BlogReactionPanel(
                            snapshot = reactions,
                            busy = reactionBusy,
                            message = reactionMessage,
                            disabled = current.ownerUid == GlobalData.currentUid,
                            onReact = vm::react,
                            onOpenProfile = { targetUid ->
                                navController.navigate("NativeUserProfilePage/${Uri.encode(targetUid)}")
                            }
                        )
                    }
                    item {
                        Text(
                            text = "${localizedUiText("日志评论")} (${current.comments.size})",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    if (current.comments.isEmpty()) {
                        item {
                            Text(
                                text = "暂无评论",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        items(current.comments, key = { it.id }) { comment ->
                            BlogCommentCard(
                                comment = comment,
                                onOpenProfile = comment.authorUid.takeIf { uid ->
                                    uid.isNotBlank() && uid.all(Char::isDigit) && uid.any { it != '0' }
                                }?.let { uid ->
                                    { navController.navigate("NativeUserProfilePage/" + Uri.encode(uid)) }
                                },
                                onReply = comment.replyUrl.takeIf(String::isNotBlank)?.let {
                                    { editorRequest = BlogCommentEditorRequest(comment, edit = false) }
                                },
                                onEdit = comment.editUrl.takeIf(String::isNotBlank)?.let {
                                    { editorRequest = BlogCommentEditorRequest(comment, edit = true) }
                                },
                                onDelete = comment.deleteUrl.takeIf(String::isNotBlank)?.let {
                                    { deleteTarget = comment }
                                }
                            )
                        }
                    }
                }
            }
        }
        if (detail != null) {
            BlogReplyBar(
                enabled = !commentBusy,
                onClick = {
                    if (GlobalData.currentUid.isBlank()) {
                        YamiboToast.show(message = "请先登录后再发表评论")
                    } else {
                        editorRequest = BlogCommentEditorRequest(comment = null, edit = false)
                    }
                }
            )
        }
    }

    editorRequest?.let { request ->
        BlogCommentEditorDialog(
            request = request,
            busy = commentBusy,
            onDismiss = { if (!commentBusy) editorRequest = null },
            onSubmit = { message ->
                val callback: (String, Boolean) -> Unit = { result, success ->
                    YamiboToast.show(message = result)
                    if (success) editorRequest = null
                }
                when {
                    request.comment == null -> vm.submitComment(message, callback)
                    request.edit -> vm.editComment(request.comment, message, callback)
                    else -> vm.replyComment(request.comment, message, callback)
                }
            }
        )
    }

    deleteTarget?.let { comment ->
        AlertDialog(
            onDismissRequest = { if (!commentBusy) deleteTarget = null },
            title = { Text("删除评论") },
            text = {
                Text(
                    "确定删除 ${comment.authorName.ifBlank { "这条" }} 的评论吗？",
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !commentBusy,
                    onClick = {
                        deleteTarget = null
                        vm.deleteComment(comment) { result, _ -> YamiboToast.show(message = result) }
                    }
                ) { Text("删除", color = yamiboDangerColor()) }
            },
            dismissButton = {
                TextButton(enabled = !commentBusy, onClick = { deleteTarget = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun BlogDetailHeader(
    detail: org.shirakawatyu.yamibo.novel.bean.space.BlogDetail,
    onOpenAuthor: () -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (detail.visibilityText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            detail.visibilityText,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
            }
            if (detail.category.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        detail.category,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.size(8.dp))
            }
            Text(
                detail.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { base ->
                    if (detail.ownerUid.isNotBlank()) base.clickable(onClick = onOpenAuthor) else base
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpaceAvatar(detail.authorAvatarUrl, 42)
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.height(42.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(detail.authorName, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                Text(detail.time, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Column(
                modifier = Modifier.height(42.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${localizedUiText("浏览")} ${detail.viewCount.ifBlank { "0" }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                Text(
                    "${localizedUiText("评论")} ${detail.comments.size}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun BlogContentBlockView(block: BlogContentBlock) {
    when (block) {
        is BlogContentBlock.Text -> ForumInlineText(
            text = block.value,
            images = block.inlineImages,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            lineHeight = 27.sp
        )
        is BlogContentBlock.Quote -> Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            ForumInlineText(
                text = block.value,
                images = block.inlineImages,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                lineHeight = 23.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
        is BlogContentBlock.Image -> AsyncImage(
            model = ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                .data(block.url)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlogReactionPanel(
    snapshot: BlogReactionSnapshot?,
    busy: Boolean,
    message: String?,
    disabled: Boolean,
    onReact: (String) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    AccountListCard {
        Column(Modifier.padding(12.dp)) {
            if (snapshot == null) {
                Text(
                    localizedUiText(if (busy) "正在提交表态…" else "正在加载票数…"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            } else {
                val maximum = snapshot.options.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    snapshot.options.forEach { option ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(84.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        option.count.toString(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height(
                                                (option.count.toFloat() / maximum * 60f)
                                                    .coerceAtLeast(if (option.count > 0) 8f else 3f)
                                                    .dp
                                            ),
                                        shape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {}
                                }
                            }
                            TextButton(
                                enabled = !disabled && !busy,
                                onClick = { onReact(option.clickId) }
                            ) {
                                Text(
                                    option.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            when {
                busy -> Text(
                    localizedUiText("正在提交表态…"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                !message.isNullOrBlank() -> Text(
                    message,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                disabled -> Text(
                    localizedUiText("自己的日志仅可查看表态"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                else -> Text(
                    localizedUiText("点击选项即可给帖主表态"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            val reactors = snapshot?.reactors.orEmpty()
            if (reactors.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reactors.forEach { reactor ->
                        val canOpenProfile = reactor.uid.isNotBlank()
                        Surface(
                            modifier = Modifier.let { base ->
                                if (canOpenProfile) {
                                    base.clickable { onOpenProfile(reactor.uid) }
                                } else base
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                val badgeTextStyle = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both
                                    )
                                )
                                Text(
                                    text = reactor.name,
                                    color = if (canOpenProfile) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontSize = 14.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    fontWeight = FontWeight.Medium,
                                    style = badgeTextStyle
                                )
                                if (reactor.reaction.isNotBlank()) {
                                    Text(
                                        text = localizedUiText(reactor.reaction),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 14.sp,
                                        maxLines = 1,
                                        style = badgeTextStyle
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

private data class BlogCommentEditorRequest(
    val comment: org.shirakawatyu.yamibo.novel.bean.space.BlogComment?,
    val edit: Boolean
)

@Composable
private fun BlogReplyBar(enabled: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 4.dp
    ) {
        Button(
            enabled = enabled,
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(localizedUiText("回复日志"))
        }
    }
}

@Composable
private fun BlogCommentEditorDialog(
    request: BlogCommentEditorRequest,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    val title = when {
        request.comment == null -> "发表评论"
        request.edit -> "编辑评论"
        else -> "回复评论"
    }
    YamiboTextEditorDialog(
        title = title,
        subtitle = when {
            request.comment == null -> "评论会显示在这篇日志下方"
            request.edit -> "修改后将更新原评论内容"
            else -> "回复 " + request.comment.authorName
        },
        placeholder = if (request.edit) "请输入修改后的评论" else "请输入评论内容",
        confirmLabel = if (request.edit) "保存修改" else "发表",
        initialText = request.comment?.content.orEmpty(),
        busy = busy,
        minLines = 4,
        maxLines = 8,
        onDismiss = onDismiss,
        onConfirm = onSubmit
    )
}

@Composable
private fun BlogCommentAction(label: String, onClick: () -> Unit, destructive: Boolean = false) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            localizedUiText(label),
            color = if (destructive) yamiboDangerColor() else MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelMedium
        )
    }
}


@Composable
private fun BlogCommentCard(
    comment: org.shirakawatyu.yamibo.novel.bean.space.BlogComment,
    onOpenProfile: (() -> Unit)?,
    onReply: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    AccountListCard {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpaceAvatar(
                    url = comment.avatarUrl,
                    size = 36,
                    modifier = Modifier.clip(CircleShape).then(
                        if (onOpenProfile != null) Modifier.clickable(onClick = onOpenProfile) else Modifier
                    )
                )
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f).padding(end = 4.dp)) {
                    Text(
                        text = comment.authorName,
                        modifier = if (onOpenProfile != null) {
                            Modifier.clickable(onClick = onOpenProfile)
                        } else Modifier,
                        color = if (onOpenProfile != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (comment.time.isNotBlank()) {
                        Text(
                            text = comment.time,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Row {
                    onReply?.let { BlogCommentAction("回复", it) }
                    onEdit?.let { BlogCommentAction("编辑", it) }
                    onDelete?.let { BlogCommentAction("删除", it, destructive = true) }
                }
            }
            Spacer(Modifier.height(7.dp))
            if (comment.quotedContent.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (comment.quotedAuthor.isBlank()) {
                                "回复内容"
                            } else {
                                "回复 ${comment.quotedAuthor}"
                            },
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        ForumInlineText(
                            text = comment.quotedContent,
                            images = comment.quotedContentImages,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            ForumInlineText(
                text = comment.content,
                images = comment.contentImages,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                lineHeight = 23.sp
            )
        }
    }
}
