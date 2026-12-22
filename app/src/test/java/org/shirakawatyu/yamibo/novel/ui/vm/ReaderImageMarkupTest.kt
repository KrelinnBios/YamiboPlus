package org.shirakawatyu.yamibo.novel.ui.vm

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.parser.ThreadHtmlParser
import org.shirakawatyu.yamibo.novel.util.reader.ReaderImageMarkup

class ReaderImageMarkupTest {
    private val base = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=1"
    private val body = """
        <div class="message">Before illustration<br>
          <ignore_js_op>
            <img id="aimg_51" zoomfile="javascript:bad()" file="/static/image/common/none.gif"
                data-src="/data/attachment/forum/one.png" src="/static/image/common/none.gif">
            <div class="tip tip_4 aimg_tip" id="aimg_51_menu">
              1.png (616.11 KB, downloaded 1 times)
              <a href="forum.php?mod=attachment&amp;aid=abc123">download attachment</a>
            </div>
          </ignore_js_op>
          After illustration<br>
          <img src="/static/image/smiley/yami/01.gif">
          <img zsrc="//bbs.yamibo.com/data/attachment/forum/two.png"
            src="/static/image/common/none.gif">
          Final paragraph
        </div>
    """.trimIndent()

    @Test fun inlineLazySourcesKeepTheirOriginalOrderAndRemoveAttachmentPopup() {
        val message = Jsoup.parse(body, base).selectFirst(".message")!!
        val clean = ReaderImageMarkup.cleanMessage(message)
        val marked = ReaderImageMarkup.markImages(clean, true)
        val segments = splitReaderEmbeddedChapterSegments(marked.text)
        val contents = segments.flatMapIndexed { index, segment ->
            ReaderImageMarkup.contentParts(segment.text, marked.images, "Chapter", index == 0)
        }
        assertEquals(listOf(ContentType.TEXT, ContentType.IMG, ContentType.TEXT, ContentType.IMG, ContentType.TEXT), contents.map { it.type })
        assertEquals(listOf(
            "Before illustration",
            "https://bbs.yamibo.com/data/attachment/forum/one.png",
            "After illustration",
            "https://bbs.yamibo.com/data/attachment/forum/two.png",
            "Final paragraph"
        ), contents.map { it.data.trim() })
        assertTrue(contents.first().chapterStart)
        assertTrue(contents.drop(1).none { it.chapterStart })
        val withoutImages = ReaderImageMarkup.markImages(clean, false)
        assertTrue(withoutImages.images.isEmpty())
        assertTrue(withoutImages.text.contains("After illustration"))
        assertFalse(withoutImages.text.contains("616.11"))
        assertFalse(withoutImages.text.contains("download attachment"))
    }

    @Test fun outerAttachmentsAndImageOnlyAuthorPostsAreIncludedWithoutDuplicatesOrForeignImages() {
        val chapter = "Chapter narrative. ".repeat(40)
        val html = """
          <div id="post_1">
            <a href="space-uid-100.html">Author</a>
            <table><tbody><tr><td class="t_f" id="postmessage_1">
              $chapter<img id="aimg_1" file="/data/attachment/forum/inline.jpg">
            </td></tr></tbody></table>
            <div class="pattl">
                <img id="aimg_1" file="/data/attachment/forum/inline.jpg">
                <img id="aimg_2" file="/data/attachment/forum/extra.jpg">
            </div>
            <div class="sign"><img id="aimg_3" file="/data/attachment/forum/sign.jpg"></div>
          </div>
          <div id="post_2">
            <a href="space-uid-100.html">Author</a>
            <table><tbody><tr><td class="t_f" id="postmessage_2"></td></tr></tbody></table>
            <div class="pattl"><img id="aimg_4" data-src="/data/attachment/forum/only.png"></div>
          </div>
          <div id="post_3">
            <a href="space-uid-200.html">Other</a>
            <table><tbody><tr><td class="t_f" id="postmessage_3">Other user</td></tr></tbody></table>
            <div class="pattl"><img id="aimg_5" file="/data/attachment/forum/foreign.png"></div>
          </div>
        """.trimIndent()
        val page = ThreadHtmlParser.parseReaderPage(html, base, expectedAuthorId = "100")
        val read = Jsoup.parse(page.combinedHtml, base)
        assertEquals(listOf(
            "https://bbs.yamibo.com/data/attachment/forum/inline.jpg",
            "https://bbs.yamibo.com/data/attachment/forum/extra.jpg",
            "https://bbs.yamibo.com/data/attachment/forum/only.png"
        ), read.select("img").map { it.attr("src") })
        assertEquals(2, read.select(".message").size)
    }

    @Test fun apiAttachmentMetadataResolvesOnlyExplicitImagesAndKeepsKnownInlinePosition() {
        val node = ReaderImageMarkup.apiMessage(
            "Before [attachimg]12[/attachimg] after [attachimg]999[/attachimg]",
            listOf(
                ReaderImageMarkup.ApiImage("12", "202603/cover.png", "data/attachment/forum/"),
                ReaderImageMarkup.ApiImage("13", "", "data/attachment/forum/"),
                ReaderImageMarkup.ApiImage("14", "unverified.png", "")
            ), base
        )
        val marked = ReaderImageMarkup.markImages(node, true)
        val pieces = ReaderImageMarkup.contentParts(marked.text, marked.images, null, false)
        assertEquals(listOf(ContentType.TEXT, ContentType.IMG, ContentType.TEXT), pieces.map { it.type })
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/202603/cover.png", pieces[1].data)
        assertFalse(marked.text.contains("999"))
        assertEquals(1, marked.images.size)
    }

    @Test fun deniedAttachmentLinksAndUnsafeImageSourcesAreNotGuessed() {
        val message = Jsoup.parse(
            """<div class="message">Read <ignore_js_op><a href="forum.php?mod=attachment&amp;aid=55">Download attachment</a></ignore_js_op>
              <img src="data:image/png;base64,a" data-src="javascript:alert(1)">
              <img src="https://user:pass@example.com/p.png">
              <img src="/static/image/common/none.gif"></div>""",
            base
        ).selectFirst(".message")!!
        assertTrue(ReaderImageMarkup.markImages(ReaderImageMarkup.cleanMessage(message), true).images.isEmpty())
        assertNull(ReaderImageMarkup.resolveImageUrl("data:image/png;base64,a", base))
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/ok.png", ReaderImageMarkup.resolveImageUrl("http://bbs.yamibo.com/data/attachment/forum/ok.png", base))
    }
}
