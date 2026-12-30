package org.shirakawatyu.yamibo.novel.ui.widget.reader

import android.content.ClipData
import android.graphics.Bitmap
import android.graphics.Typeface
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import org.shirakawatyu.yamibo.novel.bean.Content
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.constant.RequestConfig
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToast
import org.shirakawatyu.yamibo.novel.util.localizedUiText
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.util.reader.ValueUtil // [NEW] Import ValueUtil

@Composable
internal fun Modifier.readerTitleCopy(title: String, onClick: (() -> Unit)? = null): Modifier {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val label = localizedUiText("复制作品名")
    val copied = localizedUiText("已复制")
    val copyTitle: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, title)))
            YamiboToast.show(message = copied)
        }
    }
    if (onClick != null) return combinedClickable(
        onClick = onClick,
        onLongClickLabel = label.takeIf { title.isNotBlank() },
        onLongClick = copyTitle.takeIf { title.isNotBlank() }
    )
    if (title.isBlank()) return this
    // 小说页脚的轻触和横滑由翻页器处理，只在长按成立后消费手势。
    return semantics { onLongClick(label) { copyTitle(); true } }
        .pointerInput(title, clipboard, label) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                copyTitle()
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
}

@Composable
fun ContentViewer(
    data: Content,
    padding: Dp = 16.dp,
    lineHeight: TextUnit = 43.sp,
    fontSize: TextUnit = 24.sp,
    letterSpacing: TextUnit = 2.sp,
    currentPage: Int,
    pageCount: Int,
    nightMode: Boolean,
    backgroundColor: Color,
    isVerticalMode: Boolean = false,
    onRefresh: () -> Unit = {},
    bookTitle: String = "",
    inkColor: Color = MaterialTheme.colorScheme.onBackground,
    metaColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    typeface: Typeface = Typeface.DEFAULT
) {
    // 顶部章节标题的固定高度
    val chapterTitleHeight = 24.dp
    val cookie by GlobalData.cookieFlow.collectAsState(initial = "")

    // 竖屏模式
    if (isVerticalMode) {
        if (data.type == ContentType.IMG) {
            // 竖屏图片
            val imageRequestBuilder = ImageRequest.Builder(LocalContext.current)
                .data(data.data)
                .crossfade(true)
                .addHeader("User-Agent", RequestConfig.UA)
                .bitmapConfig(Bitmap.Config.RGB_565)

            ForumImageSessionPolicy.applyImageRequestPolicy(
                imageRequestBuilder, data.data, cookie,
                ForumImageSessionPolicy.accountCacheScope(cookie = cookie)
            )

            SubcomposeAsyncImage(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                model = imageRequestBuilder.build(),
                onError = {
                    it.result.throwable.printStackTrace()
                    Log.e("SubcomposeAsyncImage", data.data)
                },
                error = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            "Image failed to load",
                            modifier = Modifier.size(48.dp),
                            tint = metaColor
                        )
                        Text(
                            "图片加载失败",
                            fontSize = 14.sp,
                            color = metaColor
                        )
                    }
                },
                contentDescription = "Image Content",
                loading = { NovelImageLoadingIndicator() })
        } else if (data.type == ContentType.TEXT) {
            // [竖屏文本行]
            if (data.chapterTitle == "footer" && data.data.contains("正在加载下一页") || data.data == "刷新本页内容") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("刷新本页内容")
                    }
                }
            } else if (data.data.isEmpty()) {
                Spacer(modifier = Modifier.height(ValueUtil.spToDp(lineHeight) / 3))
            } else {
                // 正常的文本行
                JustifiedText(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ValueUtil.spToDp(lineHeight)),
                    text = data.data,
                    lineHeight = lineHeight,
                    fontSize = fontSize,
                    letterSpacing = letterSpacing,
                    color = inkColor,
                    isVerticalMode = true,
                    typeface = typeface,
                    isParagraphEnd = data.isParagraphEnd
                )
            }
        }
    } else {
        // 横屏翻页
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor)
        ) {

            // 章节标题
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chapterTitleHeight)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 章节标题（左侧）
                data.chapterTitle?.takeIf { it.isNotBlank() && it != "footer" }?.let { title ->
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        color = metaColor.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .padding(start = 1.dp, top = 4.dp, end = 4.dp),
                        textAlign = TextAlign.Start
                    )
                }
            }


            // 正文内容
            if (data.type == ContentType.IMG) {
                val imageRequestBuilder = ImageRequest.Builder(LocalContext.current)
                    .data(data.data)
                    .crossfade(true)
                    .addHeader("User-Agent", RequestConfig.UA)
                    .bitmapConfig(Bitmap.Config.RGB_565)

                ForumImageSessionPolicy.applyImageRequestPolicy(
                    imageRequestBuilder, data.data, cookie,
                    ForumImageSessionPolicy.accountCacheScope(cookie = cookie)
                )

                SubcomposeAsyncImage(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = padding),
                    model = imageRequestBuilder.build(),
                    onError = {
                        it.result.throwable.printStackTrace()
                        Log.e("SubcomposeAsyncImage", data.data)
                    },
                    error = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                "Image failed to load",
                                modifier = Modifier.size(48.dp),
                                tint = metaColor
                            )
                            Text(
                                "图片加载失败",
                                fontSize = 14.sp,
                                color = metaColor
                            )
                        }
                    },
                    contentDescription = "Image Content",
                    loading = { NovelImageLoadingIndicator() })
            } else if (data.type == ContentType.TEXT) {
                if (data.chapterTitle == "footer" && data.data.contains("正在加载下一页") || data.data == "刷新本页内容") {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = padding),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("刷新本页内容")
                        }
                    }
                } else {
                    JustifiedText(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = padding),
                        text = data.data,
                        lineHeight = lineHeight,
                        fontSize = fontSize,
                        letterSpacing = letterSpacing,
                        color = inkColor,
                        isVerticalMode = false,
                        typeface = typeface
                    )
                }
            }

            // 底部：作品名和页码
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 1.dp, bottom = 7.dp)
                    .height(87.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // 书籍标题
                if (bookTitle.isNotBlank()) {
                    Text(
                        text = bookTitle,
                        fontSize = 10.sp,
                        color = metaColor.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .readerTitleCopy(bookTitle)
                            .padding(start = 1.dp, end = 4.dp),
                        textAlign = TextAlign.Start
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // 右侧显示页码
                Text(
                    text = "${currentPage}/${pageCount}",
                    fontSize = 12.sp,
                    color = metaColor.copy(alpha = 0.9f),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun NovelImageLoadingIndicator() {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 2.5.dp
        )
    }
}
