package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.shirakawatyu.yamibo.novel.util.localizedUiText

internal enum class ForumMetric { Views, Replies, Comments }

@Composable
internal fun ForumThreadMetric(
    count: String,
    metric: ForumMetric,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val views = metric == ForumMetric.Views
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (views) Icons.Outlined.Visibility else Icons.Outlined.ChatBubbleOutline,
            contentDescription = localizedUiText(
                when (metric) {
                    ForumMetric.Views -> "浏览次数"
                    ForumMetric.Replies -> "回复数"
                    ForumMetric.Comments -> "评论数"
                }
            ),
            tint = color,
            modifier = Modifier.size(14.dp)
        )
        Text(count, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
