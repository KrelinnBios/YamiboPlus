package org.shirakawatyu.yamibo.novel.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs

internal val UnreadBadgeColor = Color(0xFFFF3B30)

data class YamiboComponentColors(
    val topBarContainer: Color,
    val topBarContent: Color,
    val contentBackground: Color,
    val baseRow: Color,
    val alternateRow: Color,
    val bottomBarContainer: Color,
    val destructiveIcon: Color
)

fun yamiboComponentColors(scheme: ColorScheme): YamiboComponentColors {
    val isDark = scheme.background.luminance() < 0.5f
    val topBar = if (isDark) scheme.primaryContainer else scheme.primary
    return YamiboComponentColors(
        topBarContainer = topBar,
        topBarContent = if (isDark) scheme.onPrimaryContainer else scheme.onPrimary,
        contentBackground = scheme.background,
        baseRow = scheme.surfaceContainerLow,
        alternateRow = scheme.surfaceContainerHigh,
        bottomBarContainer = if (isDark) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        destructiveIcon = yamiboTopBarDangerColor(scheme, topBar)
    )
}

private fun contrastRatio(a: Color, b: Color): Float {
    val low = minOf(a.luminance(), b.luminance())
    val high = maxOf(a.luminance(), b.luminance())
    return (high + 0.05f) / (low + 0.05f)
}

internal fun bottomNavSelectionColors(scheme: ColorScheme, bar: Color): Pair<Color, Color> {
    val regular = scheme.primaryContainer
    val indicator = if (contrastRatio(regular, bar) >= 1.35f) regular else {
        val stronger = listOf(0.20f, 0.28f, 0.36f, 0.48f).map { lerp(bar, scheme.primary, it) }
        stronger.firstOrNull { contrastRatio(it, bar) >= 1.35f }
            ?: lerp(bar, scheme.onSurface, 0.44f).takeIf { contrastRatio(it, bar) >= 1.35f }
            ?: scheme.onSurface
    }
    val icon = listOf(scheme.primary, scheme.onPrimaryContainer, scheme.onSurface)
        .firstOrNull { contrastRatio(it, indicator) >= 3f }
        ?: if (contrastRatio(Color.Black, indicator) >= contrastRatio(Color.White, indicator)) Color.Black else Color.White
    return indicator to icon
}

internal data class PollOptionColors(
    val container: Color,
    val content: Color,
    val secondaryContent: Color,
    val border: Color?
)

internal fun pollOptionColors(
    scheme: ColorScheme,
    selected: Boolean,
    canVote: Boolean
): PollOptionColors {
    val unselectedContainer = scheme.surfaceVariant
    if (!canVote || !selected) {
        return PollOptionColors(
            container = unselectedContainer,
            content = scheme.onSurface,
            secondaryContent = scheme.onSurfaceVariant,
            border = if (canVote) scheme.outlineVariant else null
        )
    }

    fun pickContent(container: Color): Color =
        listOf(scheme.onPrimaryContainer, scheme.onSurface)
            .firstOrNull { contrastRatio(it, container) >= 4.5f }
            ?: if (contrastRatio(Color.Black, container) >= contrastRatio(Color.White, container)) {
                Color.Black
            } else {
                Color.White
            }

    val isDark = scheme.background.luminance() < 0.5f
    val selectedContainer = if (isDark) {
        val candidates = listOf(0.18f, 0.26f, 0.34f, 0.42f, 0.50f).map { fraction ->
            lerp(scheme.primaryContainer, scheme.primary, fraction)
        }
        candidates.firstOrNull { candidate ->
            contrastRatio(candidate, unselectedContainer) >= 1.28f &&
                contrastRatio(pickContent(candidate), candidate) >= 4.5f
        } ?: candidates.lastOrNull { candidate ->
            contrastRatio(pickContent(candidate), candidate) >= 4.5f
        } ?: candidates.first()
    } else {
        val primaryTinted = listOf(0.16f, 0.24f, 0.34f, 0.44f).map { fraction ->
            lerp(scheme.primaryContainer, scheme.primary, fraction)
        }
        primaryTinted.firstOrNull { candidate ->
            candidate.luminance() < unselectedContainer.luminance() &&
                contrastRatio(unselectedContainer, candidate) >= 1.25f &&
                contrastRatio(pickContent(candidate), candidate) >= 4.5f
        } ?: lerp(
            lerp(scheme.primaryContainer, scheme.primary, 0.32f),
            scheme.onPrimaryContainer,
            0.12f
        )
    }

    val content = pickContent(selectedContainer)
    return PollOptionColors(
        container = selectedContainer,
        content = content,
        secondaryContent = content.copy(alpha = 0.78f),
        border = scheme.primary
    )
}

internal val LocalYamiboComponentColors = compositionLocalOf<YamiboComponentColors?> { null }

@Composable
fun yamiboComponentColors(): YamiboComponentColors =
    LocalYamiboComponentColors.current ?: yamiboComponentColors(MaterialTheme.colorScheme)

