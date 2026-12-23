package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.material3.MaterialTheme
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchItem
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import java.util.concurrent.CopyOnWriteArrayList

class ForumSearchSubmitTest {
    @get:Rule val compose = createComposeRule()

    @Test fun keyboardAndMagnifierSubmitCurrentSingleCharacterQuery() {
        val calls = CopyOnWriteArrayList<String>()
        val vm = ForumSearchVM { keyword, _ ->
            calls += keyword
            ForumSearchPage(listOf(ForumSearchItem(id = "1", title = "测试搜索：$keyword", excerpt = "模拟返回的论坛主题", authorName = "测试用户", forumName = "文学区")))
        }
        compose.setContent {
            _300文学Theme { NativeForumSearchPage(rememberNavController(), vm) }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("恋")
        field.performImeAction()
        compose.waitUntil(5000) { calls.size == 1 && !vm.loading }
        compose.onNodeWithText("测试搜索：恋").assertIsDisplayed()
        compose.waitForIdle()
        Thread.sleep(1000)
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, "forum-search-ime-result.png").outputStream().use {
            assertTrue(i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        field.performTextReplacement("漫画")
        compose.onNodeWithContentDescription("搜索").performClick()
        compose.waitUntil(5000) { calls.size == 2 && !vm.loading }
        assertEquals(listOf("恋", "漫画"), calls.toList())
    }

    @Test fun blockedSearchShowsSpecificErrorInsteadOfSilentHint() {
        val vm = ForumSearchVM { _, _ -> error("HTTP 405") }
        compose.setContent {
            _300文学Theme { NativeForumSearchPage(rememberNavController(), vm) }
        }
        compose.onNode(hasSetTextAction()).performTextInput("恋")
        compose.onNodeWithContentDescription("搜索").performClick()
        compose.waitUntil(5000) { vm.error != null && !vm.loading }
        compose.onNodeWithText("HTTP 405", substring = true).assertIsDisplayed()
    }
}