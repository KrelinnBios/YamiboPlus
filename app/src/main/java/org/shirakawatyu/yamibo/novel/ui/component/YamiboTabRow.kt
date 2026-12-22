package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabPosition
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.LocalLanguageMode

/**
 * 统一页签栏（参考 NeoDBLite 浅/深色层次）：
 * 使用 surface 底色搭配高对比 primary 指示线与选中文字，避免彩色顶栏上主色下划线不可见。
 */
@Composable
internal fun YamiboTabRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    scrollable: Boolean = false,
    edgePadding: Dp = 12.dp,
    verbatimLabels: Set<String> = emptySet(),
    compact: Boolean = false,
    unreadIndices: Set<Int> = emptySet()
) {
    if (labels.isEmpty()) return
    val safeIndex = selectedIndex.coerceIn(0, labels.lastIndex)
    val languageMode = LocalLanguageMode.current
    val containerColor = MaterialTheme.colorScheme.surface
    val selectedColor = MaterialTheme.colorScheme.primary
    val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant

    val indicatorSlot: @Composable (List<TabPosition>) -> Unit = { tabPositions ->
        if (safeIndex in tabPositions.indices) {
            TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(tabPositions[safeIndex]),
                height = 3.dp,
                color = selectedColor
            )
        }
    }
    val dividerSlot: @Composable () -> Unit = {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    }
    val tabsSlot: @Composable () -> Unit = {
        labels.forEachIndexed { index, rawLabel ->
            val selected = index == safeIndex
            val verbatim = rawLabel in verbatimLabels
            val displayLabel = remember(languageMode, rawLabel, verbatim) {
                if (verbatim) rawLabel else LanguageModeUtil.displayText(rawLabel)
            }
            val label: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = displayLabel,
                        modifier = if (compact) Modifier.padding(horizontal = 2.dp) else Modifier,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = if (compact) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (index in unreadIndices) {
                        Spacer(Modifier.width(6.dp))
                        UnreadMessageDot()
                    }
                }
            }
            if (compact) {
                Tab(
                    selected = selected,
                    onClick = { onSelect(index) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    selectedContentColor = selectedColor,
                    unselectedContentColor = unselectedColor
                ) { label() }
            } else Tab(
                selected = selected,
                onClick = { onSelect(index) },
                selectedContentColor = selectedColor,
                unselectedContentColor = unselectedColor,
                text = label
            )
        }
    }

    if (scrollable) {
        ScrollableTabRow(
            selectedTabIndex = safeIndex,
            containerColor = containerColor,
            contentColor = selectedColor,
            edgePadding = edgePadding,
            indicator = indicatorSlot,
            divider = dividerSlot,
            tabs = tabsSlot
        )
    } else {
        TabRow(
            selectedTabIndex = safeIndex,
            containerColor = containerColor,
            contentColor = selectedColor,
            indicator = indicatorSlot,
            divider = dividerSlot,
            tabs = tabsSlot
        )
    }
}

@Composable
internal fun UnreadMessageDot() {
    val label = LanguageModeUtil.displayText("未读")
    Surface(
        modifier = Modifier.size(8.dp).semantics { contentDescription = label },
        shape = CircleShape,
        color = org.shirakawatyu.yamibo.novel.ui.theme.UnreadBadgeColor
    ) {}
}
