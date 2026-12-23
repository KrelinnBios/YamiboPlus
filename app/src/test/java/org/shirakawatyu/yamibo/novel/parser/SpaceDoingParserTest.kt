package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind

class SpaceDoingParserTest {
    @Test fun desktopDoingFallsBackToAuthorUidWhenAvatarIsOmitted() {
        val items = SpaceDesktopParser.parseListPage(SpacePageKind.DOING, """
            <div class="xld xlda"><dl><dd class="ptm xs2"><a href="space-uid-10.html">作者</a><span>记录</span></dd></dl></div>
        """).items
        assertEquals("https://bbs.yamibo.com/uc_server/avatar.php?uid=10&size=small",
            (items.single() as SpaceListItem.Doing).avatarUrl)
    }

    @Test fun desktopDoingPrefersDeferredAvatarSource() {
        val items = SpaceDesktopParser.parseListPage(SpacePageKind.DOING, """
            <div class="xld xlda"><dl><dd class="m avt"><img src="placeholder.gif" zsrc="uc_server/avatar.php?uid=10&amp;size=small"></dd>
            <dd class="ptm xs2"><a href="space-uid-10.html">作者</a><span>记录</span></dd></dl></div>
        """).items
        assertEquals("https://bbs.yamibo.com/uc_server/avatar.php?uid=10&size=small",
            (items.single() as SpaceListItem.Doing).avatarUrl)
    }

    private fun row(uid: Int, name: String, em: Int, body: String = "内容") =
        """<li class="ptn pbn" style="padding-left: ${em}em;"><a class="lit" href="space-uid-$uid.html">$name</a>: $body</li>"""

    private fun desktop(rows: String) = (SpaceDesktopParser.parseListPage(SpacePageKind.DOING, """
        <div class="xld xlda"><dl><dd class="ptm xs2"><a href="space-uid-10.html">原作者</a><span>记录</span></dd>
        <dd class="cmt"><ul>$rows</ul></dd></dl></div>
    """).items.single() as SpaceListItem.Doing).comments

    @Test fun doingTreeUsesIndentationNotPreviousNameAndResetsBetweenBranches() {
        val comments = desktop(row(20, "同名", 0) + row(21, "同名", 2) + row(22, "丙", 4) +
            row(23, "丁", 6) + row(24, "戊", 2) + row(25, "己", 0))
        assertEquals(listOf("10", "20", "21", "22", "20", "10"), comments.map { it.replyToUid })
        assertEquals(listOf("原作者", "同名", "同名", "丙", "同名", "原作者"), comments.map { it.replyToName })
        assertEquals(listOf(true, false, false, false, false, true), comments.map { it.repliesToRecord })
    }

    @Test fun absentTargetOrQuoteNeverInventsAParent() {
        val comments = desktop(row(20, "甲", 0) + row(21, "乙", 4, "回复 某人：原文") +
            """<li class="ptn pbn dtls"><a class="lit" href="space-uid-22.html">丙</a>: 未知层级</li>
               <li style="padding-left:0em"><blockquote><a href="space-uid-99.html">引用人</a> 引用内容</blockquote></li>""" +
            row(23, "丁", 2))
        assertEquals("回复 某人：原文", comments[1].content)
        assertEquals("", comments[1].replyToName)
        assertEquals("", comments[2].replyToName)
        assertEquals("", comments[3].authorName)
        assertEquals("引用人 引用内容", comments[3].content)
        assertEquals("", comments[4].replyToName)
    }

    @Test fun mobileDoingRepliesKeepTargetTimeAndInlineImage() {
        val rows = row(20, "甲", 0) + row(21, "乙", 2,
            """你好<img src="face.gif"><span class="xg1">12-1 12:00</span>""")
        val item = SpaceMobileParser.parse(SpacePageKind.DOING, """
            <div class="doing_list_box"><ul><li class="doing_list_li">
            <a class="mmc" href="home.php?mod=space&amp;uid=10">原作者</a>
            <div class="doing_listgl">
              <a href="home.php?mod=spacecp&amp;ac=doing&amp;op=docomment&amp;doid=55&amp;id=0&amp;mobile=2">回复</a>
            </div>
            <div class="do_comment">正文</div><div class="do_comment"><div class="quote"><ul>$rows</ul></div></div>
            </li></ul></div>
        """).single() as SpaceListItem.Doing
        assertEquals(listOf("原作者", "甲"), item.comments.map { it.replyToName })
        assertEquals("55", item.doId)
        assertEquals("https://bbs.yamibo.com/home.php?mod=spacecp&ac=doing&op=docomment&doid=55&id=0&mobile=2", item.replyUrl)
        assertEquals("", item.deleteUrl)
        val reply = item.comments.last()
        assertEquals("12-1 12:00", reply.time)
        assertEquals("你好 [表情]", reply.content)
        assertEquals(3, reply.contentImages.single().offset)
    }

