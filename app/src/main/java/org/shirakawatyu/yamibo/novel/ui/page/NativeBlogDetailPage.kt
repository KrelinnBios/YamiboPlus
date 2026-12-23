package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactor
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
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
import org.shirakawatyu.yamibo.novel.util.forum.forumSmileyEditorText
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
    val displayed = detail ?: vm.preview.value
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
                    text = displayed?.title ?: localizedUiText("日志"),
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
            isLoading && displayed == null -> {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) { CircularProgressIndicator() }
            }
            displayed == null -> {
                YamiboLoadError(
                    title = "日志无法打开",
                    message = error?.takeIf { it.contains("登录") } ?: "日志内容加载失败，请稍后重试",
                    onRetry = vm::load,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
            else -> {
                val current = displayed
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
                    if (detail == null) {
                        item {
                            Text(
                                localizedUiText("正在加载剩余内容…"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                        return@LazyColumn
                    }
                    item {
                        BlogReactionPanel(
                            snapshot = reactions,
                            busy = reactionBusy,
                            message = reactionMessage,
                            ownerUid = current.ownerUid,
                            viewerUid = GlobalData.currentUid,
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
                YamiboDialogTextButton(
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
internal fun BlogDetailInlineTitle(
    title: String,
    category: String,
    visibility: String,
    modifier: Modifier = Modifier
) {
    val titleColor = MaterialTheme.colorScheme.onBackground
    val titleStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold
    )
    if (category.isBlank() && visibility.isBlank()) {
        Text(title, modifier.fillMaxWidth(), color = titleColor, style = titleStyle)
        return
    }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scheme = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val labelStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 12.sp, lineHeight = 16.sp)
        val inline = linkedMapOf<String, InlineTextContent>()
        fun badge(id: String, label: String, locked: Boolean) {
            if (label.isBlank()) return
            val padding = 7.dp
            val extraWidth = with(density) {
                2 * padding.roundToPx() + if (locked) 12.sp.roundToPx() + 3.sp.roundToPx() else 0
            }
            val labelSize = measurer.measure(
                AnnotatedString(label), style = labelStyle,
                constraints = Constraints(maxWidth = (constraints.maxWidth - extraWidth).coerceAtLeast(0))
            ).size
            val background = if (locked) scheme.tertiaryContainer else scheme.primaryContainer
            val foreground = if (locked) scheme.onTertiaryContainer else scheme.onPrimaryContainer
            inline[id] = InlineTextContent(
                placeholder = Placeholder(
                    width = with(density) { (labelSize.width + extraWidth).toSp() },
                    height = with(density) { (labelSize.height + 6.sp.roundToPx()).toSp() },
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(6.dp),
                    color = background,
                    border = BorderStroke(1.dp, scheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = padding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (locked) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = foreground,
                                modifier = Modifier.size(with(density) { 12.sp.toDp() })
                            )
                            Spacer(Modifier.width(with(density) { 3.sp.toDp() }))
                        }
                        Text(
                            text = label,
                            color = foreground,
                            style = labelStyle
                        )
                    }
                }
            }
        }
        badge("visibility", visibility, locked = true)
        badge("category", category, locked = false)
        val annotated = buildAnnotatedString {
            if (visibility.isNotBlank()) {
                appendInlineContent("visibility", "［" + visibility + "］")
                append(" ")
            }
            if (category.isNotBlank()) {
                appendInlineContent("category", "［" + category + "］")
                append(" ")
            }
            append(title)
        }
        // 多行标签需要由占位符撑开所在行，避免固定行高压住相邻标签。
        Text(
            annotated, inlineContent = inline, color = titleColor,
            style = titleStyle.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
        )
    }
}

@Composable
internal fun BlogDetailHeader(
    detail: org.shirakawatyu.yamibo.novel.bean.space.BlogDetail,
    onOpenAuthor: () -> Unit
) {
    Column {
        BlogDetailInlineTitle(detail.title, detail.category, detail.visibilityText)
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
                modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    detail.authorName,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(detail.time, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ForumThreadMetric(detail.viewCount.ifBlank { "0" }, ForumMetric.Views)
                ForumThreadMetric(detail.comments.size.toString(), ForumMetric.Comments)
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

@Composable
internal fun BlogReactionPanel(
    snapshot: BlogReactionSnapshot?,
    busy: Boolean,
    message: String?,
    ownerUid: String,
    viewerUid: String,
    onReact: (String) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    AccountListCard {
        val reactors = snapshot?.reactors.orEmpty()
        val ownBlog = ownerUid == viewerUid
        val hasReacted = snapshot?.hasReacted(viewerUid) == true
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (reactors.isEmpty()) 12.dp else 0.dp)) {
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
                                enabled = !ownBlog && !hasReacted && !busy,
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
                ownBlog || hasReacted -> Text(
                    localizedUiText(if (ownBlog) "自己的日志仅可查看表态" else "你已表态"),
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
            if (reactors.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                BlogReactorList(reactors, onOpenProfile)
            }
        }
    }
}

private const val BLOG_REACTOR_PREVIEW_ROWS = 3
private object BlogReactorToggleSlot

@Composable
internal fun BlogReactorList(reactors: List<BlogReactor>, onOpenProfile: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val gap = 8.dp.roundToPx()
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val rows = mutableListOf<Pair<Int, List<Placeable>>>()
        var row = mutableListOf<Placeable>()
        var rowWidth = 0
        var rowHeight = 0
        for ((index, reactor) in reactors.withIndex()) {
            val badge = subcompose(index) { BlogReactorBadge(reactor, onOpenProfile) }
                .single().measure(loose)
            if (row.isNotEmpty() && rowWidth + gap + badge.width > loose.maxWidth) {
                rows.add(rowHeight to row)
                row = mutableListOf()
                rowWidth = 0
                rowHeight = 0
                if (!expanded && rows.size == BLOG_REACTOR_PREVIEW_ROWS) break
            }
            rowWidth += (if (row.isEmpty()) 0 else gap) + badge.width
            rowHeight = maxOf(rowHeight, badge.height)
            row.add(badge)
        }
        if (row.isNotEmpty()) rows.add(rowHeight to row)
        val collapsedHasMore = rows.sumOf { it.second.size } < reactors.size
        val toggle = if (collapsedHasMore || (expanded && rows.size > BLOG_REACTOR_PREVIEW_ROWS)) {
            subcompose(BlogReactorToggleSlot) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(localizedUiText(if (expanded) "收起" else "查看全部"))
                }
            }.single().measure(loose)
        } else null
        val rowsHeight = rows.sumOf { it.first } + gap * (rows.size - 1).coerceAtLeast(0)
        val height = constraints.constrainHeight(rowsHeight + (toggle?.height ?: 12.dp.roundToPx()))
        layout(constraints.maxWidth, height) {
            var y = 0
            for ((height, badges) in rows) {
                var x = 0
                for (badge in badges) {
                    badge.placeRelative(x, y + (height - badge.height) / 2)
                    x += badge.width + gap
                }
                y += height + gap
            }
            toggle?.placeRelative((constraints.maxWidth - toggle.width) / 2, rowsHeight)
        }
    }
}

@Composable
private fun BlogReactorBadge(reactor: BlogReactor, onOpenProfile: (String) -> Unit) {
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

internal data class BlogCommentEditorRequest(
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
internal fun BlogCommentEditorDialog(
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
        initialText = if (request.edit) request.comment?.let { forumSmileyEditorText(it.content, it.contentImages) }.orEmpty() else "",
        showForumSmilies = true,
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
