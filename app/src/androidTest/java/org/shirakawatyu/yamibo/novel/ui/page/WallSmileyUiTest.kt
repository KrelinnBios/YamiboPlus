package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallComment

class WallSmileyUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun writeWallCommentSupportsForumSmileys() {
        assertEditorInsertsSmiley(replyTo = null, action = "\u53d1\u8868", screenshotName = "wall-create-smiley.png")
    }

    @Test fun replyToWallCommentSupportsForumSmileys() {
        assertEditorInsertsSmiley(
            replyTo = SpaceWallComment("1", "2", "Alice", null, "12:00", "Hello"),
            action = "\u53d1\u9001",
            screenshotName = "wall-reply-smiley.png"
        )
    }

    private fun assertEditorInsertsSmiley(replyTo: SpaceWallComment?, action: String, screenshotName: String) {
        var submitted = ""
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("\u7559\u8a00\u677f", {})
                    WallCommentEditorDialog(
                        busy = false,
                        replyTo = replyTo,
                        onDismiss = {},
                        onSubmit = { submitted = it }
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5").performClick()
        compose.onNodeWithTag("forum-smiley-grid").assertIsDisplayed()
        compose.waitForIdle()
        Thread.sleep(1000)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, screenshotName).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5 7").performClick()
        compose.onNodeWithText(action).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("[em:7:]", submitted) }
    }
}
