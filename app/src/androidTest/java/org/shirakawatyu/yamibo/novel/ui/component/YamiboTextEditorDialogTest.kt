package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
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
        compose.setContent {
            MaterialTheme {
                YamiboTextEditorDialog(
                    title = "Reply",
                    placeholder = "Your reply",
                    confirmLabel = "Send reply",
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
        val send = compose.onNodeWithText("Send reply")
        fun assertCounterInside(text: String) {
            val counter = compose.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val input = editor.fetchSemanticsNode().boundsInRoot
            val button = send.fetchSemanticsNode().boundsInRoot
            assertTrue(counter.left >= input.center.x)
            assertTrue(counter.right < input.right)
            assertTrue(counter.top > input.center.y)
            assertTrue(counter.bottom < input.bottom && counter.bottom < button.top)
        }

        assertCounterInside("6 / \u81f3\u5c11 21 \u5b57")
        send.assertIsNotEnabled()
        editor.performTextReplacement("x".repeat(20))
        assertCounterInside("20 / \u81f3\u5c11 21 \u5b57")
        send.assertIsNotEnabled()
        val inputHeightBefore = editor.fetchSemanticsNode().boundsInRoot.height
        editor.performTextReplacement("x".repeat(21))
        send.assertIsEnabled()
        compose.onNodeWithText("21 / \u81f3\u5c11 21 \u5b57", useUnmergedTree = true).assertDoesNotExist()
        assertTrue(editor.fetchSemanticsNode().boundsInRoot.height == inputHeightBefore)
        val longReply = "A line in the reply\n".repeat(24).trim()
        editor.performTextReplacement(longReply)
        compose.onNodeWithText("${longReply.length} / \u81f3\u5c11 21 \u5b57", useUnmergedTree = true).assertDoesNotExist()
        editor.performTextReplacement("x".repeat(20))
        assertCounterInside("20 / \u81f3\u5c11 21 \u5b57")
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
