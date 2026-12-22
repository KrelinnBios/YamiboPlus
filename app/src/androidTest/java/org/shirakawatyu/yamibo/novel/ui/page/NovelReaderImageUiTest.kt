package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.ui.vm.markReaderEmbeddedChapterHeadings
import org.shirakawatyu.yamibo.novel.ui.vm.splitReaderEmbeddedChapterSegments
import org.shirakawatyu.yamibo.novel.ui.widget.reader.ContentViewer
import org.shirakawatyu.yamibo.novel.util.reader.ChineseConvertUtil
import org.shirakawatyu.yamibo.novel.util.reader.ReaderImageMarkup
import java.io.File

class NovelReaderImageUiTest {
    @get:Rule val compose = createComposeRule()

    private fun illustration(filename: String, bg: Int, label: String): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, filename)
        val bitmap = Bitmap.createBitmap(800, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 48f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(label, 400f, 136f, paint)
        file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
        return file
    }

    @Test fun convertedChapterMarkersAndBothImagesRenderInOriginalOrder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val base = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=1"
        val fixture = """
          <div class="message">
            <strong>${"\u7b2c\u4e00\u7ae0"} ${"\u6e2c\u8a66"}</strong><br>
            ${"\u5716\u7247\u4e4b\u524d"}<br>
            <ignore_js_op><img id="aimg_1" data-src="/data/attachment/forum/one.png" src="/static/image/common/none.gif"><div class="aimg_tip">metadata 1.png</div></ignore_js_op>
            ${"\u5169\u5f35\u5716\u7247\u4e4b\u9593"}<br>
            <img zsrc="/data/attachment/forum/two.png">
            ${"\u5716\u7247\u4e4b\u5f8c"}
          </div>
        """.trimIndent()
        val clean = ReaderImageMarkup.cleanMessage(Jsoup.parse(fixture, base).selectFirst(".message")!!)
        val marked = ReaderImageMarkup.markImages(markReaderEmbeddedChapterHeadings(clean), true)
        val partsByMode = listOf(
            ChineseConvertUtil.toSimplified(marked.text, context),
            ChineseConvertUtil.toTraditional(marked.text, context)
        ).map { converted ->
            splitReaderEmbeddedChapterSegments(converted).flatMap { segment ->
                ReaderImageMarkup.contentParts(segment.text, marked.images, segment.title, segment.title != null)
            }
        }
        partsByMode.forEach { parts ->
            assertEquals(listOf(
                "https://bbs.yamibo.com/data/attachment/forum/one.png",
                "https://bbs.yamibo.com/data/attachment/forum/two.png"
            ), parts.filter { it.type == ContentType.IMG }.map { it.data })
            assertTrue(parts.map { it.type }.windowed(3).any {
                it == listOf(ContentType.IMG, ContentType.TEXT, ContentType.IMG)
            })
            assertTrue(parts.none { it.data.contains("metadata") || it.data.contains("YAMIBO_READER_IMG") })
        }
        val blue = illustration("novel-fixture-one.png", android.graphics.Color.rgb(28, 97, 172), "Illustration 1")
        val green = illustration("novel-fixture-two.png", android.graphics.Color.rgb(18, 135, 87), "Illustration 2")
        val images = mapOf(
            marked.images[0] to blue,
            marked.images[1] to green
        )
        val parts = partsByMode.first()
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color(0xFFF9F4D3), onBackground = Color(0xFF531500))) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(14.dp).testTag("novel-images"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Novel reader - local attachment fixture")
                    parts.forEachIndexed { index, content ->
                        if (content.type == ContentType.IMG) {
                            Box(Modifier.fillMaxWidth().height(125.dp)) {
                                ContentViewer(
                                    data = content.copy(data = images.getValue(content.data).toURI().toString()),
                                    currentPage = index,
                                    pageCount = parts.size,
                                    nightMode = false,
                                    backgroundColor = MaterialTheme.colorScheme.background,
                                    isVerticalMode = true
                                )
                            }
                        } else {
                            Text(content.data, color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            }
        }
        compose.onAllNodesWithContentDescription("Image Content").assertCountEquals(2)
        val root = compose.onNodeWithTag("novel-images")
        fun countPixels(): Pair<Int, Int> {
            val pixels = root.captureToImage().toPixelMap()
            var blueCount = 0
            var greenCount = 0
            for (y in 0 until pixels.height step 8) {
                for (x in 0 until pixels.width step 8) {
                    val color = pixels[x, y]
                    if (color.blue > .5f && color.green < .5f && color.red < .25f) blueCount++
                    if (color.green > .45f && color.blue < .45f && color.red < .25f) greenCount++
                }
            }
            return blueCount to greenCount
        }
        compose.waitUntil(8_000) { countPixels().let { it.first > 30 && it.second > 30 } }
        File(context.filesDir, "novel-image-fixture.png").outputStream().use {
            assertTrue(root.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