    @Test
    fun desktopDoingParsesAuthorContentTimeAndPagination() {
        val html = """
            <html><body>
              <div class="xld xlda">
                <dl id="eb622b1Odl166677" class="pbn bbda cl">
                  <dd class="m avt">
                    <a href="space-uid-632524.html"><img src="uc_server/avatar.php?uid=632524&amp;size=small"></a>
                  </dd>
                  <dd class="ptm xs2">
                    <a href="space-uid-632524.html">seccyzwvvk</a>:
                    <span>七夕好耶<img src="static/image/smiley/comcom/2.gif">幸福幸福幸福！</span>
                  </dd>
                  <dd class="cmt brm" id="eb622b1O_166677" style="display:none;"></dd>
                  <dd class="ptn xg1"><span class="y">2026-8-19 12:29</span><a href="javascript:;" onclick="docomment_form(166677, 0, 'eb622b1O');">回复</a></dd>
                </dl>
              </div>
              <div class="pgs"><div class="pg">
                <strong>1</strong>
                <a href="home.php?mod=space&amp;do=doing&amp;view=we&amp;page=2" class="nxt">下一页</a>
              </div></div>
            </body></html>
        """.trimIndent()

        val page = SpaceDesktopParser.parseListPage(SpacePageKind.DOING, html)
        val item = page.items.single() as SpaceListItem.Doing

        assertEquals("166677", item.doId)
        assertEquals("632524", item.uid)
        assertEquals("seccyzwvvk", item.name)
        assertEquals("七夕好耶 [表情] 幸福幸福幸福！", item.content)
        assertEquals(1, item.contentImages.size)
        assertEquals(item.content.indexOf("[表情]"), item.contentImages.single().offset)
        assertEquals(
            "https://bbs.yamibo.com/static/image/smiley/comcom/2.gif",
            item.contentImages.single().url
        )
        assertEquals("2026-8-19 12:29", item.time)
        assertEquals("https://bbs.yamibo.com/space-uid-632524.html", item.spaceUrl)
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=spacecp&ac=doing&op=docomment&handlekey=msg_0&doid=166677&id=0&key=eb622b1O&mobile=no",
            item.replyUrl
        )
        assertEquals("https://bbs.yamibo.com/home.php?mod=space&do=doing&view=we&page=2", page.nextUrl)
        assertNull(page.previousUrl)
    }

    @Test
    fun desktopDoingParsesCommentsWithoutMixingActionsIntoContent() {
        val html = """
            <div class="xld xlda">
              <dl id="MXo6oz4Zdl166637" class="pbn bbda cl">
                <dd class="m avt"><a href="space-uid-509957.html"><img src="avatar.jpg"></a></dd>
                <dd class="ptm xs2">
                  <a href="space-uid-509957.html">zhongmefeishi</a>:
                  <span>通宵给自己电脑做了个高度定制播放器</span>
                </dd>
                <dd class="cmt brm" id="MXo6oz4Z_166637">
                  <ul>
                    <li class="ptn pbn">
                      <a href="space-uid-615797.html" class="lit">krelinnbios</a>: 什么样的<img src="static/image/smiley/comcom/1.gif">
                      <span class="xg1">(8-11 01:12)</span>
                      <a href="javascript:;" onclick="docomment_form(166637, 283583, 'MXo6oz4Z');">回复</a>
                      <a href="home.php?mod=spacecp&amp;ac=doing&amp;op=delete&amp;doid=166637&amp;id=283583">删除</a>
                    </li>
                    <li class="ptn pbn dtls">
                      <a href="space-uid-509957.html" class="lit">zhongmefeishi</a>: 正在施工，目前有播放功能
                      <span class="xg1">(8-11 09:57)</span>
                      <a href="javascript:;" onclick="docomment_form(166637, 283584, 'MXo6oz4Z');">回复</a>
                    </li>
                  </ul>
                </dd>
                <dd class="ptn xg1"><span class="y">2026-8-10 20:40</span><a href="javascript:;">回复</a></dd>
              </dl>
            </div>
        """.trimIndent()

        val item = SpaceDesktopParser.parseListPage(SpacePageKind.DOING, html)
            .items.single() as SpaceListItem.Doing

        assertEquals("2026-8-10 20:40", item.time)
        assertEquals(2, item.comments.size)
        assertEquals("283583", item.comments[0].id)
        assertEquals("zhongmefeishi", item.comments[0].replyToName)
        assertEquals("krelinnbios", item.comments[1].replyToName)
        assertEquals("615797", item.comments[1].replyToUid)
        assertEquals("krelinnbios", item.comments[0].authorName)
        assertEquals("什么样的 [表情]", item.comments[0].content)
        assertEquals(
            item.comments[0].content.indexOf("[表情]"),
            item.comments[0].contentImages.single().offset
        )
        assertEquals(
            "https://bbs.yamibo.com/static/image/smiley/comcom/1.gif",
            item.comments[0].contentImages.single().url
        )
        assertEquals("8-11 01:12", item.comments[0].time)
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=spacecp&ac=doing&op=delete&doid=166637&id=283583",
            item.comments[0].deleteUrl
        )
        assertEquals("正在施工，目前有播放功能", item.comments[1].content)
    }
}
