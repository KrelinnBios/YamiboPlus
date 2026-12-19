package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp

@Composable
internal fun forumListTitleStyle() =
    MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp)
