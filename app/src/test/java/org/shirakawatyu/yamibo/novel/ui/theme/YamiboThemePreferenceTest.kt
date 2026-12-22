package org.shirakawatyu.yamibo.novel.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YamiboThemePreferenceTest {
    @Test
    fun displayOrderKeepsAllPaletteIdsWithClassicAndNeutralAnchors() {
        val order = YamiboThemePalette.displayOrder
        assertEquals(YamiboThemePalette.CLASSIC, order.first())
        assertEquals(YamiboThemePalette.MONOCHROME, order.last())
        assertEquals(36, order.size)
        assertEquals(YamiboThemePalette.entries.size, order.size)
        assertEquals(YamiboThemePalette.entries.toSet(), order.toSet())
    }
    @Test
    fun chromaticPalettesFollowTheVisibleColorWheel() {
        val order = YamiboThemePalette.displayOrder.drop(1).dropLast(1)
        val hues = order.map { (it.swatches.first().rgbHueDegrees() + 15f) % 360f }
        assertTrue(hues.zipWithNext().all { (a, b) -> a <= b })
        assertTrue(order.indexOf(YamiboThemePalette.CORAL) < order.indexOf(YamiboThemePalette.ORANGE))
        assertTrue(order.indexOf(YamiboThemePalette.ORCHID) < order.indexOf(YamiboThemePalette.MAGENTA))
    }

    @Test
    fun systemModeFollowsSystemAppearance() {
        val preference = YamiboThemePreference(
            palette = YamiboThemePalette.TEAL,
            mode = YamiboThemeMode.SYSTEM
        )

        assertEquals(YamiboAppTheme.TEAL_LIGHT, preference.resolve(systemDark = false))
        assertEquals(YamiboAppTheme.TEAL_DARK, preference.resolve(systemDark = true))
    }

    @Test
    fun explicitModesIgnoreSystemAppearance() {
        val light = YamiboThemePreference(YamiboThemePalette.SAKURA, YamiboThemeMode.LIGHT)
        val dark = YamiboThemePreference(YamiboThemePalette.SAKURA, YamiboThemeMode.DARK)

        assertEquals(YamiboAppTheme.SAKURA, light.resolve(systemDark = true))
        assertEquals(YamiboAppTheme.SAKURA_DARK, dark.resolve(systemDark = false))
    }

    @Test
    fun legacyFixedThemeMigratesToMatchingPaletteAndMode() {
        val migrated = YamiboThemePreference.fromStored(
            paletteName = null,
            modeName = null,
            pureBlackValue = null,
            legacyThemeName = YamiboAppTheme.TEAL_DARK.name
        )

        assertEquals(YamiboThemePalette.TEAL, migrated.palette)
        assertEquals(YamiboThemeMode.DARK, migrated.mode)
        assertFalse(migrated.pureBlack)
    }

    @Test
    fun firstLaunchRemainsClassicLightEvenOnDarkSystem() {
        val preference = YamiboThemePreference.fromStored(null, null, null, null)

        assertEquals(YamiboThemePreference(), preference)
        assertEquals(YamiboThemePalette.CLASSIC, preference.palette)
        assertEquals(YamiboThemeMode.LIGHT, preference.mode)
        assertEquals(YamiboAppTheme.CLASSIC_LIGHT, preference.resolve(systemDark = true))
    }

    @Test
    fun storedAutomaticModeIsNotOverwrittenByTheNewDefault() {
        val stored = YamiboThemePreference.fromStored("SAKURA", "SYSTEM", null, null)
        assertEquals(YamiboThemePalette.SAKURA, stored.palette)
        assertEquals(YamiboThemeMode.SYSTEM, stored.mode)
        assertEquals(YamiboAppTheme.SAKURA_DARK, stored.resolve(systemDark = true))
    }

    @Test
    fun everyPaletteResolvesToPairedLightAndDarkThemes() {
        YamiboThemePalette.entries.forEach { palette ->
            assertFalse(palette.label, palette.resolve(isDark = false).isDark)
            assertTrue(palette.label, palette.resolve(isDark = true).isDark)
            assertNotEquals(palette.label, palette.lightTheme, palette.darkTheme)
        }
    }

    @Test
    fun newPalettesRoundTripWithSwatchesFromTheirActualColorSchemes() {
        val ids = listOf(
            "WINE", "LILAC", "FJORD", "DUNE",
            "GLACIER", "COBALT", "DEEP_SEA", "IRIS", "CORAL", "SAFFRON", "SAGE", "STONE",
            "LEMON", "SPROUT", "ORCHID", "ROSEBERRY", "PINE", "MONOCHROME"
        )
        val palettes = ids.map { id ->
            val preference = YamiboThemePreference.fromStored(id, "SYSTEM", null, null)
            val palette = preference.palette
            assertEquals(id, palette.name)
            assertEquals(YamiboThemeMode.SYSTEM, preference.mode)
            assertEquals(palette.lightTheme, preference.resolve(systemDark = false))
            assertEquals(palette.darkTheme, preference.resolve(systemDark = true))
            assertEquals(palette, YamiboThemePalette.fromTheme(palette.lightTheme))
            assertEquals(palette, YamiboThemePalette.fromTheme(palette.darkTheme))
            with(palette) {
                assertEquals(listOf(
                    lightTheme.scheme.primary,
                    lightTheme.scheme.primaryContainer,
                    darkTheme.scheme.primary,
                    darkTheme.scheme.surface
                ), swatches)
            }
            palette
        }
        val previous = YamiboThemePalette.entries - palettes.toSet()
        assertEquals(ids.size, palettes.map { it.swatches.first() }.toSet().size)
        palettes.forEach { palette ->
            assertTrue(previous.none { it.swatches.first() == palette.swatches.first() })
        }
    }


    @Test
    fun monochromeResolvesLightDarkAndAutomaticModes() {
        val palette = YamiboThemePalette.MONOCHROME
        assertEquals(YamiboAppTheme.WHITE, palette.resolve(isDark = false))
        assertEquals(YamiboAppTheme.BLACK, palette.resolve(isDark = true))
        val auto = YamiboThemePreference.fromStored("MONOCHROME", "SYSTEM", "false", "WHITE")
        assertEquals(YamiboAppTheme.WHITE, auto.resolve(false))
        assertEquals(YamiboAppTheme.BLACK, auto.resolve(true))
    }

    @Test
    fun legacyWhiteAndBlackRetainTheirActualAppearance() {
        val white = YamiboThemePreference.fromStored("WHITE", "DARK", "true", "WHITE")
        assertEquals(YamiboThemePalette.MONOCHROME, white.palette)
        assertEquals(YamiboThemeMode.LIGHT, white.mode)
        assertFalse(white.pureBlack)
        assertEquals(YamiboAppTheme.WHITE, white.resolve(true))
        val black = YamiboThemePreference.fromStored("BLACK", "LIGHT", "true", "BLACK")
        assertEquals(YamiboThemePalette.MONOCHROME, black.palette)
        assertEquals(YamiboThemeMode.DARK, black.mode)
        assertTrue(black.pureBlack)
        assertEquals(YamiboAppTheme.BLACK, black.resolve(false))
        val older = YamiboThemePreference.fromStored(null, null, null, "BLACK")
        assertEquals(YamiboThemePalette.MONOCHROME, older.palette)
        assertEquals(YamiboAppTheme.BLACK, older.resolve(false))
    }

    @Test
    fun pureBlackOnlyOverridesDarkSurfaceHierarchy() {
        val light = YamiboAppTheme.BLUE_LIGHT
        val dark = YamiboAppTheme.BLUE_BLACK

        assertEquals(light.scheme, light.effectiveScheme(pureBlack = true))
        assertEquals(Color.Black, dark.effectiveScheme(pureBlack = true).background)
        assertEquals(Color.Black, dark.effectiveScheme(pureBlack = true).primaryContainer)
        assertEquals(Color.Black, dark.effectiveScheme(pureBlack = true).surfaceVariant)
        assertEquals(Color.Black, dark.effectiveScheme(pureBlack = true).surfaceContainerLowest)
        assertNotEquals(dark.scheme.background, dark.effectiveScheme(pureBlack = true).background)
    }

    @Test
    fun pureBlackUsesItsOwnDisplayLabel() {
        assertEquals("纯黑", YamiboThemeMode.DARK.displayLabel(pureBlack = true))
        assertEquals("深色", YamiboThemeMode.DARK.displayLabel(pureBlack = false))
    }
}
