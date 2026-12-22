package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToastPill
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
        val pill = compose.onNodeWithTag("toast")
        val pixels = pill.captureToImage().toPixelMap()
        val bounds = pill.fetchSemanticsNode().boundsInRoot
        val text = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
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
