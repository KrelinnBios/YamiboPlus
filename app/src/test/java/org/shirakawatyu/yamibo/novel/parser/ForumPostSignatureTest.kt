package org.shirakawatyu.yamibo.novel.parser

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock

class ForumPostSignatureTest {
    private val origin = "https://bbs.yamibo.com"

    @Test fun keepsPostImagesSeparateFromEmbeddedOrSiblingSignatures() {
        val body = Jsoup.parseBodyFragment(
            """
            <div id="pid1">
              <div class="message"><p>Message</p><img src="/body.jpg">
                <div class="sign"><div class="signature"><img src="/sign.jpg"></div></div>
              </div>
              <div class="signature">Profile text</div>
            </div>
            """.trimIndent(), origin
        )
        val (post, signature) = ForumApiParser.parsePostSections(
            body.selectFirst(".message")!!, body.getElementById("pid1")!!
        )
        assertEquals(listOf("$origin/body.jpg"), post.filterIsInstance<ForumPostBlock.Image>().map { it.url })
        assertEquals(listOf("$origin/sign.jpg"), signature.filterIsInstance<ForumPostBlock.Image>().map { it.url })
        assertTrue(signature.any { it is ForumPostBlock.Text })
    }

    @Test fun ignoresQuoteMarkersAndDoesNotCreateEmptySignature() {
        val message = Jsoup.parseBodyFragment(
            """<div class="quote"><div class="sign">Quoted</div></div><img src="/regular.jpg"><div class="sign"><br></div>""",
            origin
        ).body()
        val (post, signature) = ForumApiParser.parsePostSections(message)
        assertTrue(post.any { it is ForumPostBlock.Image })
        assertFalse(signature.any { it is ForumPostBlock.Image })
        assertTrue(signature.isEmpty())
    }
}
