package org.shirakawatyu.yamibo.novel.util.forum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.ui.vm.appendUploadedImageCode
import org.shirakawatyu.yamibo.novel.ui.vm.mergeAttachmentFormFields
import org.shirakawatyu.yamibo.novel.ui.vm.removeUploadedImageCode

class DiscuzFormAndUploadTest {
    @Test
    fun parseForm_preservesTextareaNewlinesChoicesAndSkipsFileSubmit() {
        val html = """
            <form action="forum.php?mod=post&amp;action=newthread&amp;fid=33" method="post">
              <input type="hidden" name="formhash" value="abc987">
              <input type="file" name="Filedata">
              <input type="submit" name="topicsubmit" value="发表">
              <select name="typeid">
                <option value="0">选择分类</option>
                <option value="411" selected>水库科研</option>
              </select>
              <textarea name="message">第一行
第二行</textarea>
            </form>
        """.trimIndent()

        val form = DiscuzFormClient.parseForm(html, "https://bbs.yamibo.com/forum.php", "textarea[name=message]")
        assertTrue(form.action.contains("mobile=no"))
        assertEquals("abc987", form["formhash"])
        assertEquals("第一行\n第二行", form["message"])
        assertEquals(listOf("0" to "选择分类", "411" to "水库科研"), form.choices["typeid"])
        assertEquals(null, form["Filedata"])
        assertEquals(null, form["topicsubmit"])

        val updated = form.with(
            values = mapOf("message" to "新正文", "topicsubmit" to "true"),
            repeated = listOf("polloption[]" to "A", "polloption[]" to "B")
        )
        assertEquals("新正文", updated["message"])
        assertEquals("true", updated["topicsubmit"])
        assertEquals(listOf("A", "B"), updated.fields.filter { it.first == "polloption[]" }.map { it.second })
    }

    @Test
    fun requireActionSuccess_handlesCdataSucceedAndError() {
        DiscuzFormClient.requireActionSuccess(
            body = """<root><![CDATA[<script>succeedhandle_fastpost('thread-1-1-1.html', '回复成功', {});</script>]]></root>""",
            postedUrl = "https://bbs.yamibo.com/forum.php?inajax=1",
            finalUrl = "https://bbs.yamibo.com/forum.php?inajax=1"
        )

        val err = runCatching {
            DiscuzFormClient.requireActionSuccess(
                body = """<root><![CDATA[<script>errorhandle_fastpost('抱歉，您的帖子小于 21 个字符', {});</script>]]></root>""",
                postedUrl = "https://bbs.yamibo.com/forum.php?inajax=1",
                finalUrl = "https://bbs.yamibo.com/forum.php?inajax=1"
            )
        }.exceptionOrNull()
        assertTrue(err is IllegalStateException)
        assertEquals("抱歉，您的帖子小于 21 个字符", err?.message)
    }

    @Test
    fun forumImageUploader_parsesTicketAttachmentAndAlbumResponses() {
        val ticket = ForumImageUploader.parseUploadTicket(
            """<script>var upload = new SWFUpload({ post_params: {"uid":"12345", "hash":"deadbeef99"} });</script>"""
        )
        assertEquals("12345", ticket.uid)
        assertEquals("deadbeef99", ticket.hash)

        val uploaded = ForumImageUploader.parseAttachmentUploadResponse(
            "DISCUZUPLOAD|1|0|987654|1|202608/test.jpg|test.jpg|0"
        )
        assertEquals("987654", uploaded.id)
        assertEquals("[attachimg]987654[/attachimg]", uploaded.code)
        assertEquals("", uploaded.formFields["attachnew[987654][description]"])

        val err = runCatching {
            ForumImageUploader.parseAttachmentUploadResponse("DISCUZUPLOAD|1|6|0|0||test.jpg|0")
        }.exceptionOrNull()
        assertEquals("今日可上传附件数量已达上限", err?.message)

        val album = ForumImageUploader.parseAlbumUploadResponse(
            """{"picid":"7788","url":"data/attachment/album/a.jpg","bigimg":"data/attachment/album/a_big.jpg"}"""
        )
        assertEquals("7788", album.id)
        assertEquals("https://bbs.yamibo.com/data/attachment/album/a_big.jpg", album.url)
        assertEquals("""<img src="https://bbs.yamibo.com/data/attachment/album/a_big.jpg">""", album.code)
        assertEquals("7788", album.formFields["picids[7788]"])
    }

    @Test
    fun parseForm_extractsUploadTicketAndEditorHelpersManageAttachmentCodes() {
        val html = """
            <form action="forum.php?mod=post&amp;action=newthread&amp;fid=33" method="post">
              <input type="hidden" name="formhash" value="hash1">
              <textarea name="message"></textarea>
            </form>
            <script>var upload = new SWFUpload({ post_params: {"uid":"9988", "hash":"ticket77"} });</script>
        """.trimIndent()
        val form = DiscuzFormClient.parseForm(html, "https://bbs.yamibo.com/forum.php", "textarea[name=message]")
        assertNotNull(form.uploadTicket)
        assertEquals("9988", form.uploadTicket?.uid)
        assertEquals("ticket77", form.uploadTicket?.hash)

        val img1 = ForumImageUploader.parseAttachmentUploadResponse("DISCUZUPLOAD|1|0|101|1|a.jpg|a.jpg|0")
        val img2 = ForumImageUploader.parseAttachmentUploadResponse("DISCUZUPLOAD|1|0|202|1|b.jpg|b.jpg|0")
        val body1 = appendUploadedImageCode("正文内容", img1.code)
        assertEquals("正文内容\n[attachimg]101[/attachimg]", body1)
        assertEquals(body1, appendUploadedImageCode(body1, img1.code))
        val body2 = appendUploadedImageCode(body1, img2.code)
        assertEquals("正文内容\n[attachimg]202[/attachimg]", removeUploadedImageCode(body2, img1.code))

        val fields = mergeAttachmentFormFields(listOf(img1, img2))
        assertEquals("", fields["attachnew[101][description]"])
        assertEquals("", fields["attachnew[202][description]"])
    }
}
