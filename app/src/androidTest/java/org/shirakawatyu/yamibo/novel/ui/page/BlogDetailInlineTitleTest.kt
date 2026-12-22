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
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import org.shirakawatyu.yamibo.novel.bean.space.BlogDetail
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
        assertFullLabel("随笔")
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
    fun longCategoryAndVisibilityStayCompleteWithLargeFont() {
        val category = "这是一个非常长的分类名需要换行才能完整显示"
        show(category, "仅好友可见", 1.65f)
        assertFullLabel(category)
        assertFullLabel("仅好友可见")
        val layout = titleLayout()
        val badges = layout.placeholderRects.map { checkNotNull(it) }
        assertEquals(2, badges.size)
        assertTrue(badges.toString(), badges.last().top >= badges.first().bottom)
        assertEquals(0f, layout.getLineLeft(layout.lineCount - 1), 0.5f)
    }

    private fun assertFullLabel(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertTrue(!layout.hasVisualOverflow)
        assertTrue(!layout.isLineEllipsized(layout.lineCount - 1))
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
    @Test
    fun headerShowsThemeMetricIconsAndCountsWithoutOverlap() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                MaterialTheme {
                    Box(Modifier.width(280.dp)) {
                        BlogDetailHeader(
                            detail = BlogDetail(
                                blogId = "1",
                                ownerUid = "",
                                category = "",
                                title = "Example",
                                authorName = "LongAuthorNameForNarrowScreen",
                                authorAvatarUrl = null,
                                time = "2026-12-22 16:36",
                                viewCount = "123456",
                                commentCount = "0",
                                blocks = emptyList(),
                                comments = emptyList()
                            ),
                            onOpenAuthor = {}
                        )
                    }
                }
            }
        }
        val views = compose.onNodeWithContentDescription("浏览次数", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val comments = compose.onNodeWithContentDescription("评论数", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val viewCount = compose.onNodeWithText("123456", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val commentCount = compose.onNodeWithText("0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val author = compose.onNodeWithText("LongAuthorNameForNarrowScreen", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(views.bottom <= comments.top)
        assertTrue(views.right <= viewCount.left)
        assertTrue(comments.right <= commentCount.left)
        assertTrue(author.right <= views.left)
        assertEquals(views.left, comments.left, 1f)
        assertEquals(viewCount.left, commentCount.left, 1f)
        val upper = compose.onNodeWithText("123456", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val lower = compose.onNodeWithText("0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(lower.top - upper.bottom <= 4.dp)
        assertTrue(lower.top >= upper.bottom)
    }


    @Test
    fun headerMetricsRemainCompactAtDefaultFontSize() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(280.dp)) {
                    BlogDetailHeader(
                        BlogDetail(
                            blogId = "1", ownerUid = "", category = "", title = "Example",
                            authorName = "Author", authorAvatarUrl = null, time = "2026-12-22 16:36",
                            viewCount = "194", commentCount = "0", blocks = emptyList(), comments = emptyList()
                        ),
                        onOpenAuthor = {}
                    )
                }
            }
        }
        val a = compose.onNodeWithText("194", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText("0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(b.top >= a.bottom)
        assertTrue(b.top - a.bottom <= 4.dp)
    }
}
