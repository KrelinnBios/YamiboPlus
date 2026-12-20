package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BlogDetailInlineTitleTest {
    @get:Rule val compose = createComposeRule()
    private val title = "这是一条用来测试日志分类标签和标题换行的长标题，第二行应从左边开始。"

    @Test
    fun categoryOnlyTakesWidthOnFirstLine() {
        show("随笔")
        val layout = titleLayout()
        val badge = checkNotNull(layout.placeholderRects.single())
        assertTrue(badge.center.y in layout.getLineTop(0)..layout.getLineBottom(0))
        val titleStart = layout.layoutInput.text.text.indexOf(title)
        assertEquals(0, layout.getLineForOffset(titleStart))
        assertTrue(layout.getHorizontalPosition(titleStart, true) >= badge.right)
        assertTrue(layout.lineCount > 1)
        assertEquals(0f, layout.getLineLeft(1), 0.5f)
    }

    @Test
    fun bothBadgesFitOnFirstLineEvenWithLargeFont() {
        show("这是一个非常长的分类名", "仅好友可见", 1.65f)
        val layout = titleLayout()
        val badges = layout.placeholderRects.map { checkNotNull(it) }
        assertEquals(2, badges.size)
        assertTrue(badges.all { it.center.y in layout.getLineTop(0)..layout.getLineBottom(0) })
        assertEquals(0, layout.getLineForOffset(layout.layoutInput.text.text.indexOf(title)))
        assertTrue(layout.lineCount > 1)
        assertEquals(0f, layout.getLineLeft(1), 0.5f)
    }

    @Test
    fun noBadgesLeavesTitleUnindented() {
        show("")
        val layout = titleLayout()
        assertTrue(layout.placeholderRects.isEmpty())
        assertEquals(title, layout.layoutInput.text.text)
        assertEquals(0f, layout.getLineLeft(0), 0.5f)
    }

    private fun show(category: String, visibility: String = "", fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MaterialTheme {
                    Box(Modifier.width(280.dp)) {
                        BlogDetailInlineTitle(title, category, visibility)
                    }
                }
            }
        }
    }

    private fun titleLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(title, substring = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }
}
