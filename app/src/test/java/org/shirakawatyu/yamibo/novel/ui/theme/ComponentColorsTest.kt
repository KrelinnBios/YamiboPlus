package org.shirakawatyu.yamibo.novel.ui.theme

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComponentColorsTest {
    @Test
    fun everyTheme_hasDistinctChromeAndAlternatingRows() {
        YamiboAppTheme.entries.forEach { theme ->
            val colors = yamiboComponentColors(theme.scheme)

            assertNotEquals(theme.label, colors.topBarContainer, colors.contentBackground)
            assertNotEquals(theme.label, colors.bottomBarContainer, colors.contentBackground)
            assertNotEquals(theme.label, colors.baseRow, colors.alternateRow)
            assertNotEquals(theme.label, colors.topBarContainer, colors.destructiveIcon)
        }
    }

    @Test
    fun destructiveTopBarIconIsRedAndReadableAcrossThemes() {
        fun ratio(a: Float, b: Float) = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
        YamiboAppTheme.entries.flatMap { theme ->
            if (theme.isDark) listOf(theme.scheme, theme.pureBlackScheme) else listOf(theme.scheme)
        }.forEach { scheme ->
            val colors = yamiboComponentColors(scheme)
            val red = colors.destructiveIcon
            assertTrue(red.red > red.green && red.red > red.blue)
            assertTrue(ratio(red.luminance(), colors.topBarContainer.luminance()) >= 3f)
        }
    }

    @Test
    fun darkThemes_useLightTopBarText() {
        YamiboAppTheme.entries.filter(YamiboAppTheme::isDark).forEach { theme ->
            val colors = yamiboComponentColors(theme.scheme)
            assertTrue(theme.label, colors.topBarContent.luminance() > 0.5f)
        }
    }

    @Test
    fun bottomNavSelectionIsDistinctAndIconStaysReadableAcrossPalettes() {
        YamiboAppTheme.entries.forEach { theme ->
            fun ratio(a: Float, b: Float) = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
            val bar = yamiboComponentColors(theme.scheme).bottomBarContainer
            val (indicator, icon) = bottomNavSelectionColors(theme.scheme, bar)
            assertTrue(theme.label, ratio(indicator.luminance(), bar.luminance()) >= 1.35f)
            assertTrue(theme.label, ratio(icon.luminance(), indicator.luminance()) >= 3f)
        }
    }

    @Test
    fun selectedPollOptionHasPrimaryBorderAndDistinctDeepenedFillAcrossThemes() {
        fun ratio(a: Float, b: Float) = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)

        val cases = YamiboAppTheme.entries.flatMap { theme ->
            buildList {
                add(theme.label to theme.scheme)
                if (theme.isDark) {
                    add("${theme.label}(纯黑)" to theme.pureBlackScheme)
                }
            }
        }

        cases.forEach { (label, scheme) ->
            val unselected = pollOptionColors(scheme, selected = false, canVote = true)
            val selected = pollOptionColors(scheme, selected = true, canVote = true)
            val readOnly = pollOptionColors(scheme, selected = false, canVote = false)

            assertEquals(label, scheme.outlineVariant, unselected.border)
            assertEquals(label, scheme.primary, selected.border)
            assertEquals(label, null, readOnly.border)
            assertNotEquals(label, unselected.container, selected.container)
            assertTrue(
                "$label selected fill should stand out from unselected",
                ratio(selected.container.luminance(), unselected.container.luminance()) >= 1.25f
            )
            if (scheme.background.luminance() >= 0.5f) {
                assertTrue(
                    "$label light theme selected fill should be darker than unselected",
                    selected.container.luminance() < unselected.container.luminance()
                )
            }
            assertTrue(
                "$label selected text should stay readable",
                ratio(selected.content.luminance(), selected.container.luminance()) >= 4.5f
            )
        }
    }
}
