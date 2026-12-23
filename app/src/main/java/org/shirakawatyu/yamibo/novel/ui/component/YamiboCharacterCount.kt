package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.shirakawatyu.yamibo.novel.util.localizedUiText

/** A live counter for writing fields; minimum and maximum limits remain enforced by their editor. */
@Composable
internal fun YamiboCharacterCount(
    text: String,
    modifier: Modifier = Modifier,
    minimumLength: Int = 0,
    maximumLength: Int? = null
) {
    val length = text.trim().length
    val invalid = (minimumLength > 1 && length < minimumLength) ||
        (maximumLength != null && text.length > maximumLength)
    Text(
        text = localizedUiText("$length 字"),
        modifier = modifier,
        color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
internal fun YamiboCharacterCountRow(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        YamiboCharacterCount(text)
    }
}
