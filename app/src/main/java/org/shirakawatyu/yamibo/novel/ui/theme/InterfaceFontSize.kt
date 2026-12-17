package org.shirakawatyu.yamibo.novel.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

internal enum class InterfaceFontSize(val label: String, val multiplier: Float) {
    EXTRA_SMALL("最小", 0.75f),
    SMALL("较小", 0.85f),
    DEFAULT("默认", 1f),
    LARGE("较大", 1.15f),
    EXTRA_LARGE("最大", 1.30f);

    fun applyTo(systemFontScale: Float): Float = systemFontScale * multiplier

    companion object {
        fun parse(saved: String?): InterfaceFontSize = entries.firstOrNull { it.name == saved } ?: DEFAULT
    }
}

internal val LocalSystemInterfaceDensity = staticCompositionLocalOf<Density?> { null }

@Composable
internal fun WithReaderFontDensity(content: @Composable () -> Unit) {
    val systemDensity = LocalSystemInterfaceDensity.current ?: LocalDensity.current
    CompositionLocalProvider(LocalDensity provides systemDensity, content = content)
}
