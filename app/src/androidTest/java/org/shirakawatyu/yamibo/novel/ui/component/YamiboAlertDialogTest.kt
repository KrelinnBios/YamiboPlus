package org.shirakawatyu.yamibo.novel.ui.component

import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
}
