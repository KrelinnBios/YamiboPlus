package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ForumPostFooterTest {
    @get:Rule val compose = createComposeRule()
    private val date = "2026-6-12 07:03"
    private val labels = listOf("评分", "点评", "回复", "分享", "置顶")
    private var clicked: String? = null

    @Test
    fun editedTimestampEllipsizesAndAllActionsStayOnOneRow() {
        show(220.dp)
        val time = compose.onNodeWithText(date, substring = true)
        val timeBounds = time.getUnclippedBoundsInRoot()
        val layouts = mutableListOf<TextLayoutResult>()
        time.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.single().isLineEllipsized(0))
        val actions = labels.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() }
        assertTrue(actions.first().top < timeBounds.bottom && timeBounds.right <= actions.first().left)
        assertTrue(actions.all { it.top == actions.first().top })
        assertSingleLineActions()
        compose.onNodeWithText("置顶").performClick()
        compose.runOnIdle { assertEquals("置顶", clicked) }
    }

    @Test
    fun largeFontScrollsActionsHorizontallyWithoutAddingARow() {
        show(150.dp, fontScale = 2f)
        val footer = compose.onNodeWithTag("footer").getUnclippedBoundsInRoot()
        val first = compose.onNodeWithText("评分")
        val last = compose.onNodeWithText("置顶")
        first.assertIsDisplayed()
        val firstBounds = first.getUnclippedBoundsInRoot()
        last.performScrollTo().assertIsDisplayed()
        val lastBounds = last.getUnclippedBoundsInRoot()
        assertEquals(firstBounds.top, lastBounds.top)
        assertEquals(firstBounds.bottom, lastBounds.bottom)
        assertEquals(footer.bottom, lastBounds.bottom)
        assertSingleLineActions()
        last.performClick()
        compose.runOnIdle { assertEquals("置顶", clicked) }
    }

    @Test
    fun uneditedFooterKeepsActionsOnOneRow() {
        show(280.dp, editedAt = null)
        val footer = compose.onNodeWithTag("footer").getUnclippedBoundsInRoot()
        val first = compose.onNodeWithText("评分").getUnclippedBoundsInRoot()
        val last = compose.onNodeWithText("置顶").getUnclippedBoundsInRoot()
        assertEquals(first.top, last.top)
        assertEquals(footer.top, first.top)
        assertEquals(footer.right, last.right)
        assertSingleLineActions()
    }

    @Test
    fun timestampAndActionsStayInlineWhenTheyFit() {
        show(300.dp)
        val time = compose.onNodeWithText(date, substring = true).getUnclippedBoundsInRoot()
        val first = compose.onNodeWithText("评分").getUnclippedBoundsInRoot()
        val last = compose.onNodeWithText("置顶").getUnclippedBoundsInRoot()
        assertEquals(first.top, last.top)
        assertTrue(first.top < time.bottom && first.left >= time.right)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(date, substring = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(!layouts.single().isLineEllipsized(0))
        assertSingleLineActions()
    }

    private fun show(width: Dp, fontScale: Float = 1f, editedAt: String? = date) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                MaterialTheme {
                    Box(Modifier.width(width)) {
                        ForumPostFooter(editedAt, Modifier.testTag("footer")) {
                            labels.forEach { label -> SmallActionText(label, onClick = { clicked = label }) }
                        }
                    }
                }
            }
        }
    }

    private fun assertSingleLineActions() {
        labels.forEach { label ->
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            assertEquals(label, 1, layout.lineCount)
            assertTrue(label + " ellipsis, size " + layout.size, !layout.isLineEllipsized(0))
            assertEquals(label, label.length, layout.getLineEnd(0, visibleEnd = true))
        }
    }
}