/**
 * 弹窗/菜单里破坏性操作（删除、清空、移除等）统一使用的警示色。
 * 大部分主题直接复用主题自带 error（浅色 #BA1A1A / 深色 #FFB4AB），既醒目又贴合主题。
 * 但红色系主题（经典/绯红/樱粉/蜜橙/品红等）的 primary 本身就是红/橙/粉，色相与 error
 * 几乎重合——尤其深色下 primary 与 error 都是 #FFB4xx 的浅红，删除按钮会和普通按钮
 * 完全分不开。此时改用一个更深、更饱和的「信号红」：与主色拉开差距（看得出是危险操作），
 * 同时保持红色系暖调，贴合当前主题的明暗基调。
 */
fun yamiboDangerColor(scheme: ColorScheme): Color {
    val error = scheme.error
    val primaryHue = scheme.primary.rgbHueDegrees()
    val errorHue = error.rgbHueDegrees()
    // 主色或 error 是纯灰/黑白（如月白、墨黑）时没有色相概念，直接沿用 error。
    if (primaryHue < 0f || errorHue < 0f) return error
    // 主色与 error 色相距离足够大（蓝/绿/紫/黄等主题）时，error 本就醒目，直接沿用。
    if (hueDistanceDegrees(primaryHue, errorHue) >= 30f) return error
    // 红色系主题：深色下用偏深的饱和红、浅色下用更纯的深红，既区分主色又贴合暖调。
    val isDark = scheme.background.luminance() < 0.5f
    return if (isDark) Color(0xFFE5484D) else Color(0xFFC62828)
}

private fun yamiboTopBarDangerColor(scheme: ColorScheme, container: Color): Color {
    val candidates = listOf(
        yamiboDangerColor(scheme),
        Color(0xFFFF777A),
        Color(0xFFFFB4AB),
        Color(0xFF7B1013),
        Color(0xFFFFDAD6),
        Color(0xFF46000A)
    )
    return candidates.firstOrNull { contrastRatio(it, container) >= 3f }
        ?: candidates.maxBy { contrastRatio(it, container) }
}

@Composable
fun yamiboDangerColor(): Color = yamiboDangerColor(MaterialTheme.colorScheme)

internal fun Color.rgbHueDegrees(): Float {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    if (delta == 0f) return -1f
    var hue = when (max) {
        red -> ((green - blue) / delta) % 6f
        green -> ((blue - red) / delta) + 2f
        else -> ((red - green) / delta) + 4f
    } * 60f
    if (hue < 0f) hue += 360f
    return hue
}

private fun hueDistanceDegrees(a: Float, b: Float): Float {
    val diff = abs(a - b)
    return minOf(diff, 360f - diff)
}

/**
 * 聚焦态高亮色：直接复用主题高亮色（primary），避免在棕色 / 暖色系主题下
 * HSL 提亮导致色相漂移变红。聚焦描边本身通过加粗 + alpha 增强存在感。
 */
@Composable
fun yamiboFocusBorderColor(): Color = MaterialTheme.colorScheme.primary

/** The input fill stays the same when focus or enabled state changes. */
@Composable
internal fun yamiboInputContainerColor(): Color = MaterialTheme.colorScheme.surfaceContainerLow

@Composable
internal fun yamiboOutlinedInputColors(fill: Color = yamiboInputContainerColor()): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fill,
        unfocusedContainerColor = fill,
        disabledContainerColor = fill,
        errorContainerColor = fill,
        focusedBorderColor = yamiboFocusBorderColor(),
        unfocusedBorderColor = scheme.outlineVariant,
        disabledBorderColor = scheme.outlineVariant.copy(alpha = 0.5f),
        cursorColor = scheme.primary
    )
}

@Composable
fun yamiboSwitchColors(): SwitchColors {
    val colors = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = colors.onPrimary,
        checkedTrackColor = colors.primary,
        checkedBorderColor = colors.primary,
        uncheckedThumbColor = colors.onSurfaceVariant,
        uncheckedTrackColor = colors.surfaceVariant,
        uncheckedBorderColor = colors.outline,
        disabledCheckedThumbColor = colors.onPrimary.copy(alpha = 0.7f),
        disabledCheckedTrackColor = colors.primary.copy(alpha = 0.4f),
        disabledCheckedBorderColor = colors.primary.copy(alpha = 0.4f),
        disabledUncheckedThumbColor = colors.onSurfaceVariant.copy(alpha = 0.5f),
        disabledUncheckedTrackColor = colors.surfaceVariant.copy(alpha = 0.5f),
        disabledUncheckedBorderColor = colors.outline.copy(alpha = 0.5f)
    )
}

@Composable
fun yamiboSliderColors(): SliderColors {
    val colors = MaterialTheme.colorScheme
    return SliderDefaults.colors(
        thumbColor = colors.primary,
        activeTrackColor = colors.primary,
        activeTickColor = colors.onPrimary,
        inactiveTrackColor = colors.primary.copy(alpha = 0.24f),
        inactiveTickColor = colors.primary.copy(alpha = 0.65f),
        disabledThumbColor = colors.onSurface.copy(alpha = 0.38f),
        disabledActiveTrackColor = colors.onSurface.copy(alpha = 0.38f),
        disabledInactiveTrackColor = colors.onSurface.copy(alpha = 0.12f),
        disabledActiveTickColor = colors.surface,
        disabledInactiveTickColor = colors.onSurface.copy(alpha = 0.12f)
    )
}
