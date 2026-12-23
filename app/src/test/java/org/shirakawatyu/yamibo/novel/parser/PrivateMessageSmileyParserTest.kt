package org.shirakawatyu.yamibo.novel.parser

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.*
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageBubble
import org.shirakawatyu.yamibo.novel.repository.reconcilePending
import org.shirakawatyu.yamibo.novel.ui.page.insertPrivateMessageSmiley
import org.shirakawatyu.yamibo.novel.ui.page.privateMessageSmileyImages

class PrivateMessageSmileyParserTest {
    private val url = "https://bbs.yamibo.com/home.php?mod=space&do=pm&subop=view&touid=8"
    private val smileyUrl = "https://bbs.yamibo.com/static/image/smiley/comcom/7.gif"
    private val content = """Hi<img src="/static/image/smiley/comcom/7.gif" alt="smile">bye"""

    @Test fun desktopPreservesSmileyOrderAndReconcilesPending() {
        val html = """
            <div id="pm_ul"><dl id="pmlist_1"><dd class="ptm">
                <span class="xi2 xw1">\u60a8</span><br>${content}<br><span class="xg1">2026-12-22 10:00</span>
            </dd></dl></div>
            <form id="pmform"><input name="topmuid" value="8"></form>
        """.trimIndent().replace("\\u60a8", "\u60a8")
        val conversation = SpaceDesktopParser.parsePrivateMessageConversation(html, url)
        val message = conversation.messages.single()
        assertEquals("Hi[em:7:]bye", message.content)
        assertEquals(2, message.contentImages.single().offset)
        assertEquals(smileyUrl, message.contentImages.single().url)
        assertEquals("[em:7:]", message.contentImages.single().alternateText)
        assertTrue(message.isSelf)
        val pending = conversation.copy(messages = listOf(
            PrivateMessageBubble(true, "", null, "Hi[em:7:]bye", "", pending = true)
        ))
        assertEquals(conversation, conversation.reconcilePending(pending))
    }

    @Test fun mobilePreservesImagesInOrderAndOnlyTrustsForumSmileys() {
        val html = """
            <div class="msgbox"><div class="friend_msg"><div class="dialog_c">
                ${content}<img src="https://evil.test/static/image/smiley/comcom/8.gif" alt="external">
                <img src="/static/image/smiley/comcom/9.gif">
            </div></div></div>
            <form id="pmform"><input name="touid" value="8"></form>
        """.trimIndent()
        val message = SpaceMobileParser.parsePrivateMessageConversation(html, url).messages.single()
        assertEquals(listOf(smileyUrl, smileyUrl.replace("7.gif", "9.gif")), message.contentImages.map { it.url })
        assertTrue(message.content.contains("external"))
        assertTrue(message.content.contains("Hi[em:7:]bye"))
        message.contentImages.forEach { image ->
            assertEquals(image.alternateText, message.content.substring(image.offset, image.offset + image.alternateText.length))
        }
    }

    @Test fun pickerReplacesSelectionAndPendingImagesComeFromKnownTokens() {
        val inserted = insertPrivateMessageSmiley(TextFieldValue("abCD", TextRange(1, 3)), "[em:7:]")
        assertEquals("a[em:7:]D", inserted.text)
        assertEquals(TextRange(8), inserted.selection)
        assertEquals(inserted, insertPrivateMessageSmiley(inserted, "[em:31:]"))
        val images = privateMessageSmileyImages("a[em:7:]b[em:30:]c[em:31:]")
        assertEquals(listOf(1, 9), images.map { it.offset })
        assertEquals(listOf(smileyUrl, smileyUrl.replace("7.gif", "30.gif")), images.map { it.url })
    }
}