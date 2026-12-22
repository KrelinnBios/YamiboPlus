package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun YamiboManagementCapsule(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(50),
        color = colors.surface,
        shadowElevation = 3.dp,
        border = BorderStroke(2.dp, colors.primary.copy(alpha = 0.4f)),
        content = content
    )
}

/** CJK glyphs sit slightly below the font line box; preserve the hit box and center the visible ink. */
internal fun Modifier.yamiboCapsuleLabelAlignment(): Modifier = offset(y = (-1).dp)
