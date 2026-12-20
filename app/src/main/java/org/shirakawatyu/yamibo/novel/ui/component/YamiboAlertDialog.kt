package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.DialogProperties

val YamiboDialogShape: Shape = RoundedCornerShape(28.dp)

@Composable
internal fun yamiboDialogBorder(): BorderStroke? {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background == Color.Black && scheme.surfaceContainerHigh == Color.Black) {
        BorderStroke(1.dp, scheme.outlineVariant)
    } else {
        null
    }
}

@Composable
fun yamiboDialogContainerColor(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background.luminance() < 0.5f) {
        scheme.surfaceContainerHigh
    } else {
        scheme.surface
    }
}

/** 用于输入框、菜单等需要自定义内容的弹窗容器。 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun YamiboDialogSurface(
    modifier: Modifier = Modifier,
    tonalElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = YamiboDialogShape,
        color = yamiboDialogContainerColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Do not tint the background differently from standard alerts.
        tonalElevation = 0.dp,
        border = yamiboDialogBorder(),
        content = content
    )
}

/**
 * 应用统一的标准弹窗：浅色主题使用浅色 surface，标题和操作统一跟随主题主色。
 * 旧调用保留了部分 Material AlertDialog 颜色参数，这里有意忽略它们，避免各页面重新分叉。
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YamiboAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    containerColor: Color? = null,
    iconContentColor: Color? = null,
    titleContentColor: Color? = null,
    textContentColor: Color? = null,
    shape: Shape? = null,
    tonalElevation: Dp? = null
) {
    val scheme = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        YamiboDialogSurface(modifier.widthIn(min = 280.dp, max = 560.dp)) {
            Column(Modifier.padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 6.dp)) {
                CompositionLocalProvider(LocalContentColor provides scheme.primary) {
                    if (icon != null) {
                        Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp)) { icon() }
                    }
                    if (title != null) {
                        val alignment = if (icon == null) Alignment.Start else Alignment.CenterHorizontally
                        Box(Modifier.align(alignment).padding(bottom = 16.dp)) {
                            ProvideTextStyle(MaterialTheme.typography.headlineSmall, title)
                        }
                    }
                }
                if (text != null) {
                    Box(Modifier.weight(1f, fill = false).padding(bottom = 12.dp)) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                    }
                }
                FlowRow(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
