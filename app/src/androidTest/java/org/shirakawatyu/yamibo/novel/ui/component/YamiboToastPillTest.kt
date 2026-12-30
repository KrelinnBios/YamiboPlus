package org.shirakawatyu.yamibo.novel.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.ui.theme.Typography
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboAppTheme
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToastPill
import java.io.File
import kotlin.math.abs

class YamiboToastPillTest {
    @get:Rule val compose = createComposeRule()

    @Test fun visibleChineseGlyphsAlignWithCapsuleVerticalCenter() {
        val ink = Color(0xFF332211)
        val label = "已取消置顶"
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                surface = Color.White, background = Color.White,
                primary = Color(0xFF661800), onSurface = ink
            )) {
                YamiboToastPill(label, Modifier.testTag("toast"))
            }
        }
        assertCentered("toast", label, ink)
    }

    @Test fun chapterPillsStayCompactAndUseTheReaderTheme() {
        val themes = listOf(YamiboAppTheme.CLASSIC_LIGHT, YamiboAppTheme.CLASSIC_DARK)
        val title = "第二十四章 途中的风景与一封写给未来的信".repeat(2)
        compose.setContent {
            Column(Modifier.testTag("chapters")) {
                themes.forEach { theme ->
                    MaterialTheme(colorScheme = theme.scheme, typography = Typography) {
                        Column(
                            Modifier.width(320.dp).background(theme.scheme.background).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            YamiboToastPill("第 24 话", Modifier.testTag("manga-${theme.name}"), compact = true)
                            YamiboToastPill(title, Modifier.widthIn(max = 250.dp).testTag("novel-${theme.name}"), compact = true)
                        }
                    }
                }
            }
        }
        val image = compose.onNodeWithTag("chapters").captureToImage()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "reader-chapters.png").outputStream().use {
            assertTrue(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        themes.forEachIndexed { index, theme ->
            val manga = compose.onNodeWithTag("manga-${theme.name}")
            val novel = compose.onNodeWithTag("novel-${theme.name}")
            val pixels = manga.captureToImage().toPixelMap()
            val fill = if (theme.isDark) theme.scheme.surfaceContainerHigh else theme.scheme.surface
            assertEquals(fill, pixels[pixels.width / 2, 3])
            assertTrue(pixels[pixels.width / 2, 0] != fill)
            assertTrue(pixels[0, 0] != fill)
            val bounds = manga.fetchSemanticsNode().boundsInRoot
            val longBounds = novel.fetchSemanticsNode().boundsInRoot
            assertEquals(bounds.height, longBounds.height, 1f)
            assertTrue(longBounds.width > bounds.width)
            assertTrue(bounds.height <= with(compose.density) { 32.dp.toPx() })
            assertCentered("manga-${theme.name}", "第 24 话", theme.scheme.onSurface, index)
        }
    }

    @Test fun chapterInkAndDotStayCenteredAcrossFontScales() {
        val scales = listOf(0.85f, 1f, 1.3f, 1.6f)
        val labels = listOf("第 38 话", "第 108 章 途中的风景与一封写给未来的信".repeat(2))
        compose.setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(surface = Color.White, primary = Color.Red, onSurface = Color.Black),
                typography = Typography
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    scales.forEach { scale ->
                        CompositionLocalProvider(LocalDensity provides Density(2.25f, scale)) {
                            labels.forEachIndexed { index, label ->
                                YamiboToastPill(
                                    label,
                                    Modifier.widthIn(max = 250.dp).testTag("$scale-$index"),
                                    compact = true
                                )
                            }
                        }
                    }
                }
            }
        }
        scales.forEach { scale ->
            labels.indices.forEach { index ->
                val pixels = compose.onNodeWithTag("$scale-$index").captureToImage().toPixelMap()
                val center = (pixels.height - 1) / 2f
                // 跳过描边，在白底上分别取红色圆点、黑色文字覆盖过半的像素。
                fun offset(dot: Boolean): Float {
                    val inset = pixels.height / 8
                    val rows = (inset until pixels.height - inset).filter { y ->
                        (pixels.height / 3 until pixels.width - pixels.height / 3).any { x ->
                            val pixel = pixels[x, y]
                            pixel.green < 0.5f && (pixel.red > 0.5f) == dot
                        }
                    }
                    assertTrue("scale=$scale index=$index dot=$dot", rows.isNotEmpty())
                    return (rows.first() + rows.last()) / 2f - center
                }
                val dot = offset(true)
                val ink = offset(false)
                val detail = "scale=$scale index=$index dot=$dot ink=$ink"
                assertTrue(detail, abs(dot) <= 0.5f && abs(ink) <= 1f && abs(dot - ink) <= 1f)
            }
        }
    }

    private fun assertCentered(tag: String, label: String, ink: Color, index: Int = 0) {
        val pill = compose.onNodeWithTag(tag)
        val pixels = pill.captureToImage().toPixelMap()
        val bounds = pill.fetchSemanticsNode().boundsInRoot
        val text = compose.onAllNodesWithText(label, useUnmergedTree = true)[index].fetchSemanticsNode().boundsInRoot
        val x0 = (text.left - bounds.left).toInt().coerceIn(1, pixels.width - 2)
        val x1 = (text.right - bounds.left).toInt().coerceIn(x0 + 1, pixels.width - 1)
        val rows = (1 until pixels.height - 1).filter { y ->
            (x0 until x1).any { x -> pixels[x, y] == ink }
        }
        assertTrue(rows.isNotEmpty())
        val center = (rows.first() + rows.last()) / 2f
        assertTrue("ink center=$center, pill center=${(pixels.height - 1) / 2f}",
            abs(center - (pixels.height - 1) / 2f) <= 2f)
    }
}
