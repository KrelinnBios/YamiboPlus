package org.shirakawatyu.yamibo.novel.ui.component

import org.shirakawatyu.yamibo.novel.ui.theme.yamiboDangerColor
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboOutlinedInputColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * 回复、点评与评论共用的原生编辑弹窗。
 *
 * 业务页面只提供文案和长度规则；容器、输入框、计数、表情与操作按钮保持一致。
 */
@Composable
fun YamiboTextEditorDialog(
    title: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initialText: String = "",
    onTextChange: (String) -> Unit = {},
    draftKey: Any = title,
    onDiscard: (() -> Unit)? = null,
    subtitle: String? = null,
    busy: Boolean = false,
    minimumLength: Int = 1,
    maximumLength: Int? = null,
    minLines: Int = 4,
    maxLines: Int = 9,
    showForumSmilies: Boolean = false,
    confirmEnabled: Boolean = true,
    inputVisible: Boolean = true,
    showCancelAction: Boolean = true,
    onPickImages: (() -> Unit)? = null,
    beforeInput: (@Composable ((String) -> Unit) -> Unit)? = null
) {
    var value by remember(draftKey) {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(initialText.length)
            )
        )
    }
    var showSmilies by remember(draftKey) { mutableStateOf(false) }
    val trimmedLength = value.text.trim().length
    val withinMaximum = maximumLength == null || value.text.length <= maximumLength
    val canConfirm = inputVisible && confirmEnabled && !busy && trimmedLength >= minimumLength && withinMaximum
    val countText = when {
        maximumLength != null -> trimmedLength.toString() + " / " + maximumLength
        minimumLength > 1 && trimmedLength >= minimumLength -> ""
        minimumLength > 1 -> trimmedLength.toString() + " / 至少 " + minimumLength + " 字"
        else -> trimmedLength.toString() + " 字"
    }
    val countColor = if (
        value.text.isNotBlank() && (trimmedLength < minimumLength || !withinMaximum)
    ) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !busy,
            dismissOnClickOutside = !busy
        )
    ) {
        YamiboDialogSurface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.92f)
                .imePadding()
        ) {
            Column(
                // The header's 48dp icon hit box already adds visual top space.
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 17.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.offset(x = 16.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    subtitle?.takeIf(String::isNotBlank)?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    beforeInput?.invoke { text ->
                        value = TextFieldValue(text, TextRange(text.length))
                        onTextChange(text)
                    }
                    if (inputVisible) {
                        val interactionSource = remember { MutableInteractionSource() }
                        val fieldColors = yamiboOutlinedInputColors()
                        val fieldShape = RoundedCornerShape(16.dp)
                        BasicTextField(
                            value = value,
                            onValueChange = { next ->
                                if (maximumLength == null || next.text.length <= maximumLength) {
                                    value = next
                                    onTextChange(next.text)
                                }
                            },
                            enabled = !busy,
                            minLines = minLines,
                            maxLines = maxLines,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (busy) 0.38f else 1f)
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            interactionSource = interactionSource,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 108.dp, max = 320.dp),
                            decorationBox = { innerTextField ->
                                OutlinedTextFieldDefaults.DecorationBox(
                                    value = value.text,
                                    innerTextField = {
                                        Column(Modifier.fillMaxWidth()) {
                                            Box(Modifier.weight(1f, fill = false)) { innerTextField() }
                                            Text(
                                                text = countText,
                                                modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                                                color = countColor,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    },
                                    enabled = !busy,
                                    singleLine = false,
                                    visualTransformation = VisualTransformation.None,
                                    interactionSource = interactionSource,
                                    placeholder = { Text(placeholder) },
                                    colors = fieldColors,
                                    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 10.dp),
                                    container = {
                                        OutlinedTextFieldDefaults.Container(
                                            enabled = !busy,
                                            isError = false,
                                            interactionSource = interactionSource,
                                            colors = fieldColors,
                                            shape = fieldShape
                                        )
                                    }
                                )
                            }
                        )
                        if (showForumSmilies && showSmilies) {
                            ForumSmileyGrid(
                                enabled = !busy,
                                onSelect = { token ->
                                    val start = value.selection.min
                                    val end = value.selection.max
                                    val newLength = value.text.length - (end - start) + token.length
                                    if (maximumLength == null || newLength <= maximumLength) {
                                        val newText = value.text.replaceRange(start, end, token)
                                        value = TextFieldValue(
                                            text = newText,
                                            selection = TextRange(start + token.length)
                                        )
                                        onTextChange(newText)
                                    }
                                }
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showForumSmilies) {
                        IconButton(enabled = !busy, onClick = { showSmilies = !showSmilies },
                            modifier = if (onPickImages != null) Modifier.offset(x = (-12).dp).size(42.dp)
                            else Modifier.offset(x = (-15).dp)) {
                            Icon(
                                Icons.Outlined.SentimentSatisfied,
                                contentDescription = if (showSmilies) "收起表情" else "论坛表情",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (onPickImages != null) {
                        IconButton(enabled = !busy, onClick = onPickImages, modifier = Modifier.offset(x = (-12).dp).size(42.dp)) {
                            Icon(Icons.Default.Image, contentDescription = "添加图片",
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (inputVisible && onDiscard != null && value.text.isNotEmpty()) {
                        TextButton(
                            colors = ButtonDefaults.textButtonColors(contentColor = yamiboDangerColor()),
                            enabled = !busy,
                            onClick = {
                                value = TextFieldValue("")
                                onTextChange("")
                                onDiscard()
                            }
                        ) {
                            Text("清空")
                        }
                    }
                    if (showCancelAction) {
                        TextButton(enabled = !busy, onClick = onDismiss) {
                            Text("取消")
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        enabled = canConfirm,
                        onClick = {
                            if (!busy) onConfirm(value.text.trim())
                        },
                        shape = RoundedCornerShape(50)
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(7.dp))
                            Text("提交中")
                        } else {
                            Text(confirmLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForumSmileyGrid(
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("forum-smiley-grid")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (1..30).chunked(10).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row.forEach { id ->
                        Box(
                            modifier = Modifier.weight(1f).aspectRatio(1f)
                                .clickable(enabled = enabled) { onSelect("[em:" + id + ":]") },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(
                                        "https://bbs.yamibo.com/static/image/smiley/comcom/" +
                                            id + ".gif"
                                    )
                                    .crossfade(false)
                                    .build(),
                                contentDescription = "论坛表情 " + id,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
