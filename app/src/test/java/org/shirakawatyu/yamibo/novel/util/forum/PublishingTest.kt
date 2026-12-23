package org.shirakawatyu.yamibo.novel.util.forum

import org.junit.Assert.*
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser
import org.shirakawatyu.yamibo.novel.ui.page.ForumActionUrls

class PublishingTest {
    private val newBlog = "https://bbs.yamibo.com/home.php?mod=spacecp&ac=blog&mobile=no"
    private val edit = "$newBlog&blogid=55&op=edit"
    private val formHtml = """
        <form action="search.php"><input name="srchtxt"></form>
        <form action="home.php?mod=spacecp&amp;ac=blog&amp;blogid=55" method="post">
          <input type="hidden" name="formhash" value="h55">
          <input type="text" name="subject" value="旧标题">
          <select name="classid"><option value="1" selected>随笔</option></select>
          <select name="friend"><option value="0">全站</option><option value="3" selected>仅自己</option></select>
          <textarea name="message">第一段&lt;br /&gt;第二段</textarea>
          <input type="checkbox" name="makefeed" value="1" checked>
          <input type="checkbox" name="noreply" value="1">
          <input type="checkbox" name="blocked" value="1" disabled>
          <input type="hidden" name="blogsubmit" value="true">
        </form>
    """

    @Test fun actualEntriesSeparateDraftsByTargetAndAccount() {
        val urls = listOf(newBlog, edit, ForumActionUrls.newThread("33"), ForumActionUrls.edit("72", "33", "91"))
        val targets = urls.map { requireNotNull(EditorTarget.parse(it)) }
        assertEquals(listOf("写日志", "编辑日志", "发表主题", "编辑帖子"), targets.map { it.title })
        assertEquals(8, targets.flatMap { listOf(it.draftKey("1"), it.draftKey("2")) }.toSet().size)
        assertNull(EditorTarget.parse(edit.replace("op=edit", "op=delete")))
        assertNull(EditorTarget.parse(edit.replace("bbs.yamibo.com", "example.com")))
        assertNull(EditorTarget.parse("$newBlog&op=edit"))
        assertNull(EditorTarget.parse(ForumActionUrls.search))
    }

    @Test fun friendsVisibilityRequiresServerOptionAndDraftNeverWidensAudience() {
        val target = requireNotNull(EditorTarget.parse(edit))
        val original = SpaceAccountParser.parseBlogEditorData(formHtml, edit, "55").form
        assertTrue(runCatching { target.validate(original.with(mapOf("friend" to "1"))) }.isFailure)
        val html = formHtml.replace("""<option value="3" selected>""",
            """<option value="1" selected>仅好友可见</option><option value="3">""")
        val form = SpaceAccountParser.parseBlogEditorData(html, edit, "55").form
        assertEquals("1", form["friend"])
        target.validate(form)
        assertEquals("1", EditorTarget.restoredVisibility("0", "1"))
        assertEquals("1", EditorTarget.restoredVisibility("1", "0"))
        assertEquals("3", EditorTarget.restoredVisibility("3", "1"))
        assertEquals("3", EditorTarget.restoredVisibility("1", "3"))
    }

    @Test fun editorPreservesPrivateVisibilityCategoryAndHiddenFields() {
        val data = SpaceAccountParser.parseBlogEditorData(formHtml, edit, "55")
        requireNotNull(EditorTarget.parse(edit)).validate(data.form)
        assertEquals("第一段\n第二段", BlogText.read(data.messageHtml).text)
        val filled = data.form.with(mapOf("subject" to "新标题", "message" to BlogText("一\n二", false).html()))
        assertEquals("3", filled["friend"])
        assertEquals("1", filled["classid"])
        assertEquals("1", filled["makefeed"])
        assertEquals(mapOf("makefeed" to "1", "noreply" to "1"), filled.checkboxes)
        assertNull(filled["noreply"])
        val changed = filled.with(mapOf("noreply" to filled.checkboxes["noreply"], "makefeed" to null))
        assertEquals("1", changed["noreply"])
        assertNull(changed["makefeed"])
        assertEquals("h55", filled["formhash"])
        assertEquals("一<br />二", filled["message"])
        val create = SpaceAccountParser.parseBlogEditorData(formHtml.replace("&amp;blogid=55", ""), newBlog, null)
        requireNotNull(EditorTarget.parse(newBlog)).validate(create.form)
    }

