package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.bean.space.BlogContentBlock
import org.shirakawatyu.yamibo.novel.util.blog.BlogReactionRemoteClient

class SpaceDesktopBlogAndPrivacyTest {
    @Test
    fun embeddedImageDoesNotHideAlternativePhotoOrSmileySources() {
        val data = "data:image/png;base64," + "A".repeat(96 * 1024)
        val html = """
            <div id="blog_article"><p>开头<img src="$data">正文</p>
              <img src="$data" zoomfile="/data/attachment/album/one.jpg">
              <p>结尾<img src="$data" data-src="/static/image/smiley/yami/5.gif" alt="笑"></p>
              <blockquote><img src="$data" file="/static/image/smiley/yami/6.gif" alt="赞"></blockquote>
            </div>
        """.trimIndent()
        val blocks = SpaceDesktopParser.parseBlogDetail(html, "https://bbs.yamibo.com/blog-55-10.html").blocks
        assertEquals(4, blocks.size)
        assertEquals(BlogContentBlock.Text("开头正文"), blocks[0])
        assertEquals(BlogContentBlock.Image("https://bbs.yamibo.com/data/attachment/album/one.jpg"), blocks[1])
        val text = blocks[2] as BlogContentBlock.Text
        assertEquals("结尾笑", text.value)
        assertEquals("https://bbs.yamibo.com/static/image/smiley/yami/5.gif", text.inlineImages.single().url)
        val quote = blocks[3] as BlogContentBlock.Quote
        assertEquals("https://bbs.yamibo.com/static/image/smiley/yami/6.gif", quote.inlineImages.single().url)
    }

    @Test
    fun blogAuthorUsesOwnerTextInsteadOfAvatarLinkOrSignedInAccount() {
        val html = """
            <header><a href="space-uid-12.html">signed-in-reader</a></header>
            <div id="pcd"><div class="hm">
              <a href="space-uid-55.html"><img src="/owner.png"></a>
              <h2><a href="space-uid-55.html">correct-author</a></h2>
            </div></div>
            <div class="vw"><h1 class="ph">Example</h1><div id="blog_article">Body</div></div>
        """.trimIndent()
        val detail = SpaceDesktopParser.parseBlogDetail(html, "https://bbs.yamibo.com/blog-55-10.html")
        assertEquals("55", detail.ownerUid)
        assertEquals("correct-author", detail.authorName)
        assertEquals("https://bbs.yamibo.com/owner.png", detail.authorAvatarUrl)
    }

    @Test
    fun blogAuthorWithoutMatchingNameDoesNotBorrowUnrelatedIdentity() {
        val html = """
            <div id="pcd"><div class="hm"><a href="space-uid-12.html">signed-in-reader</a></div></div>
            <div class="vw"><h1 class="ph">Example</h1><div id="blog_article">
              <a href="space-uid-55.html">mentioned in article</a>
            </div></div>
        """.trimIndent()
        val detail = SpaceDesktopParser.parseBlogDetail(
            html, "https://bbs.yamibo.com/home.php?mod=space&uid=55&do=blog&id=10"
        )
        assertEquals("55", detail.ownerUid)
        assertEquals("", detail.authorName)
        assertEquals("https://bbs.yamibo.com/uc_server/avatar.php?uid=55&size=small", detail.authorAvatarUrl)
    }

    @Test fun visitorNameComesFromHeadingEvenWhenLastLinkIsPrivateMessage() {
        val html = """
            <div id="friend_ul"><ul class="buddy cl"><li id="friend_42_li">
                <div class="avt"><a href="space-uid-42.html"><img src="/avatar.png"></a></div>
                <h4><span class="xg1 xw0 y">12月17日</span><a href="space-uid-42.html">访客甲</a></h4>
                <div><p><a href="home.php?mod=spacecp&amp;ac=pm&amp;touid=42">发消息</a></p></div>
            </li></ul></div>
        """.trimIndent()
        val item = SpaceDesktopParser.parseListPage(SpacePageKind.FRIEND, html).items.single() as SpaceListItem.Friend
        assertEquals("42", item.uid)
        assertEquals("访客甲", item.name)
        assertEquals("12月17日", item.statusText)
        assertEquals("https://bbs.yamibo.com/space-uid-42.html", item.spaceUrl)
    }

