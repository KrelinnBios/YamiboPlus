package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.ui.platform.LocalContext
import org.shirakawatyu.yamibo.novel.util.reader.ReadingBrightness
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.component.AccountListCardSpacing
import org.shirakawatyu.yamibo.novel.ui.component.YamiboSlider
import org.shirakawatyu.yamibo.novel.ui.theme.InterfaceFontSize
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemeMode
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemePalette
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemePreference
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.SettingsUtil
import kotlin.math.roundToInt

@Composable
fun NativeThemePage(
    onBack: () -> Unit
) {
    val preference by GlobalData.themePreference.collectAsState()
    val interfaceFontSize by GlobalData.interfaceFontSize.collectAsState()
    val interfaceBrightness by ReadingBrightness.interfaceBrightness.collectAsState()
    val context = LocalContext.current
    val palette = preference.palette
    val mode = preference.mode
    val pureBlack = preference.pureBlack
    val systemDark = isSystemInDarkTheme()
    val componentColors = yamiboComponentColors()
    val paletteRows = remember { YamiboThemePalette.displayOrder.chunked(4) }

    // 纯白固定浅色（模式卡全部禁用）；纯黑默认深色（自动/浅色禁用，仅深色与纯黑可点）。
    val isWhiteFixed = palette == YamiboThemePalette.WHITE
    val isBlackFixed = palette == YamiboThemePalette.BLACK

    fun updateTheme(next: YamiboThemePreference) {
        if (next == preference) return
        val resolvedTheme = GlobalData.applyThemePreference(next, systemDark)
        SettingsUtil.saveAppearance(next, resolvedTheme, GlobalData.interfaceFontSize.value)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = componentColors.topBarContainer,
            contentColor = componentColors.topBarContent
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = componentColors.topBarContent
                    )
                }
                Text(
                    text = LanguageModeUtil.uiText("主题"),
                    modifier = Modifier.weight(1f),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = componentColors.topBarContent
                )
                
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = AccountListCardSpacing.Edge, vertical = 20.dp)
        ) {
            ThemeSectionTitle(
                icon = Icons.Default.BrightnessAuto,
                title = "主题模式"
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
            ) {
                ThemeModeCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.AutoMode,
                    label = "自动",
                    selected = mode == YamiboThemeMode.SYSTEM && !pureBlack && !isWhiteFixed && !isBlackFixed,
                    enabled = !isWhiteFixed && !isBlackFixed,
                    onClick = {
                        updateTheme(YamiboThemePreference(palette, YamiboThemeMode.SYSTEM, false))
                    }
                )
                ThemeModeCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.LightMode,
                    label = "浅色",
                    selected = isWhiteFixed || (mode == YamiboThemeMode.LIGHT && !pureBlack && !isBlackFixed),
                    enabled = !isWhiteFixed && !isBlackFixed,
                    onClick = {
                        updateTheme(YamiboThemePreference(palette, YamiboThemeMode.LIGHT, false))
                    }
                )
                ThemeModeCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.DarkMode,
                    label = "深色",
                    selected = (isBlackFixed && !pureBlack) ||
                            (mode == YamiboThemeMode.DARK && !pureBlack && !isWhiteFixed),
                    enabled = !isWhiteFixed,
                    onClick = {
                        updateTheme(YamiboThemePreference(palette, YamiboThemeMode.DARK, false))
                    }
                )
                ThemeModeCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Contrast,
                    label = "纯黑",
                    selected = pureBlack && !isWhiteFixed,
                    enabled = !isWhiteFixed,
                    onClick = {
                        updateTheme(YamiboThemePreference(palette, YamiboThemeMode.DARK, true))
                    }
                )
            }

            Spacer(Modifier.height(16.dp))
            InterfaceFontSlider(interfaceFontSize) { size ->
                if (size != GlobalData.interfaceFontSize.value) {
                    GlobalData.interfaceFontSize.value = size
                    val currentTheme = GlobalData.themePreference.value
                    SettingsUtil.saveAppearance(currentTheme, currentTheme.resolve(systemDark), size)
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth()) {
                ThemeSectionTitle(
                    icon = Icons.Default.LightMode,
                    title = "界面亮度",
                    detail = "${(interfaceBrightness * 100).roundToInt()}%"
                )
                Spacer(Modifier.height(6.dp))
                YamiboSlider(
                    value = interfaceBrightness,
                    onValueChange = { ReadingBrightness.setInterface(context, it) },
                    valueRange = ReadingBrightness.MIN..ReadingBrightness.DEFAULT,
                    steps = ReadingBrightness.SLIDER_STEPS,
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = LanguageModeUtil.uiText("界面亮度")
                    }
                )
            }
            Spacer(Modifier.height(16.dp))
            ThemeSectionTitle(
                icon = Icons.Default.Palette,
                title = "主题色彩"
            )
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
            ) {
                paletteRows.forEach { rowPalettes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(AccountListCardSpacing.Gap)
                    ) {
                        rowPalettes.forEach { candidate ->
                            ThemePaletteCard(
                                modifier = Modifier.weight(1f),
                                palette = candidate,
                                selected = candidate == palette,
                                onClick = {
                                    updateTheme(YamiboThemePreference(candidate, mode, pureBlack))
                                }
                            )
                        }
                        repeat(4 - rowPalettes.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InterfaceFontSlider(size: InterfaceFontSize, onChange: (InterfaceFontSize) -> Unit) {
    val choices = InterfaceFontSize.entries
    val title = LanguageModeUtil.uiText("界面字号")
    val selectedLabel = LanguageModeUtil.uiText(size.label)

    Column(Modifier.fillMaxWidth()) {
        ThemeSectionTitle(
            icon = Icons.Default.TextFields,
            title = "界面字号",
            detail = selectedLabel + " · " + (size.multiplier * 100).roundToInt() + "%"
        )
        Spacer(Modifier.height(6.dp))
        YamiboSlider(
            value = size.ordinal.toFloat(),
            onValueChange = { value -> onChange(choices[value.roundToInt().coerceIn(choices.indices)]) },
            valueRange = 0f..choices.lastIndex.toFloat(),
            steps = choices.size - 2,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = title
                stateDescription = selectedLabel
            }
        )
    }
}

@Composable
private fun ThemeSectionTitle(
    icon: ImageVector,
    title: String,
    detail: String? = null
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = LanguageModeUtil.uiText(title),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (detail != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ThemeModeCard(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val container = if (selected) colors.primaryContainer else Color.Transparent
    val content = when {
        selected -> colors.onPrimaryContainer
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.45f)
        else -> colors.onSurfaceVariant
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier
                .widthIn(max = 82.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
            shape = RoundedCornerShape(14.dp),
            color = container,
            contentColor = content,
            border = if (selected) BorderStroke(1.dp, colors.primary) else null
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(25.dp)
                )
                Text(
                    text = LanguageModeUtil.uiText(label),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ThemePaletteCard(
    modifier: Modifier,
    palette: YamiboThemePalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val label = LanguageModeUtil.uiText(palette.label)

    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = 76.dp).fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = label },
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = if (selected) BorderStroke(2.dp, colors.primary) else null
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth(0.82f).aspectRatio(1f)) {
                    Canvas(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(CircleShape)
                            .border(1.dp, colors.onSurface.copy(alpha = 0.45f), CircleShape)
                    ) {
                        val halfWidth = size.width / 2f
                        val halfHeight = size.height / 2f
                        val quadrant = Size(halfWidth, halfHeight)
                        for (index in 0..3) {
                            drawRect(
                                color = palette.swatches[index],
                                topLeft = Offset((index % 2) * halfWidth, (index / 2) * halfHeight),
                                size = quadrant
                            )
                        }
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 4.dp, y = 3.dp)
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(colors.primary)
                                .border(1.dp, colors.surfaceContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = colors.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
