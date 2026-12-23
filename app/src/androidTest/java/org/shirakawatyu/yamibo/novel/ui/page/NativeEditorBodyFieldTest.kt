package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import org.shirakawatyu.yamibo.novel.ui.component.ForumSmileyGrid
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NativeEditorBodyFieldTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun forumSmileyGridInsertsAtSelectionAndUpdatesBody() {
        val body = mutableStateOf("ABCD")
        val field = TextFieldState("ABCD", TextRange(1, 3))
        compose.setContent {
            MaterialTheme {
                Column {
                    NativeEditorBodyField(
                        text = body.value,
                        onTextChange = { body.value = it },
                        modifier = Modifier.fillMaxWidth().testTag("editor-body"),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        placeholder = { Text("Body") },
                        colors = TextFieldDefaults.colors(),
                        field = field
                    )
                    ForumSmileyGrid(enabled = true) { field.insertAtSelection(it) }
                }
            }
        }
        compose.onNodeWithContentDescription("论坛表情 7").performClick()
        compose.runOnIdle {
            assertEquals("A[em:7:]D", body.value)
            assertEquals(TextRange(8), field.selection)
        }
    }

    @Test
    fun tapInScrolledBbcodeKeepsCaretWhenEditingViewportShrinks() {
        val original = (1..90).joinToString("\n") { index ->
            "Line $index [url=https://example.com/$index]link[/url]"
        }
        checkLongEditor(original, "[attachimg]17[/attachimg]")
    }

    @Test
    fun tapInScrolledBlogHtmlKeepsCaretThroughResizeAndExternalChange() {
        val original = (1..90).joinToString("\n") { index ->
            "<p>Line $index <a href=\"https://example.com/$index\">link</a></p>"
        }
        checkLongEditor(original, "<img src=\"https://example.com/17.jpg\">")
    }

    @Test
    fun emptyEditorAndShorterRestoredDraftLeaveCaretInBounds() {
        val body = mutableStateOf("")
        val viewport = mutableStateOf(260.dp)
        showEditor(body, viewport)
        val editor = compose.onNodeWithTag("editor-body")
        editor.performTouchInput { click(center) }
        editor.performTextReplacement("Short body")
        compose.runOnIdle { body.value = "A" }
        val caret = editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertTrue(caret.start in 0..1 && caret.end in 0..1)
        editor.performTextInput("X")
        compose.runOnIdle { assertEquals("A".replaceRange(caret.min, caret.max, "X"), body.value) }
    }

    @Test
    fun tapInScrolledPlainTextKeepsCaretThroughResize() {
        val original = (1..90).joinToString("\n") { index ->
            "Line $index — 这是日志后段的普通文字。"
        }
        checkLongEditor(original, "附加正文")
    }

    private fun checkLongEditor(original: String, attachment: String) {
        val body = mutableStateOf(original)
        val viewport = mutableStateOf(520.dp)
        val bodyScroll = ScrollState(0)
        showEditor(body, viewport, bodyScroll)
        val editor = compose.onNodeWithTag("editor-body")
        repeat(4) {
            editor.performTouchInput {
                swipeUp(startY = height * 0.8f, endY = height * 0.2f, durationMillis = 350)
            }
            compose.waitForIdle()
        }
        val beforeFocus = compose.runOnIdle { bodyScroll.value }
        assertTrue(beforeFocus > 0)
        editor.performTouchInput { click(Offset(center.x, center.y)) }
        val tapped = editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertTrue("Expected a caret below the first page, got $tapped", tapped.start > original.indexOf("Line 10 "))
        assertEquals(tapped.start, tapped.end)

        compose.runOnIdle { viewport.value = 260.dp }
        compose.runOnIdle { assertTrue("Visible text must remain near the tapped lines", bodyScroll.value >= beforeFocus / 2) }
        assertEquals(tapped, editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        val withAttachment = "$original\n$attachment"
        compose.runOnIdle { body.value = withAttachment }
        assertEquals(tapped, editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange])
        editor.performTextInput("X")
        compose.runOnIdle {
            assertEquals(withAttachment.replaceRange(tapped.start, tapped.end, "X"), body.value)
            viewport.value = 520.dp
        }
        val afterInput = editor.fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(tapped.start + 1, afterInput.start)
        assertEquals(afterInput.start, afterInput.end)
    }

    private fun showEditor(
        body: MutableState<String>,
        viewport: MutableState<Dp>,
        bodyScroll: ScrollState = ScrollState(0)
    ) {
        compose.setContent {
            MaterialTheme {
                Column(
                    Modifier.fillMaxWidth().height(viewport.value)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(Modifier.height(48.dp))
                    NativeEditorBodyField(
                        text = body.value,
                        onTextChange = { body.value = it },
                        modifier = Modifier.fillMaxWidth().testTag("editor-body"),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        placeholder = { Text("Body") },
                        colors = TextFieldDefaults.colors(),
                        scrollState = bodyScroll
                    )
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }
}
