package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

@Composable
internal fun YamiboDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(max = 280.dp).width(IntrinsicSize.Max),
        offset = offset,
        shape = RoundedCornerShape(12.dp),
        containerColor = yamiboDialogContainerColor(),
        tonalElevation = 0.dp,
        border = yamiboDialogBorder(),
        content = content
    )
}

@Composable
internal fun YamiboDropdownItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp),
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val color = MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalContentColor provides if (enabled) color else color.copy(alpha = 0.38f)) {
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                    .padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                leadingIcon?.let {
                    it()
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterStart) { text() }
            }
        }
    }
}
