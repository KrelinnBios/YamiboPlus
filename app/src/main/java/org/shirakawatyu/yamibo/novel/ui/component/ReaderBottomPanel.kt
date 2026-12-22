package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import org.shirakawatyu.yamibo.novel.util.localizedUiText

/** Floating reading controls and bottom-attached detailed settings share the same theme. */
@Composable
internal fun ReaderBottomPanel(
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    content: @Composable () -> Unit
) {
    val placement = if (floating) {
        Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
    } else {
        Modifier
    }
    Surface(
        modifier = modifier.then(placement).fillMaxWidth().pointerInput(Unit) { detectTapGestures {} },
        shape = if (floating) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        color = yamiboDialogContainerColor().copy(alpha = if (floating) 0.96f else 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp
    ) {
        Box(Modifier.fillMaxWidth().then(if (floating) Modifier else Modifier.navigationBarsPadding())) {
            content()
        }
    }
}

@Composable
internal fun ReaderCatalogButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.List,
            contentDescription = localizedUiText("目录"),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun ReaderSettingsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = localizedUiText("设置"),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}
