package org.shirakawatyu.yamibo.novel.util.forum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.ForumApiParser

class ForumReplyPinTest {
    private val source = "https://bbs.yamibo.com/forum.php?mod=topicadmin&action=stickreply"
    private val html = """
        <form method="post" action="forum.php?mod=topicadmin&amp;action=stickreply&amp;modsubmit=yes">
          <input type="hidden" name="fid" value="33">
          <input type="hidden" name="tid" value="21">
          <input type="hidden" name="topiclist[]" value="7">
          <input type="hidden" name="formhash" value="test-form-token">
          <input type="radio" name="stickreply" value="1" checked>
          <input type="radio" name="stickreply" value="0">
          <input type="checkbox" name="sendreasonpm" value="1" checked>
        </form>
    """.trimIndent()

    @Test fun usesTheSingleVerifiedFloorAndDoesNotRequestPrivateNotification() {
        val form = parseForumReplyPinForm(html, source, "21", "33", "7", "9", 1)
        assertEquals(setOf("0", "1"), form.options)
        assertEquals("1", form.submission(true).toMap()["stickreply"])
        val removal = form.submission(false)
        assertEquals("0", removal.toMap()["stickreply"])
        assertEquals("0", removal.toMap()["sendreasonpm"])
        assertEquals(listOf("topiclist[]" to "7"), removal.filter { it.first == "topiclist[]" })
    }

    @Test fun identifiesPinnedCopiesByTheForumProvidedPostNumberMarker() {
        val firstPage = """
            <div class="pi"><a id="postnum7"><img src="/static/image/common/settop.png" title="置顶回复">4楼</a></div>
            <div class="pi"><a id="postnum8"><em>5</em>楼</a></div>
            <div class="pi"><a id="postnum7"><em>4</em>楼</a></div>
        """.trimIndent()
        val pinned = pinnedReplyIdsFromFirstPage(firstPage)
        assertEquals(setOf("7"), pinned)
        val page = ForumApiParser.parseDesktopPostPage(
            firstPage + """
                <div id="post_1"><div id="postmessage_1">主楼</div></div>
                <div id="post_7"><div id="postmessage_7">置顶回复</div></div>
                <div id="post_8"><div id="postmessage_8">普通回复</div></div>
            """, "21", 1
        )
        assertEquals(listOf(false, true, false), page.posts.map { it.isPinnedReply })
        val attached = parseForumReplyPinForm(html, source, "21", "33", "7", "9", 1, "7" in pinned)
        assertEquals(true, attached.isPinned)
        assertEquals(false, parseForumReplyPinForm(html, source, "21", "33", "7", "9", 1).isPinned)
    }

    @Test fun rejectsWrongFloorAndOffsiteForm() {
        assertThrows(IllegalArgumentException::class.java) {
            parseForumReplyPinForm(html, source, "21", "33", "8", "9", 1)
        }
        val offsite = html.replace("forum.php?mod=", "https://example.invalid/forum.php?mod=")
        assertThrows(IllegalStateException::class.java) {
            parseForumReplyPinForm(offsite, source, "21", "33", "7", "9", 1)
        }
    }
}
