package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ForumImagePreviewGestureUiTest {
    @get:Rule val compose = createComposeRule()

    private fun wideFixture(): String {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "forum-preview-three-bands.png")
        val bitmap = Bitmap.createBitmap(2000, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        paint.color = android.graphics.Color.RED
        canvas.drawRect(0f, 0f, 900f, 600f, paint)
        paint.color = android.graphics.Color.GREEN
        canvas.drawRect(900f, 0f, 1100f, 600f, paint)
        paint.color = android.graphics.Color.BLUE
        canvas.drawRect(1100f, 0f, 2000f, 600f, paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file.toURI().toString()
    }

    @Test fun singleWideImageCanPanHorizontallyAfterPinch() {
        val fixture = wideFixture()
        compose.setContent {
            MaterialTheme {
                ForumImagePreviewDialog(ForumImagePreview(listOf(fixture), 0, "测试横图"), "") {}
            }
        }
        val image = compose.onNodeWithContentDescription("图片预览", useUnmergedTree = true)
        fun centerColor(): Color? = runCatching {
            val pixels = image.captureToImage().toPixelMap()
            pixels[pixels.width / 2, pixels.height / 2]
        }.getOrNull()
        compose.waitUntil(10_000) { centerColor()?.let { it.green > 0.7f && it.red < 0.3f } == true }
        image.performTouchInput {
            pinch(
                start0 = Offset(center.x - width * 0.08f, center.y),
                start1 = Offset(center.x + width * 0.08f, center.y),
                end0 = Offset(center.x - width * 0.40f, center.y),
                end1 = Offset(center.x + width * 0.40f, center.y),
                durationMillis = 600
            )
        }
        compose.waitForIdle()
        image.performTouchInput {
            swipe(Offset(width * 0.85f, center.y), Offset(width * 0.15f, center.y), durationMillis = 600)
        }
        // The center moves into the blue right-hand band: a horizontal drag really panned
        // the zoomed bitmap; it didn't get swallowed by the single-page pager.
        compose.waitUntil(5_000) { centerColor()?.let { it.blue > 0.7f && it.green < 0.3f } == true }
        assertTrue(centerColor()!!.blue > 0.7f)
        compose.onNodeWithText("1 / 1").assertIsDisplayed()
    }
    @Test fun missingImageShowsRetryInsteadOfBlackScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val missing = File(context.cacheDir, "forum-preview-missing-fixture.png").apply { delete() }
        compose.setContent {
            MaterialTheme {
                ForumImagePreviewDialog(ForumImagePreview(listOf(missing.toURI().toString()), 0, "图片"), "") {}
            }
        }
        compose.waitUntil(10_000) {
            runCatching { compose.onNodeWithText("点击重试").assertIsDisplayed() }.isSuccess
        }
        compose.onNodeWithText("图片加载失败").assertIsDisplayed()
    }
}