    @Test
    fun parseBlogDetail_preservesTopLevelTextAndInterleavedImageOrder() {
        val html = """
            <html><body>
              <div class="vw">
                <div class="h"><h1 class="ph">图文日志</h1><p class="xg2">2026-8-25 20:00 | 已有 10 次阅读</p></div>
                <div id="pcd"><div class="hm"><a href="space-uid-55.html">日记作者</a></div></div>
                <div id="blog_article">
                  第一段顶层文本<br>
                  <img zoomfile="http://bbs.yamibo.com/data/attachment/album/one.jpg" src="/static/image/common/none.gif">
                  <br>第二段顶层文本
                  <blockquote>引用的话<br>第二行</blockquote>
                  <p>结尾段落 <img src="/static/image/smiley/yami/1.gif" alt="[开心]"></p>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val detail = SpaceDesktopParser.parseBlogDetail(html, "https://bbs.yamibo.com/home.php?mod=space&uid=55&do=blog&id=10")
        assertEquals(5, detail.blocks.size)
        assertEquals(BlogContentBlock.Text("第一段顶层文本"), detail.blocks[0])
        assertEquals(BlogContentBlock.Image("https://bbs.yamibo.com/data/attachment/album/one.jpg"), detail.blocks[1])
        assertEquals(BlogContentBlock.Text("第二段顶层文本"), detail.blocks[2])
        assertEquals(BlogContentBlock.Quote("引用的话\n第二行"), detail.blocks[3])
        val lastText = detail.blocks[4] as BlogContentBlock.Text
        assertEquals("结尾段落 [开心]", lastText.value)
        assertEquals(lastText.value.indexOf("[开心]"), lastText.inlineImages.single().offset)
        assertEquals("https://bbs.yamibo.com/static/image/smiley/yami/1.gif", lastText.inlineImages.single().url)
    }

    @Test
    fun parseBlogDetail_keepsInlineSmileysSeparateFromFullImages() {
        val html = """
            <div id="pcd"><div class="hm"><a href="space-uid-55.html">Writer</a></div></div>
            <div id="blog_article">
                Before <a href="https://example.invalid/page">linked label</a>
                <img src="/static/image/common/none.gif" data-src="/static/image/smiley/yami/5.gif" alt="smile">
                <br>Next
                <img src="/data/attachment/album/photo.jpg">
                <p>Tail<img src="https://bbs.yamibo.com.evil.invalid/static/image/smiley/yami/6.gif" alt="unsafe"></p>
                <blockquote>Quote<br><img src="static/image/smiley/comcom/7.gif"></blockquote>
            </div>
        """.trimIndent()

        val detail = SpaceDesktopParser.parseBlogDetail(html, "https://bbs.yamibo.com/blog-55-10.html")
        val first = detail.blocks[0] as BlogContentBlock.Text
        assertEquals("Before linked label smile\nNext", first.value)
        assertEquals(first.value.indexOf("smile"), first.inlineImages.single().offset)
        assertEquals("https://bbs.yamibo.com/static/image/smiley/yami/5.gif", first.inlineImages.single().url)
        assertEquals(BlogContentBlock.Image("https://bbs.yamibo.com/data/attachment/album/photo.jpg"), detail.blocks[1])
        assertEquals(BlogContentBlock.Text("Tailunsafe"), detail.blocks[2])
        val quote = detail.blocks[3] as BlogContentBlock.Quote
        assertEquals("Quote\n[表情]", quote.value)
        assertEquals(6, quote.inlineImages.single().offset)
        assertEquals("https://bbs.yamibo.com/static/image/smiley/comcom/7.gif", quote.inlineImages.single().url)
        assertEquals(4, detail.blocks.size)
    }
    @Test
    fun parseBlogDetail_keepsQuoteAndTrailingParagraphSeparate() {
        val html = """
            <html><body>
              <div class="vw">
                <div class="h"><h1 class="ph">测试</h1></div>
                <div id="pcd"><div class="hm"><a href="space-uid-55.html">日记作者</a></div></div>
                <div id="blog_article">
                  <blockquote>引用内容</blockquote>
                  <p>段落内容</p>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val detail = SpaceDesktopParser.parseBlogDetail(html, "https://bbs.yamibo.com/home.php?mod=space&uid=55&do=blog&id=11")
        assertEquals(
            listOf(
                BlogContentBlock.Quote("引用内容"),
                BlogContentBlock.Text("段落内容")
            ),
            detail.blocks
        )
    }

