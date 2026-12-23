package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import org.shirakawatyu.yamibo.novel.util.AppUpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class YamiboAlertDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wideActionsWrapAndRemainClickable() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                YamiboAlertDialog(
                    modifier = Modifier.width(280.dp),
                    onDismissRequest = {},
                    title = { Text("标题") },
                    text = { Text("正文") },
                    dismissButton = {
                        TextButton({ clicks++ }, Modifier.width(160.dp)) { Text("取消") }
                    },
                    confirmButton = {
                        TextButton({ clicks++ }, Modifier.width(160.dp)) { Text("确定") }
                    }
                )
            }
        }
        val cancel = compose.onNodeWithText("取消").assertIsDisplayed()
        val confirm = compose.onNodeWithText("确定").assertIsDisplayed()
        assertTrue(cancel.getUnclippedBoundsInRoot().bottom <= confirm.getUnclippedBoundsInRoot().top)
        cancel.performClick()
        confirm.performClick()
        compose.runOnIdle { assertEquals(2, clicks) }
    }
    @Test
    fun rightmostLabelAlignsWithContentEdgeAndIsClickable() {
        var clicks = 0
        compose.setContent {
            MaterialTheme {
                YamiboAlertDialog(
                    modifier = Modifier.width(280.dp),
                    onDismissRequest = {},
                    title = { Text("Title") },
                    text = { Box(Modifier.fillMaxWidth().testTag("dialog-content")) { Text("Example") } },
                    confirmButton = {
                        YamiboDialogTextButton(onClick = { clicks++ }) { Text("关闭") }
                    }
                )
            }
        }
        val content = compose.onNodeWithTag("dialog-content").getUnclippedBoundsInRoot()
        val label = compose.onNodeWithText("关闭", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText("关闭").getUnclippedBoundsInRoot()
        assertTrue(kotlin.math.abs((content.right - label.right).value) <= 1f)
        assertTrue(button.bottom - button.top >= 40.dp)
        compose.onNodeWithText("关闭").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun titleAndRightmostActionHaveBalancedVisibleInsets() {
        val ink = Color(0xFF661800)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = ink, surface = Color.White, background = Color.White)) {
                YamiboAlertDialog(
                    modifier = Modifier.width(280.dp).testTag("inset-dialog"),
                    onDismissRequest = {},
                    title = { Text("阅读背景") },
                    text = { Box(Modifier.fillMaxWidth()) { Text("Example") } },
                    confirmButton = { YamiboDialogTextButton(onClick = {}) { Text("关闭") } }
                )
            }
        }
        val dialog = compose.onNodeWithTag("inset-dialog")
        val pixels = dialog.captureToImage().toPixelMap()
        val rows = (0 until pixels.height).filter { y ->
            (0 until pixels.width).any { x -> pixels[x, y] == ink }
        }
        assertTrue(rows.isNotEmpty())
        val top = rows.first()
        val bottom = pixels.height - 1 - rows.last()
        assertTrue("top=$top bottom=$bottom", kotlin.math.abs(top - bottom) <= 4)
    }


    @Test
    fun updateDialogButtonsStayInOneRowAtLargeFontSize() {
        var dismissed = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                MaterialTheme {
                    AppUpdateDialog(
                        info = AppUpdateInfo("1.0.99", 99, "Test notes", "", ""),
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        compose.onNodeWithText("发现新版本 1.0.99").assertIsDisplayed()
        compose.onNodeWithText("Test notes").assertIsDisplayed()
        compose.onNodeWithText("目标版本", substring = true).assertDoesNotExist()
        val manual = compose.onNodeWithText("\u624b\u52a8\u4e0b\u8f7d").assertIsDisplayed().getUnclippedBoundsInRoot()
        val later = compose.onNodeWithText("\u7a0d\u540e").assertIsDisplayed().getUnclippedBoundsInRoot()
        val install = compose.onNodeWithText("\u4e0b\u8f7d\u5e76\u5b89\u88c5").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(manual.right <= later.left)
        assertTrue(later.right <= install.left)
        fun centerY(bounds: androidx.compose.ui.unit.DpRect) =
            (bounds.top.value + bounds.bottom.value) / 2f
        assertTrue(kotlin.math.abs(centerY(manual) - centerY(later)) <= 1f)
        assertTrue(kotlin.math.abs(centerY(later) - centerY(install)) <= 1f)
        compose.onNodeWithText("\u7a0d\u540e").performClick()
        compose.runOnIdle { assertTrue(dismissed) }
    }
}
