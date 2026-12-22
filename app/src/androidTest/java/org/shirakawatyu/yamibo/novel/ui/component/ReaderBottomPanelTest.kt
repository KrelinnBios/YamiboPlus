package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderBottomPanelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun fullWidthOpaquePanelHasRoundedTopOnlyAndKeepsActionsClickable() {
        val panelColor = Color(0xFFFFF8E7)
        val background = Color(0xFF202020)
        val clicked = mutableIntStateOf(0)
        val backdropClicked = mutableIntStateOf(0)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surface = panelColor, background = Color.White)) {
                Box(Modifier.fillMaxSize().background(background).testTag("reader-root")) {
                    Box(Modifier.fillMaxSize().clickable { backdropClicked.intValue++ })
                    ReaderBottomPanel(Modifier.align(Alignment.BottomCenter).testTag("reader-panel")) {
                        Box(Modifier.height(160.dp), contentAlignment = Alignment.Center) {
                            Button(onClick = { clicked.intValue++ }) { Text("Settings") }
                        }
                    }
                }
            }
        }
        val root = compose.onNodeWithTag("reader-root")
        val panel = compose.onNodeWithTag("reader-panel")
        val rootBounds = root.fetchSemanticsNode().boundsInRoot
        val panelBounds = panel.fetchSemanticsNode().boundsInRoot
        assertEquals(rootBounds.left, panelBounds.left, 1f)
        assertEquals(rootBounds.right, panelBounds.right, 1f)
        assertEquals(rootBounds.bottom, panelBounds.bottom, 1f)
        val pixels = root.captureToImage().toPixelMap()
        val top = (panelBounds.top - rootBounds.top).toInt() + 1
        val bottom = (panelBounds.bottom - rootBounds.top).toInt() - 2
        assertEquals(background, pixels[1, top])
        assertEquals(panelColor, pixels[1, bottom])
        assertEquals(panelColor, pixels[pixels.width - 2, bottom])
        assertEquals(panelColor, pixels[pixels.width / 2, top])
        compose.onNodeWithText("Settings").performClick()
        compose.runOnIdle {
            assertEquals(1, clicked.intValue)
            assertTrue(backdropClicked.intValue == 0)
        }
    }

    @Test fun floatingControlsKeepSideAndBottomGapAndRoundedLowerCorners() {
        val panelColor = Color(0xFFFFF8E7)
        val background = Color(0xFF202020)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(surface = panelColor, background = Color.White)) {
                Box(Modifier.fillMaxSize().background(background).testTag("reader-root")) {
                    ReaderBottomPanel(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        floating = true
                    ) {
                        Box(Modifier.height(120.dp))
                    }
                }
            }
        }
        val pixels = compose.onNodeWithTag("reader-root").captureToImage().toPixelMap()
        val midX = pixels.width / 2
        // The lower edge of the actual panel is above the root's bottom.
        val panelBottom = (pixels.height - 1 downTo 0).first { pixels[midX, it] != background }
        assertTrue(panelBottom < pixels.height - 2)
        val panelMid = (panelBottom + (0 until panelBottom).first { pixels[midX, it] != background }) / 2
        assertEquals(background, pixels[1, panelMid])
        assertEquals(background, pixels[pixels.width - 2, panelMid])
        val panelLeft = (0 until midX).first { pixels[it, panelMid] != background }
        assertTrue(panelLeft > 1)
        assertEquals(background, pixels[panelLeft + 1, panelBottom - 1])
        assertTrue(pixels[midX, panelMid] != background)
    }

    @Test fun catalogAndSettingsAreIconOnlyButAccessibleAndIndependentlyClickable() {
        var catalogClicks = 0
        var settingsClicks = 0
        compose.setContent {
            MaterialTheme {
                ReaderBottomPanel(floating = true) {
                    Row {
                        ReaderCatalogButton { catalogClicks++ }
                        ReaderSettingsButton { settingsClicks++ }
                    }
                }
            }
        }
        compose.onNodeWithText("目录").assertDoesNotExist()
        compose.onNodeWithText("设置").assertDoesNotExist()
        compose.onNodeWithContentDescription("目录").performClick()
        compose.onNodeWithContentDescription("设置").performClick()
        compose.runOnIdle {
            assertEquals(1, catalogClicks)
            assertEquals(1, settingsClicks)
        }
    }
}
