package org.shirakawatyu.yamibo.novel.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.DarkThemeColors
import org.shirakawatyu.yamibo.novel.util.LocalLanguageMode

private val LightColorScheme = lightColorScheme(
    primary = RedLight,
    onPrimary = YellowLightLight,
    primaryContainer = YamiboColors.onSurface,
    onPrimaryContainer = RedLight,
    secondary = YamiboColors.secondary,
    onSecondary = YamiboColors.onSecondary,
    secondaryContainer = YellowLightDark,
    onSecondaryContainer = RedLight,
    tertiary = YellowLightLight,
    onTertiary = RedLight,
    tertiaryContainer = YamiboColors.onSurface,
    onTertiaryContainer = RedLight,
    background = YellowLightDark,
    onBackground = RedLight,
    surface = YellowLightLight,
    onSurface = RedLight,
    surfaceVariant = YamiboColors.onSurface,
    onSurfaceVariant = RedLight,
    outline = YamiboColors.secondary.copy(alpha = 0.55f),
    outlineVariant = RedLight.copy(alpha = 0.18f),
    inverseSurface = RedLight,
    inverseOnSurface = YellowLightLight,
    inversePrimary = YamiboColors.onSecondary,
    surfaceTint = RedLight
)

@Composable
fun _300文学Theme(
    content: @Composable () -> Unit
) {
    val preference by GlobalData.themePreference.collectAsState()
    val languageMode by GlobalData.languageMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val appTheme = remember(preference, systemDark) {
        preference.resolve(systemDark)
    }
    val colorScheme = remember(appTheme, preference.pureBlack) {
        appTheme.effectiveScheme(preference.pureBlack)
    }
    val componentColors = remember(colorScheme) {
        yamiboComponentColors(colorScheme)
    }
    val view = LocalView.current
    LaunchedEffect(appTheme, colorScheme, componentColors.topBarContainer, view) {
        if (GlobalData.appTheme.value != appTheme) {
            GlobalData.appTheme.value = appTheme
        }
        if (GlobalData.isDarkMode.value != appTheme.isDark) {
            GlobalData.isDarkMode.value = appTheme.isDark
        }
        if (!view.isInEditMode) {
            val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = colorScheme.background.toArgb()
            val lightStatusIcons = componentColors.topBarContainer.luminance() > 0.5f
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightStatusIcons
                isAppearanceLightNavigationBars = !appTheme.isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalYamiboComponentColors provides componentColors,
        LocalLanguageMode provides languageMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

/**
 * 阅读器浅色模式
 */
private val ReaderLightColorScheme = lightColorScheme(
    primary = RedLight,
    onPrimary = YellowLightLight,
    primaryContainer = YamiboColors.onSurface,
    onPrimaryContainer = RedLight,
    secondary = YamiboColors.secondary,
    onSecondary = YamiboColors.onSecondary,
    secondaryContainer = YellowLightDark,
    onSecondaryContainer = RedLight,
    tertiary = YellowLightLight,
    onTertiary = RedLight,
    tertiaryContainer = YamiboColors.onSurface,
    onTertiaryContainer = RedLight,
    background = YellowLightDark,
    onBackground = Color.Black,
    surface = YellowLightLight,
    onSurface = RedLight,
    surfaceVariant = YellowLightLight,
    onSurfaceVariant = RedLight,
    outline = YamiboColors.secondary.copy(alpha = 0.55f),
    outlineVariant = RedLight.copy(alpha = 0.18f),
    inverseSurface = RedLight,
    inverseOnSurface = YellowLightLight,
    inversePrimary = YamiboColors.onSecondary,
    surfaceTint = RedLight
)

/**
 * 应用于阅读器页面的专用主题
 * */
@Composable
fun ReaderTheme(
    content: @Composable () -> Unit
) {
    val preference by GlobalData.themePreference.collectAsState()
    val languageMode by GlobalData.languageMode.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val appTheme = remember(preference, systemDark) {
        preference.resolve(systemDark)
    }
    val colorScheme = remember(appTheme, preference.pureBlack) {
        appTheme.effectiveScheme(preference.pureBlack)
    }
    val componentColors = remember(colorScheme) {
        yamiboComponentColors(colorScheme)
    }
    CompositionLocalProvider(LocalYamiboComponentColors provides componentColors) {
        MaterialTheme(
            // 阅读器沿用应用当前主题，避免正文、顶部工具栏和底部控制面板
            // 仍固定使用经典米黄色/蓝黑色。
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
