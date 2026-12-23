package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.reader.NovelPaper

class NovelPaperChoiceTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectedBorderUsesPaperAccentOrThemePrimary() {
        val primary = mutableStateOf(Color(0xFF781C0B))
        val dark = mutableStateOf(false)
        val selection = mutableStateOf(NovelPaper.IVORY)
        val option = mutableStateOf(NovelPaper.IVORY)
        compose.setContent {
            MaterialTheme(colorScheme = if (dark.value) {
                darkColorScheme(primary = primary.value)
            } else {
                lightColorScheme(primary = primary.value)
            }) {
                NovelPaperChoice(option.value, selection.value, Modifier.width(100.dp).testTag("paper")) {}
            }
        }
        fun borderColor(): Color {
            val pixels = compose.onNodeWithTag("paper").captureToImage().toPixelMap()
            return pixels[pixels.width / 2, 1]
        }
        for (paper in NovelPaper.entries.drop(1)) {
            compose.runOnIdle { option.value = paper; selection.value = paper }
            assertEquals(paper.selectionOutline, borderColor())
            assertNotEquals(paper.ink, borderColor())
        }
        compose.runOnIdle { dark.value = true; primary.value = Color(0xFF9BD5BA) }
        assertEquals(option.value.selectionOutline, borderColor())
        compose.runOnIdle { selection.value = NovelPaper.THEME }
        assertNotEquals(option.value.selectionOutline, borderColor())
        compose.runOnIdle { option.value = NovelPaper.THEME }
        assertEquals(primary.value, borderColor())
    }

    @Test
    fun readingBackgroundPreviewHasSubtleOutlineInThemeAndCustomColors() {
        val paper = mutableStateOf(NovelPaper.THEME)
        val dark = mutableStateOf(false)
        val lightBackground = Color(0xFFFFF4D0)
        val darkBackground = Color(0xFF24262B)
        val outline = Color.Magenta
        compose.setContent {
            MaterialTheme(colorScheme = if (dark.value) {
                darkColorScheme(background = darkBackground, outline = outline)
            } else {
                lightColorScheme(background = lightBackground, outline = outline)
            }) {
                NovelPaperSettingRow(paper.value) { paper.value = it }
            }
        }
        fun assertSubtleOutline(expected: Color) {
            val pixels = compose.onNodeWithTag("novel-paper-preview", useUnmergedTree = true)
                .captureToImage().toPixelMap()
            assertEquals(expected, pixels[pixels.width / 2, pixels.height / 2])
            val edge = pixels[pixels.width / 2, 0]
            assertNotEquals(expected, edge)
            assertNotEquals(outline, edge)
            assertTrue(maxOf(
                kotlin.math.abs(expected.red - edge.red),
                kotlin.math.abs(expected.green - edge.green),
                kotlin.math.abs(expected.blue - edge.blue)
            ) <= 0.30f)
        }
        assertSubtleOutline(lightBackground)
        compose.runOnIdle { dark.value = true }
        assertSubtleOutline(darkBackground)
        compose.runOnIdle { paper.value = NovelPaper.INK }
        assertSubtleOutline(NovelPaper.INK.paper)
    }
}
