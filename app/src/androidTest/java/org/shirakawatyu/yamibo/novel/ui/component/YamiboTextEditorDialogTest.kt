package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.material3.MaterialTheme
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
}
