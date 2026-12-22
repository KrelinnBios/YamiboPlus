package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRatingSummary

class ForumRatingCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun previewLinkUsesNaturalHeightAndRetainsFullCardTapTarget() {
        val summary = ForumPostRatingSummary(
            participantText = "Participants 24",
            scoreText = "Points +39",
            ratings = (1..4).map { ForumPostRating("User $it", "+1", "Reason") }
        )
        var opened = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                MaterialTheme {
                    Box(Modifier.width(280.dp).testTag("rating-card")) {
                        ForumPostRatingV2(summary) { if (it == summary) opened++ }
                    }
                }
            }
        }
        val card = compose.onNodeWithTag("rating-card").getUnclippedBoundsInRoot()
        val link = compose.onNodeWithText("查看全部评分", useUnmergedTree = true)
        val bounds = link.getUnclippedBoundsInRoot()
        assertTrue(card.bottom - bounds.bottom <= 10.dp)
        assertTrue(card.bottom - card.top > 48.dp)
        link.performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, opened) }
    }
}