    @Test fun mismatchedPermissionsAndUnsupportedPrivacyCannotOverwriteBlog() {
        val target = requireNotNull(EditorTarget.parse(edit))
        val form = SpaceAccountParser.parseBlogEditorData(formHtml, edit, "55").form
        listOf(form.copy(action = newBlog), form.copy(action = edit.replace("55", "56")),
            form.with(mapOf("friend" to "4")), form.with(mapOf("formhash" to null)),
            form.with(mapOf("message" to null))).forEach {
            assertTrue(runCatching { target.validate(it) }.isFailure)
        }
    }

    @Test fun blogBodyEscapesNewTextAndPreservesExistingImagesAndFormatting() {
        assertEquals("甲 &amp; 乙<br />&lt;图片&gt;", BlogText("甲 & 乙\n<图片>", false).html())
        val rich = """<p><strong>原文</strong><img src="/a.jpg"></p>"""
        assertEquals(rich, BlogText.read(rich).html())
        assertTrue(runCatching { BlogText("<p><br/></p>", true).html() }.isFailure)
    }

    @Test fun blogSmileyTokensRenderOnlyTrustedForumImages() {
        val image = """<img src="https://bbs.yamibo.com/static/image/smiley/comcom/7.gif" />"""
        assertEquals("A$image&lt;script&gt;[em:31:]B", BlogText("A[em:7:]<script>[em:31:]B", false).html())
        assertEquals(image, BlogText("[em:7:]", false).html())
        assertEquals(image, forumSmileyHtml("[em:7:]"))
        assertEquals(null, forumSmileyHtml("[em:99:]"))
        assertEquals(image, BlogText(image, true).html())
    }

    @Test fun editingBlogCommentsRestoresTrustedSmileysInOrder() {
        val text = "A[smile] B[wave] C[other]"
        val images = listOf(
            org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage(1, "https://bbs.yamibo.com/static/image/smiley/comcom/7.gif", "[smile]"),
            org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage(text.indexOf("[wave]"), "https://bbs.yamibo.com/static/image/smiley/comcom/30.gif", "[wave]"),
            org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage(text.indexOf("[other]"), "https://bbs.yamibo.com.evil.invalid/static/image/smiley/comcom/3.gif", "[other]")
        )
        assertEquals("A[em:7:] B[em:30:] C[other]", forumSmileyEditorText(text, images))
    }

    @Test fun threadAndReplyEditsUseTheirOwnDesktopForm() {
        val editUrl = ForumActionUrls.edit("72", "33", "91")
        val create = ForumActionUrls.newThread("33")
        val form = DiscuzForm(create, listOf("subject" to "", "message" to "", "formhash" to "abc"))
        requireNotNull(EditorTarget.parse(create)).validate(form)
        val target = requireNotNull(EditorTarget.parse(editUrl))
        target.validate(form.copy(action = editUrl).with(mapOf("subject" to null)))
        assertTrue(runCatching { target.validate(form) }.isFailure)
        assertTrue(runCatching { target.validate(form.copy(action = editUrl.replace("pid=91", "pid=92"))) }.isFailure)
    }

    @Test fun confirmationRejectsLoginChallengeUnknownRedirectAndServerFailures() {
        val base = "https://bbs.yamibo.com/"
        listOf("member.php?mod=logging", "index.php", "home.php?mod=spacecp&ac=blog").forEach { path ->
            assertTrue(runCatching { confirmPublication("<html>需要验证</html>", edit, base + path, true) }.isFailure)
        }
        val error = """<div id="messagetext"><p>抱歉，权限不足</p></div>"""
        listOf("", "<form id='loginform'></form>", "<html>Just a moment</html>").forEach { body ->
            assertTrue(runCatching { confirmPublication(body, edit, base + "blog-42-55.html", true) }.isFailure)
        }
        assertTrue(runCatching { confirmPublication(error, edit, edit, true) }.isFailure)
        confirmPublication("""<div id="messagetext"><p>操作成功</p></div>""", edit, edit, true)
        confirmPublication("""<div id="blog_article">正文</div>""", edit, base + "blog-42-55.html", true)
    }
}
