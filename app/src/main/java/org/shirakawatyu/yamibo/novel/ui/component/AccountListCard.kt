package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal object AccountListCardSpacing {
    val Edge = 12.dp
    val Gap = 8.dp
    val ContentHorizontal = 14.dp
    val ContentVertical = 12.dp
}

@Composable
internal fun AccountListCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) scheme.secondaryContainer.copy(alpha = 0.52f) else containerColor,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        content = content
    )
}
