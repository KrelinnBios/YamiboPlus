package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionOption
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionSnapshot
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactor

class BlogReactorListTest {
    @get:Rule val compose = createComposeRule()
    private var opened: String? = null

    @Test
    fun existingReactionDisablesEveryOptionOnlyForThatViewer() {
        val viewer = mutableStateOf("42")
        val labels = listOf("路过", "雷人", "握手", "鲜花", "鸡蛋")
        val snapshot = BlogReactionSnapshot(
            options = labels.mapIndexed { i, label ->
                BlogReactionOption((i + 1).toString(), label, if (i == 3) 1 else 0, "")
            },
            totalCount = 1,
            reactors = listOf(BlogReactor("42", "测试用户", null, "鲜花"))
        )
        compose.setContent {
            MaterialTheme {
                BlogReactionPanel(snapshot, false, null, "7", viewer.value, {}, {})
            }
        }
        compose.onNodeWithText("你已表态").assertIsDisplayed()
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        labels.forEach { compose.onNode(hasText(it) and button).assertIsNotEnabled() }
        compose.runOnIdle { viewer.value = "43" }
        labels.forEach { compose.onNode(hasText(it) and button).assertIsEnabled() }
    }

    @Test
    fun threeRowsExpandAndCollapseWithoutLosingProfileLinks() {
        val reactors = (1..5).map { BlogReactor(it.toString(), "测试用户姓名$it", null, "鲜花") }
        show(mutableStateOf(175.dp), reactors)
        reactors.take(3).forEach { compose.onNodeWithText(it.name).assertIsDisplayed() }
        compose.onNodeWithText(reactors[3].name).assertIsNotDisplayed()
        compose.onNodeWithText("查看全部").performClick()
        compose.onNodeWithText(reactors[4].name).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("5", opened) }
        compose.onNodeWithText("收起").performClick()
        compose.onNodeWithText(reactors[3].name).assertIsNotDisplayed()
    }

    @Test
    fun exactlyThreeRowsDoesNotShowMoreButton() {
        val reactors = (1..3).map { BlogReactor("", "测试用户姓名$it", null, "鲜花") }
        show(mutableStateOf(175.dp), reactors)
        reactors.forEach { compose.onNodeWithText(it.name).assertIsDisplayed() }
        compose.onNodeWithText("查看全部").assertDoesNotExist()
    }

    @Test
    fun limitFollowsActualWidthRatherThanNumberOfChips() {
        val width = mutableStateOf(315.dp)
        val reactors = (1..6).map { BlogReactor("", "示例用户名$it", null, "鲜花") }
        show(width, reactors)
        val first = compose.onNodeWithText(reactors[0].name).getUnclippedBoundsInRoot()
        val second = compose.onNodeWithText(reactors[1].name).getUnclippedBoundsInRoot()
        val third = compose.onNodeWithText(reactors[2].name).getUnclippedBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(third.top > first.top)
        compose.onNodeWithText(reactors.last().name).assertIsDisplayed()
        compose.onNodeWithText("查看全部").assertDoesNotExist()
        compose.runOnIdle { width.value = 164.dp }
        compose.onNodeWithText(reactors.last().name).assertIsNotDisplayed()
        compose.onNodeWithText("查看全部").assertIsDisplayed()
    }

    private fun show(width: androidx.compose.runtime.State<Dp>, reactors: List<BlogReactor>) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(width.value)) {
                    BlogReactorList(reactors) { opened = it }
                }
            }
        }
    }
}
