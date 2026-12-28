package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumComment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRatingSummary
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme

class ForumRatingCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun viewAllRatingsMovesToHeaderRightMatchingCommentsAndKeepsFullCardTap() {
        val summary = ForumPostRatingSummary(
            participantText = "参与人数 24",
            scoreText = "积分 +39",
            ratings = (1..4).map { ForumPostRating("用户 $it", "+1", "感谢分享") }
        )
        val comments = listOf(
            ForumComment("1", "白露", createdAt = "2026-12-28 12:00", message = "第一条点评"),
            ForumComment("2", "山茶", createdAt = "2026-12-28 12:03", message = "第二条点评"),
            ForumComment("3", "小满", createdAt = "2026-12-28 12:06", message = "第三条点评"),
            ForumComment("4", "流萤", createdAt = "2026-12-28 12:10", message = "第四条点评")
        )
        var opened = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                _300文学Theme {
                    Column(
                        Modifier
                            .width(320.dp)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(12.dp)
                            .testTag("rating-and-comments"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.testTag("rating-card")) {
                            ForumPostRatingV2(summary) { if (it == summary) opened++ }
                        }
                        ForumCommentsV2(comments) {}
                    }
                }
            }
        }
        val image = compose.onNodeWithTag("rating-and-comments").captureToImage()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "rating-and-comments.png").outputStream().use {
            assertTrue(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }

        val card = compose.onNodeWithTag("rating-card").getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("评分", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val link = compose.onNodeWithText("查看全部评分", useUnmergedTree = true)
        val linkBounds = link.getUnclippedBoundsInRoot()
        val firstRow = compose.onNodeWithText("用户 1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val commentMore = compose.onNodeWithText("查看更多点评", useUnmergedTree = true).getUnclippedBoundsInRoot()

        // 与评分标题同一行并位于右上角
        val titleCenterY = (title.top + title.bottom) / 2f
        val linkCenterY = (linkBounds.top + linkBounds.bottom) / 2f
        assertTrue("link should align with title row: title=$title link=$linkBounds", abs((titleCenterY - linkCenterY).value) <= 4f)
        assertTrue("link should be to the right of title", linkBounds.left > title.right)
        assertTrue("link should sit near right edge of card", card.right - linkBounds.right <= 12.dp)
        assertTrue("link should be above first rating row", linkBounds.bottom < firstRow.top)
        // 与「查看更多点评」同高同右对齐
        assertEquals((commentMore.bottom - commentMore.top).value, (linkBounds.bottom - linkBounds.top).value, 1.5f)
        assertEquals(commentMore.right.value, linkBounds.right.value, 1.5f)

        link.performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, opened) }
        compose.onNodeWithText("用户 1", useUnmergedTree = true).performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(2, opened) }
    }

    @Test fun viewAllRatingsHiddenWhenWithinPreviewLimitButCardStillOpens() {
        val summary = ForumPostRatingSummary(
            participantText = "参与人数 3",
            scoreText = "积分 +3",
            ratings = (1..RATINGS_PREVIEW_LIMIT).map { ForumPostRating("用户 $it", "+1", "不错") }
        )
        var opened = 0
        compose.setContent {
            _300文学Theme {
                Column(Modifier.width(300.dp).testTag("rating-card-small")) {
                    ForumPostRatingV2(summary) { if (it == summary) opened++ }
                }
            }
        }
        compose.onNodeWithText("查看全部评分", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("评分", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("rating-card-small").performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, opened) }
    }
}
