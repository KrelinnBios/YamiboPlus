package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import kotlin.math.abs
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class YamiboTextEditorDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun counterStaysInsideEditorAndDoesNotChangeMinimum() {
        var normal = Color.Unspecified
        var error = Color.Unspecified
        compose.setContent {
            _300文学Theme {
                normal = MaterialTheme.colorScheme.onSurfaceVariant
                error = MaterialTheme.colorScheme.error
                YamiboTextEditorDialog(
                    title = "回复主题",
                    placeholder = "请输入回复内容",
                    confirmLabel = "发表回复",
                    onDismiss = {},
                    onConfirm = {},
                    initialText = "123456",
                    onDiscard = {},
                    minimumLength = 21,
                    showForumSmilies = true,
                    showCancelAction = false,
                    onPickImages = {}
                )
            }
        }
        val editor = compose.onNode(hasSetTextAction())
        val send = compose.onNodeWithText("发表回复")
        fun assertCounterInside(text: String, expectedColor: Color) {
            val node = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(expectedColor, layouts.single().layoutInput.style.color)
            val counter = node.fetchSemanticsNode().boundsInRoot
            val input = editor.fetchSemanticsNode().boundsInRoot
            val button = send.fetchSemanticsNode().boundsInRoot
            assertTrue(counter.left >= input.center.x)
            assertTrue(counter.right < input.right)
            assertTrue(counter.top > input.center.y)
            assertTrue(counter.bottom < input.bottom && counter.bottom < button.top)
        }
        fun screenshot(name: String) {
            compose.waitForIdle()
            Thread.sleep(600)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            File(instrumentation.targetContext.filesDir, name).outputStream().use {
                assertTrue(instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        assertCounterInside("6 字", error)
        send.assertIsNotEnabled()
        editor.performTextReplacement("")
        assertCounterInside("0 字", error)
        editor.performTextReplacement("这是一条用于测试字数统计的回复内容。谢谢")
        // Keep a deterministic boundary independently of the input language.
        editor.performTextReplacement("一".repeat(20))
        assertCounterInside("20 字", error)
        send.assertIsNotEnabled()
        screenshot("reply-count-below-min.png")
        val inputHeightBefore = editor.fetchSemanticsNode().boundsInRoot.height
        editor.performTextReplacement("一".repeat(21))
        send.assertIsEnabled()
        assertCounterInside("21 字", normal)
        screenshot("reply-count-reached-min.png")
        assertTrue(editor.fetchSemanticsNode().boundsInRoot.height == inputHeightBefore)
        val longReply = "A line in the reply\n".repeat(24).trim()
        editor.performTextReplacement(longReply)
        compose.onNodeWithText("${longReply.length} 字", useUnmergedTree = true).assertIsDisplayed()
        editor.performTextReplacement("一".repeat(20))
        assertCounterInside("20 字", error)
        send.assertIsNotEnabled()
    }
    @Test
    fun smileyToolbarAlignsWithEditorAndOpensGrid() {
        compose.setContent {
            MaterialTheme {
                YamiboTextEditorDialog(
                    title = "Reply", placeholder = "Your reply",
                    confirmLabel = "Send", onDismiss = {}, onConfirm = {},
                    showForumSmilies = true, onPickImages = {}
                )
            }
        }
        val editor = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val icon = compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5", useUnmergedTree = true)
        val iconBounds = icon.fetchSemanticsNode().boundsInRoot
        val imageBounds = compose.onNodeWithContentDescription("\u6dfb\u52a0\u56fe\u7247", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(abs(iconBounds.left - editor.left) <= iconBounds.width / 4)
        assertTrue(abs(iconBounds.center.y - imageBounds.center.y) <= 1f)
        compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5").performClick()
        compose.onNodeWithTag("forum-smiley-grid").assertIsDisplayed()
    }

    @Test
    fun narrowSmileyGridHasEqualMarginsAndRowsAndInsertsToken() {
        var selected = ""
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(240.dp)) {
                    ForumSmileyGrid(enabled = true, onSelect = { selected = it })
                }
            }
        }
        val grid = compose.onNodeWithTag("forum-smiley-grid").fetchSemanticsNode().boundsInRoot
        val prefix = "\u8bba\u575b\u8868\u60c5 "
        fun icon(id: Int) = compose.onNodeWithContentDescription(prefix + id, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val first = icon(1)
        val last = icon(10)
        val bottom = icon(21)
        assertTrue(abs((first.left - grid.left) - (grid.right - last.right)) <= 2f)
        assertTrue(abs((first.top - grid.top) - (grid.bottom - bottom.bottom)) <= 2f)
        assertTrue(abs((icon(2).center.x - first.center.x) - (icon(11).center.y - first.center.y)) <= 2f)
        assertTrue(last.right <= grid.right)
        compose.onNodeWithContentDescription(prefix + 30).performClick()
        compose.runOnIdle { assertEquals("[em:30:]", selected) }
    }
}
