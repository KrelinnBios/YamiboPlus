package org.shirakawatyu.yamibo.novel.util.reader

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboAppTheme
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemePalette
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelAppearanceTest {
    @Test fun unknownSelectionsRestoreDefaults() {
        assertEquals(NovelPaper.THEME, NovelPaper.fromId(null))
        assertEquals(NovelPaper.THEME, NovelPaper.fromId("unknown"))
        assertEquals(NovelBodyFont.SYSTEM, NovelBodyFont.fromId(-1))
    }

    @Test fun paperAndFontIdsRoundTrip() {
        NovelPaper.entries.forEach { assertEquals(it, NovelPaper.fromId(it.name)) }
        NovelBodyFont.entries.forEach { assertEquals(it, NovelBodyFont.fromId(it.id)) }
    }

    @Test fun fontsDisplaySystemFirstThenPinyinWithoutChangingSavedIds() {
        assertEquals(listOf(0, 9, 2, 3, 6, 7, 8), NovelBodyFont.entries.map { it.id })
        assertEquals(NovelBodyFont.SYSTEM, NovelBodyFont.fromId(0))
    }

    @Test fun paperPresetsStayDistinctFromAppThemes() {
        val themeBackgrounds = YamiboAppTheme.entries.map { it.scheme.background.convert(ColorSpaces.Oklab) }
        val swatches = YamiboThemePalette.entries.flatMap { it.swatches }.toSet()
        NovelPaper.entries.filterNot { it == NovelPaper.THEME }.forEach { option ->
            assertTrue(option.name, option.paper !in swatches)
            val p = option.paper.convert(ColorSpaces.Oklab)
            val nearest = themeBackgrounds.minOf { background ->
                val l = p.red - background.red
                val a = p.green - background.green
                val b = p.blue - background.blue
                sqrt(l * l + a * a + b * b)
            }
            assertTrue("${option.name} is too close to a theme background: $nearest", nearest >= .030f)
        }
    }

    @Test fun paperPalettesKeepBodyTextReadable() {
        NovelPaper.entries.filterNot { it == NovelPaper.THEME }.forEach { option ->
            val light = maxOf(option.paper.luminance(), option.ink.luminance())
            val dark = minOf(option.paper.luminance(), option.ink.luminance())
            assertTrue(option.name, (light + .05f) / (dark + .05f) >= 7f)
        }
    }
}
