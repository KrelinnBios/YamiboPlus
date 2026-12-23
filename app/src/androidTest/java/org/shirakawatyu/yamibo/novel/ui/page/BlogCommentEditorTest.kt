package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.material3.MaterialTheme
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.BlogComment
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage

class BlogCommentEditorTest {
    @get:Rule val compose = createComposeRule()
    private val original = BlogComment(
        id = "1", authorName = "Demo", authorUid = "1", avatarUrl = null, time = "",
        content = "A[smile]B",
        contentImages = listOf(ForumInlineImage(1, "https://bbs.yamibo.com/static/image/smiley/comcom/7.gif", "[smile]"))
    )

    @Test fun replyStartsEmptyAndSmileyPassesToSubmit() {
        var submitted = ""
        compose.setContent {
            _300文学Theme {
                BlogCommentEditorDialog(BlogCommentEditorRequest(original, false), false, {}, { submitted = it })
            }
        }
        compose.onNodeWithText("发表").assertIsNotEnabled()
        compose.onNodeWithContentDescription("论坛表情").performClick()
        compose.onNodeWithTag("forum-smiley-grid").assertIsDisplayed()
        compose.waitForIdle()
        Thread.sleep(1000)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, "blog-comment-smiley.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithContentDescription("论坛表情 7").performClick()
        compose.onNodeWithText("发表").performClick()
        compose.runOnIdle { assertEquals("[em:7:]", submitted) }
    }

    @Test fun editingCommentRestoresSmileyToken() {
        var submitted = ""
        compose.setContent {
            _300文学Theme {
                BlogCommentEditorDialog(BlogCommentEditorRequest(original, true), false, {}, { submitted = it })
            }
        }
        compose.onNodeWithText("保存修改").performClick()
        compose.runOnIdle { assertEquals("A[em:7:]B", submitted) }
    }
}