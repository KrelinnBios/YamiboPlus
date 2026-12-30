package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.Content
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import org.shirakawatyu.yamibo.novel.ui.widget.YamiboToastHost
import org.shirakawatyu.yamibo.novel.ui.widget.manga.MangaChapter
import org.shirakawatyu.yamibo.novel.ui.widget.manga.MangaChapterPanel
import org.shirakawatyu.yamibo.novel.ui.widget.reader.ContentViewer

class ReaderTitleCopyTest {
    @get:Rule val compose = createComposeRule()
    private val title = "DrunkenMyBoss · " + "一段足以触发省略号的长标题".repeat(4)
    private val copied = mutableListOf<String>()

    private fun render(content: @Composable () -> Unit) {
        compose.setContent {
            val original = LocalClipboard.current
            val clipboard = remember {
                object : Clipboard by original {
                    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                        copied += checkNotNull(clipEntry).clipData.getItemAt(0).text.toString()
                    }
                }
            }
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                _300文学Theme {
                    content()
                    YamiboToastHost()
                }
            }
        }
        compose.waitForIdle()
    }

    private fun checkCopy(name: String, expected: String = title) {
        compose.onNodeWithText(expected).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(expected).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("已复制").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(expected), copied) }
        val i = InstrumentationRegistry.getInstrumentation()
        i.waitForIdleSync()
        android.os.SystemClock.sleep(200)
        File(i.targetContext.filesDir, "$name.png").outputStream().use {
            assertTrue(i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.mainClock.advanceTimeBy(2700)
        compose.mainClock.autoAdvance = true
    }

    @Test fun placeholderIsNotACopyTargetAndRealTitleCanBeCopied() {
        val name = androidx.compose.runtime.mutableStateOf<String?>(null)
        render {
            MangaChapterPanel(
                bookTitle = name.value, initialTranslationGroup = "", initialPublisher = "",
                chapters = (1..11).map { MangaChapter(it.toFloat(), "第 ${it} 话", "local-$it", isCurrent = it == 1) },
                onDismiss = {}, onChapterClick = {}, onTitleEdit = { _, _, _ -> }
            )
        }
        compose.onNodeWithText("目录").performTouchInput { longClick() }
        compose.runOnIdle {
            assertTrue(copied.isEmpty())
            name.value = "DrunkenMyBoss"
        }
        checkCopy("manga-short", "DrunkenMyBoss")
    }

    @Test fun mangaTitleCopiesFullNameWithoutExpandingOrChangingChapter() {
        var selected = 0
        render {
            MangaChapterPanel(
                bookTitle = title, initialTranslationGroup = "", initialPublisher = "",
                chapters = (1..11).map { MangaChapter(it.toFloat(), "第 ${it} 话", "local-$it", isCurrent = it == 1) },
                onDismiss = {}, onChapterClick = { selected = it.index.toInt() },
                onTitleEdit = { _, _, _ -> error("未进行编辑") }
            )
        }
        val label = compose.onNodeWithText(title)
        val collapsed = label.fetchSemanticsNode().size.height
        checkCopy("manga-copy")
        assertEquals(0, selected)
        assertEquals(collapsed, label.fetchSemanticsNode().size.height)
        label.performTouchInput { click() }
        assertTrue(label.fetchSemanticsNode().size.height > collapsed)
        label.performTouchInput { click() }
        compose.onNodeWithContentDescription("更新目录").performClick()
        compose.onNodeWithText("更新信息").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText("2", useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { assertEquals(2, selected) }
    }

    @Test fun novelTitleLeavesQuickTapAndSwipeToPager() {
        var taps = 0
        lateinit var pager: PagerState
        render {
            DisposableEffect(Unit) {
                val previous = GlobalData.displayMetrics
                GlobalData.displayMetrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
                onDispose { GlobalData.displayMetrics = previous }
            }
            pager = rememberPagerState(pageCount = { 2 })
            HorizontalPager(state = pager, modifier = Modifier.pointerInput(Unit) {
                detectTapGestures(onTap = { taps++ })
            }) { page ->
                ContentViewer(
                    data = Content("读到这一页时，窗外的雨已经停了。", ContentType.TEXT, "第 ${page + 1} 章"),
                    currentPage = page + 1, pageCount = 2, nightMode = false,
                    backgroundColor = MaterialTheme.colorScheme.background, bookTitle = title
                )
            }
        }
        checkCopy("novel-copy")
        assertEquals(0, taps)
        val label = compose.onNodeWithText(title)
        label.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, taps) }
        label.performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(1, pager.currentPage)
            assertEquals(listOf(title), copied)
        }
    }
}
