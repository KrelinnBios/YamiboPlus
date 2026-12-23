package org.shirakawatyu.yamibo.novel.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import java.io.File

class DailySignReminderDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test fun buttonsOnlyNavigateOrDismiss() {
        var later = 0
        var go = 0
        compose.setContent {
            _300文学Theme {
                Surface {
                    Box(Modifier.fillMaxSize()) {
                        Text("300 Plus")
                        DailySignReminderDialog({ later++ }, { go++ })
                    }
                }
            }
        }
        compose.onNodeWithText("签到提醒").assertIsDisplayed()
        compose.onNodeWithText("今天还没有打卡。").assertIsDisplayed()
        compose.waitForIdle()
        Thread.sleep(700)
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, "daily-sign-reminder.png").outputStream().use {
            assertTrue(i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithText("稍后").performClick()
        compose.onNodeWithText("去打卡").performClick()
        compose.runOnIdle {
            assertEquals(1, later)
            assertEquals(1, go)
        }
    }
}
