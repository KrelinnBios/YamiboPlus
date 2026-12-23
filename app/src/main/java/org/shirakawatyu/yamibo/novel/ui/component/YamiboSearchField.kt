package org.shirakawatyu.yamibo.novel.ui.component

import org.shirakawatyu.yamibo.novel.ui.theme.yamiboInputContainerColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboFocusBorderColor
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@Composable
internal fun SearchResultCount(count: Int, pageOnly: Boolean = false) {
    Text(
        text = localizedUiText(if (pageOnly) "本页 ${count} 项" else "${count} 项"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 8.dp, end = 4.dp)
    )
}

@Composable
internal fun YamiboSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    submitFromIcon: Boolean = false,
    surroundingColor: Color = MaterialTheme.colorScheme.background,
    resultCount: Int? = null,
    resultCountIsPageOnly: Boolean = false,
    focusRequester: FocusRequester? = null,
    trailingActions: @Composable RowScope.() -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    // IME callbacks may outlive the composition which created the input connection.
    val latestSubmit by rememberUpdatedState(onSubmit)
    val colors = MaterialTheme.colorScheme
    val focusColor = yamiboFocusBorderColor()
    val focusLuminance = focusColor.luminance()
    val backgroundLuminance = surroundingColor.luminance()
    val focusContrast = (maxOf(focusLuminance, backgroundLuminance) + 0.05f) /
        (minOf(focusLuminance, backgroundLuminance) + 0.05f)
    val highlightBorder = focused && focusContrast >= 3f
    val textStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp)
    Surface(
        modifier = modifier.fillMaxWidth().height(46.dp),
        shape = RoundedCornerShape(12.dp),
        color = yamiboInputContainerColor(),
        border = BorderStroke(
            if (highlightBorder) 2.dp else 1.dp,
            if (highlightBorder) focusColor else colors.outline
        )
    ) {
        Row(
            Modifier.fillMaxSize().padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (submitFromIcon) {
                IconButton(
                    onClick = { latestSubmit() },
                    enabled = enabled && value.isNotBlank(),
                    modifier = Modifier.size(width = 40.dp, height = 44.dp)
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = localizedUiText("搜索"),
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
                Icon(
                    Icons.Default.Search, contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = textStyle.copy(color = colors.onSurface),
                cursorBrush = SolidColor(focusColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { latestSubmit() },
                    onDone = { latestSubmit() },
                    onGo = { latestSubmit() }
                ),
                modifier = Modifier.weight(1f)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = placeholder },
                decorationBox = { innerTextField ->
                    Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = textStyle
                            )
                        }
                        innerTextField()
                    }
                }
            )
            resultCount?.let { SearchResultCount(it, pageOnly = resultCountIsPageOnly) }
            if (value.isNotBlank()) {
                IconButton(onClick = onClear, enabled = enabled, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = localizedUiText("清除搜索"),
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            trailingActions()
        }
    }
}
