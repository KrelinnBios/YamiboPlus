package org.shirakawatyu.yamibo.novel.util.forum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser

class BlogImagePublishingTest {
    private val page = "https://bbs.yamibo.com/home.php?mod=spacecp&ac=blog&mobile=no"
    private val endpoint = "misc.php?mod=swfupload&action=swfupload&operation=album"
    private val marker = """<div id="icoImg_btn_imgattachlist"></div>"""
    private fun config(url: String = endpoint, uid: String = "123") = """
        <script>
        var chooser = new SWFUpload({
            upload_url: "$url",
            post_params: {"uid" : "$uid", "hash":"someTicket12"}
        });
        </script>
    """.trimIndent()

    @Test
    fun authenticBlogImageControlEnablesOnlyItsMatchingAlbumTicket() {
        assertEquals(UploadTicket("123", "someTicket12"), BlogImagePublishing.ticket(marker + config(), page))
        assertNull(BlogImagePublishing.ticket(config(), page))
        assertNull(BlogImagePublishing.ticket(marker + config(endpoint.replace("album", "upload")), page))
        assertNull(BlogImagePublishing.ticket(marker + config("https://other.invalid/$endpoint"), page))
        assertNull(BlogImagePublishing.ticket(marker + config(), "https://other.invalid/home.php?mod=spacecp&ac=blog"))
        assertNull(BlogImagePublishing.ticket(marker + config() + config(uid = "456"), page))
    }

    @Test
    fun authenticatedBlogFormDoesNotInheritAStandaloneTicket() {
        val editor = """
            <form method="post" action="home.php?mod=spacecp&amp;ac=blog">
                <input name="subject" value="">
                <input name="formhash" value="abcd">
                <textarea name="message"></textarea>
            </form>
        """.trimIndent()
        assertNull(SpaceAccountParser.parseBlogEditorData(editor + config(), page, null).form.uploadTicket)
        assertEquals(
            UploadTicket("123", "someTicket12"),
            SpaceAccountParser.parseBlogEditorData(editor + marker + config(), page, null).form.uploadTicket
        )
    }

    @Test
    fun genuineMultipartImageControlAcceptsHiddenTicketButRejectsDisabledPicker() {
        val action = endpoint.replace("&", "&amp;")
        val form = """
            <form method="post" enctype="multipart/form-data" action="$action">
                <input type="hidden" name="uid" value="123">
                <input type="hidden" name="hash" value="someTicket12">
                <input type="file" name="Filedata">
            </form>
        """.trimIndent()
        assertEquals(UploadTicket("123", "someTicket12"), BlogImagePublishing.ticket(form, page))
        assertNull(BlogImagePublishing.ticket(form.replace("Filedata\">", "Filedata\" disabled>"), page))
    }

    @Test
    fun onlyStoredSafeImagesBecomeMarkupAndSubmitFields() {
        val image = checkNotNull(restoreDraftImage("23", "https://bbs.yamibo.com/data/image.jpg?v=1&rev=2", true))
        val unused = checkNotNull(restoreDraftImage("45", "https://bbs.yamibo.com/data/unused.jpg", true))
        val body = "<script>alert(1)</script>\n" + image.code
        assertEquals(listOf(image), BlogImagePublishing.includedIn(body, false, listOf(image, unused)))
        assertEquals(mapOf("picids[23]" to "23"), image.formFields)
        assertEquals("&lt;script&gt;alert(1)&lt;/script&gt;<br />" + image.code, BlogText(body, false).html(listOf(image, unused)))
        assertEquals(image.code, BlogText(image.code, false).html(listOf(image)))
        assertTrue(BlogText(image.code, false).html().startsWith("&lt;img"))
        val rich = "<p>" + image.code + "</p><p>文字</p>"
        assertEquals(listOf(image), BlogImagePublishing.includedIn(rich, true, listOf(image, unused)))
        assertEquals(rich, BlogText(rich, true).html(listOf(image)))
    }
}