    @Test
    fun isPrivateSpace_detectsPrivacyRestrictionOnly() {
        assertTrue(
            SpaceDesktopParser.isPrivateSpace(
                """<html><body><div id="ct"><h2>由于对方的隐私设置，您不能访问当前内容</h2></div></body></html>"""
            )
        )
        assertFalse(
            SpaceDesktopParser.isPrivateSpace(
                """<html><body><div id="ct"><p>正常的隐私设置说明</p></div></body></html>"""
            )
        )
    }

    @Test
    fun blogReactionRemoteClient_parsesCdataAndReactorsList() {
        val cdata = """
            <root><![CDATA[
              <div id="click_div">
                <table class="atd"><tr>
                  <td><a id="click_blogid_123_4" href="/home.php?mod=spacecp&amp;ac=click&amp;op=add&amp;clickid=4&amp;idtype=blogid&amp;id=123&amp;hash=h1">
                    <div class="atdc"><em>2</em></div><br>鲜花
                  </a></td>
                </tr></table>
                <h3>刚表态过的朋友 (<a>2 人</a>)</h3>
                <ul id="trace_ul">
                  <li>
                    <div class="avt"><a title="鲜花"><img src="https://bbs.yamibo.com/uc_server/avatar.php?uid=10"></a></div>
                    <p><a href="home.php?mod=space&amp;uid=10">小百合</a></p>
                  </li>
                </ul>
              </div>
            ]]></root>
        """.trimIndent()

        val snapshot = BlogReactionRemoteClient.parseSnapshot(
            cdata,
            "https://bbs.yamibo.com/home.php?mod=spacecp&ac=click&op=show"
        )!!
        assertEquals(2, snapshot.totalCount)
        assertEquals(1, snapshot.reactors.size)
        assertEquals("10", snapshot.reactors.single().uid)
        assertEquals("小百合", snapshot.reactors.single().name)
        assertEquals("鲜花", snapshot.reactors.single().reaction)
    }

    @Test
    fun parseNoticeList_keepsDoingWallAlbumAndFindpostDestinations() {
        val html = """
            <html><body>
              <div class="nts">
                <dl>
                  <dt><span class="xg1">2026-10-19 08:28</span></dt>
                  <dd class="ntc_body">
                    <a href="space-uid-12.html">用户甲</a> 回复了您的 <a href="home.php?mod=space&amp;uid=10&amp;do=doing&amp;doid=321">记录</a>
                  </dd>
                </dl>
                <dl>
                  <dt><span class="xg1">2026-10-20 09:00</span></dt>
                  <dd class="ntc_body">
                    <a href="space-uid-13.html">用户乙</a> 在您的留言板 <a href="home.php?mod=space&amp;uid=10&amp;do=wall">留言了</a>
                  </dd>
                </dl>
                <dl>
                  <dt><span class="xg1">2026-10-21 10:00</span></dt>
                  <dd class="ntc_body">
                    <a href="space-uid-14.html">用户丙</a> 回复了您的帖子 <a href="forum.php?mod=redirect&amp;goto=findpost&amp;ptid=500&amp;pid=999">示例标题</a>
                  </dd>
                </dl>
              </div>
            </body></html>
        """.trimIndent()

        val page = SpaceDesktopParser.parseListPage(
            org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind.NOTICE,
            html
        )
        val urls = page.items.filterIsInstance<org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem.Notice>()
            .map { it.url }
        assertEquals(
            listOf(
                "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=doing&doid=321",
                "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=wall",
                "https://bbs.yamibo.com/forum.php?mod=redirect&goto=findpost&ptid=500&pid=999"
            ),
            urls
        )
    }
}
