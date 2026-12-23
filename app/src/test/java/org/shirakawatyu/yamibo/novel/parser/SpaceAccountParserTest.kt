package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceAccountParserTest {
    @Test
    fun desktopProfileUsesOwnerInsteadOfSignedInNavigation() {
        val html = """
            <div id="toptb"><a href="space-uid-11.html">我的</a>
                <div class="avt"><img src="/uc_server/avatar.php?uid=11"></div>
                <a href="home.php?mod=space&amp;do=pm">消息</a></div>
            <div id="pcd"><div class="hm"><p><a class="avtm" href="space-uid-88.html">
                <img src="/owner.jpg"></a></p></div>
                <a href="home.php?mod=spacecp&amp;ac=friend&amp;op=ignore&amp;uid=88">解除好友</a>
                <a href="home.php?mod=spacecp&amp;ac=pm&amp;touid=88">发私信</a></div>
            <div class="pbm mbm bbda"><h2 class="mbn">花咲<span>(UID: 88)</span></h2></div>
        """.trimIndent()
        val profile = SpaceAccountParser.parseUserSpaceProfile(html, "88")
        assertEquals("88", profile.uid)
        assertEquals("https://bbs.yamibo.com/owner.jpg", profile.avatarUrl)
        assertTrue(profile.pmUrl?.contains("touid=88") == true)
        assertTrue(profile.removeFriendUrl?.contains("uid=88") == true)
        assertTrue(runCatching { SpaceAccountParser.parseUserSpaceProfile(html, "11") }.isFailure)
        val otherCard = SpaceAccountParser.parseUserSpaceProfile(html.replace("space-uid-88.html", "space-uid-11.html"), "88")
        assertEquals("https://bbs.yamibo.com/uc_server/avatar.php?uid=88&size=middle", otherCard.avatarUrl)
        val missing = SpaceAccountParser.parseUserSpaceProfile(html.replace("/owner.jpg", "/avatar.php?uid=11"), "88")
        assertEquals("https://bbs.yamibo.com/uc_server/avatar.php?uid=88&size=middle", missing.avatarUrl)
    }
    @Test
    fun parseUserSpaceProfile_readsDesktopProfileAndRejectsPrivateSpace() {
        val desktopHtml = """
            <html><body>
              <div id="uhd">
                <div class="icn"><img src="/uc_server/avatar.php?uid=88&amp;size=middle"></div>
                <h2 class="mt">花咲<span class="xg1">(UID: 88)</span></h2>
                <a href="home.php?mod=spacecp&amp;ac=friend&amp;op=add&amp;uid=88">加为好友</a>
                <a href="home.php?mod=spacecp&amp;ac=pm&amp;touid=88">发送消息</a>
              </div>
              <div id="psts"><ul>
                <li><em>积分</em>320</li>
                <li><em>对象</em>15</li>
              </ul></div>
              <ul id="pbbs">
                <li><em>用户组</em><a href="home.php?mod=spacecp&amp;ac=usergroup">百合花蕾</a></li>
                <li><em>注册时间</em>2020-05-01</li>
                <li><em>个人签名</em>每天都在看百合</li>
              </ul>
            </body></html>
        """.trimIndent()

        val profile = SpaceAccountParser.parseUserSpaceProfile(desktopHtml)
        assertEquals("88", profile.uid)
        assertEquals("花咲", profile.username)
        assertEquals("百合花蕾", profile.groupTitle)
        assertEquals("每天都在看百合", profile.signature)
        assertEquals(listOf("积分" to "320", "对象" to "15"), profile.stats)
        assertEquals(listOf("注册时间" to "2020-05-01"), profile.details)
        assertTrue(profile.befriendUrl?.contains("op=add") == true)
        assertTrue(profile.pmUrl?.contains("touid=88") == true)

        val mobileHtml = """
            <div class="userinfo">
              <div class="avatar_m"><img src="/uc_server/avatar.php?uid=99"></div>
              <div class="name">小夜</div>
              <ul class="myinfo_list">
                <li>UID<span>99</span></li>
                <li>用户组<span>正式会员</span></li>
                <li>最新记录<span>午安</span></li>
              </ul>
              <ul class="user_box"><li>积分<span>100</span></li></ul>
            </div>
        """.trimIndent()
        val mobile = SpaceAccountParser.parseUserSpaceProfile(mobileHtml)
        assertEquals("99", mobile.uid)
        assertEquals("小夜", mobile.username)
        assertEquals("正式会员", mobile.groupTitle)
        assertEquals("午安", mobile.signature)

        val err = runCatching {
            SpaceAccountParser.parseUserSpaceProfile(
                """<div id="ct"><h2>由于对方的隐私设置，您不能访问当前内容</h2></div>"""
            )
        }.exceptionOrNull()
        assertEquals("对方的隐私设置不允许查看这里", err?.message)
    }

    @Test
    fun parseCreditLogPage_readsDesktopAndMobileTablesWithPagination() {
        val desktopHtml = """
            <html><body>
              <ul class="tb">
                <li class="a"><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log">全部</a></li>
                <li><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;income=1">收入</a></li>
                <li><a href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;income=-1">支出</a></li>
              </ul>
              <table class="dt">
                <tr><th>操作</th><th>积分变更</th><th>详情</th><th>变更时间</th></tr>
                <tr><td>发表回复</td><td>积分 +1</td><td>在主题中回复</td><td>2026-8-25 12:00</td></tr>
              </table>
              <div class="pg"><strong>1</strong><a class="nxt" href="home.php?mod=spacecp&amp;ac=credit&amp;op=log&amp;page=2">下一页</a></div>
            </body></html>
        """.trimIndent()

        val page = SpaceAccountParser.parseCreditLogPage(desktopHtml, "https://bbs.yamibo.com/home.php?mod=spacecp&ac=credit&op=log")
        assertEquals(3, page.tabs.size)
        assertTrue(page.tabs[0].active)
        assertEquals(1, page.entries.size)
        assertEquals("发表回复", page.entries.single().name)
        assertEquals("积分 +1", page.entries.single().change)
        assertEquals("在主题中回复", page.entries.single().detail)
        assertEquals("2026-8-25 12:00", page.entries.single().time)
        assertNotNull(page.nextUrl)

        val mobileHtml = """
            <ul><li><p><span>签到</span><span>+2</span></p><div class="txt">每日打卡</div><div class="mtime">2026-8-26 08:00</div></li></ul>
        """.trimIndent()
        val mobilePage = SpaceAccountParser.parseCreditLogPage(mobileHtml, "https://bbs.yamibo.com/home.php?mod=spacecp&ac=credit&op=log")
        assertEquals("签到", mobilePage.entries.single().name)
        assertEquals("+2", mobilePage.entries.single().change)
    }

    @Test
    fun parseAlbumPage_readsAlbumsAndStripsThumbSuffixForOriginals() {
        val albumsHtml = """
            <html><body>
              <ul class="ml mla">
                <li>
                  <div class="c"><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;id=201"><img src="/data/attachment/album/cover.jpg"></a></div>
                  <p><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;id=201">日常相册</a></p>
                  <span class="xg1">12 张</span>
                </li>
              </ul>
            </body></html>
        """.trimIndent()
        val albumList = SpaceAccountParser.parseAlbumPage(albumsHtml, "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=album")
        assertEquals(1, albumList.albums.size)
        assertEquals("201", albumList.albums.single().id)
        assertEquals("日常相册", albumList.albums.single().name)
        assertEquals(12, albumList.albums.single().picCount)

        val picsHtml = """
            <html><body>
              <h1 class="mt">日常相册</h1>
              <ul class="ml mlp">
                <li><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;picid=501"><img src="/data/attachment/album/photo1.jpg.thumb.jpg"></a></li>
                <li><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;picid=502"><img src="/static/image/common/none.gif" zsrc="/data/attachment/album/photo2.png.thumb.jpg"></a></li>
                <li><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;picid=503"><img src="/data/attachment/album/photo3.webp"></a></li>
              </ul>
              <div class="pg"><strong>2</strong><a class="prev" href="home.php?mod=space&amp;uid=10&amp;do=album&amp;id=201&amp;page=1">上一页</a></div>
            </body></html>
        """.trimIndent()
        val picPage = SpaceAccountParser.parseAlbumPage(picsHtml, "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=album&id=201&page=2")
        assertEquals("日常相册", picPage.name)
        assertEquals(
            listOf(
                "https://bbs.yamibo.com/data/attachment/album/photo1.jpg",
                "https://bbs.yamibo.com/data/attachment/album/photo2.png",
                "https://bbs.yamibo.com/data/attachment/album/photo3.webp"
            ),
            picPage.pictures
        )
        assertEquals(
            listOf(
                "https://bbs.yamibo.com/data/attachment/album/photo1.jpg.thumb.jpg",
                "https://bbs.yamibo.com/data/attachment/album/photo2.png.thumb.jpg",
                "https://bbs.yamibo.com/data/attachment/album/photo3.webp"
            ),
            picPage.pictureItems.map { it.thumbUrl }
        )
        assertEquals(2, picPage.page)
        assertNotNull(picPage.previousUrl)

        val emptyCoverHtml = """
            <html><body>
              <ul class="ml mla">
                <li>
                  <div class="c"><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;id=202"><img src="/static/image/common/nophoto.gif"></a></div>
                  <p><a href="home.php?mod=space&amp;uid=10&amp;do=album&amp;id=202">默认相册</a></p>
                </li>
              </ul>
            </body></html>
        """.trimIndent()
        val emptyCoverList = SpaceAccountParser.parseAlbumPage(emptyCoverHtml, "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=album")
        assertEquals("", emptyCoverList.albums.single().coverUrl)
    }

    @Test
    fun parseWallPage_readsCommentsCanPostAndPagination() {
        val html = """
            <html><body>
              <form id="quickcommentform_10"><textarea name="message"></textarea></form>
              <div id="comment_ul">
                <dl id="comment_9001_li">
                  <dd class="avt"><img src="/uc_server/avatar.php?uid=22"></dd>
                  <dt>
                    <a id="author_9001" href="space-uid-22.html">访客A</a>
                    <span class="xg1">2026-8-25 18:00</span>
                    <span class="y">
                      <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=reply&amp;cid=9001">回复</a>
                      <a href="home.php?mod=spacecp&amp;ac=comment&amp;op=delete&amp;cid=9001">删除</a>
                    </span>
                  </dt>
                  <dd id="comment_9001">踩踩空间！</dd>
                </dl>
              </div>
              <div class="pg"><strong>1</strong><a class="nxt" href="home.php?mod=space&amp;uid=10&amp;do=wall&amp;page=2">下一页</a></div>
            </body></html>
        """.trimIndent()

        val wall = SpaceAccountParser.parseWallPage(html, "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=wall")
        assertTrue(wall.canPost)
        assertEquals(1, wall.comments.size)
        val c = wall.comments.single()
        assertEquals("9001", c.id)
        assertEquals("22", c.authorUid)
        assertEquals("访客A", c.authorName)
        assertEquals("踩踩空间！", c.content)
        assertTrue(c.replyUrl.contains("op=reply"))
        assertTrue(c.deleteUrl.contains("op=delete"))
        assertNotNull(wall.nextUrl)
    }

    @Test
    fun wallSmileysKeepBodyAndNestedQuoteOffsetsAndRejectUntrustedImageUrls() {
        val html = """
            <div id="comment_ul">
              <dl id="comment_1_li"><dt><a id="author_1" href="space-uid-22.html">Alice</a></dt>
                <dd id="comment_1">
                  <div class="quote"><blockquote>first <img alt="[grin]" src="/static/image/smiley/comcom/7.gif"></blockquote></div>
                  <blockquote>second <img alt="[wink]" data-src="/static/image/smiley/comcom/9.gif"></blockquote>
                  hello <img alt="[smile]" src="/static/image/smiley/comcom/1.gif"> world
                  <img alt="[external]" src="https://bbs.yamibo.com.evil.invalid/static/image/smiley/comcom/2.gif">
                </dd>
              </dl>
              <dl id="comment_2_li"><dt><a id="author_2" href="space-uid-22.html">Alice</a></dt>
                <dd id="comment_2"><img src="/static/image/smiley/comcom/4.gif"></dd>
              </dl>
            </div>
        """.trimIndent()
        val page = SpaceAccountParser.parseWallPage(html, "https://bbs.yamibo.com/home.php?mod=space&uid=10&do=wall")
        assertEquals(2, page.comments.size)
        val reply = page.comments[0]
        assertEquals(listOf("[grin]", "[wink]"), reply.quoteImages.map { it.alternateText })
        assertEquals(listOf(
            "https://bbs.yamibo.com/static/image/smiley/comcom/7.gif",
            "https://bbs.yamibo.com/static/image/smiley/comcom/9.gif"
        ), reply.quoteImages.map { it.url })
        assertTrue(reply.quoteText.contains("first"))
        assertTrue(reply.quoteText.contains("second"))
        assertFalse(reply.content.contains("first"))
        assertTrue(reply.content.contains("hello"))
        assertTrue(reply.content.contains("world"))
        assertTrue(reply.content.contains("[external]"))
        assertEquals(listOf("[smile]"), reply.contentImages.map { it.alternateText })
        (reply.quoteImages.map { reply.quoteText to it } + reply.contentImages.map { reply.content to it })
            .forEach { (text, image) ->
                assertEquals(image.alternateText, text.substring(image.offset, image.offset + image.alternateText.length))
            }
        val emojiOnly = page.comments[1]
        assertEquals("https://bbs.yamibo.com/static/image/smiley/comcom/4.gif", emojiOnly.contentImages.single().url)
        assertFalse(emojiOnly.content.isBlank())
    }

    @Test
    fun parseProfileFormItemsAndDistrictOptionsAndAvatarTargetAndBlogEditor() {
        val profileFormHtml = """
            <form action="home.php?mod=spacecp&amp;ac=profile&amp;op=base">
              <table>
                <tr id="tr_gender">
                  <th>性别</th>
                  <td id="td_gender">
                    <select name="gender"><option value="0">保密</option><option value="2" selected>女</option></select>
                    <select name="privacy[gender]"><option value="0" selected>公开</option><option value="1">好友可见</option></select>
                  </td>
                </tr>
                <tr id="tr_birthcity">
                  <th>出生地</th>
                  <td id="td_birthcity">中国 上海 <span id="birthdistrictbox"></span><select name="privacy[birthcity]"><option value="3">保密</option></select></td>
                </tr>
              </table>
            </form>
        """.trimIndent()

        val items = SpaceAccountParser.parseProfileFormItems(profileFormHtml)
        assertEquals(2, items.size)
        assertEquals("gender", items[0].name)
        assertEquals("2", items[0].value)
        assertEquals("privacy[gender]", items[0].privacyField)
        assertEquals("0", items[0].privacyValue)
        assertEquals("birth", items[1].regionPrefix)
        assertEquals("中国 上海", items[1].hint)

        val districtXml = """
            <root><![CDATA[
              <select name="birthcountry"><option did="1" value="中国">中国</option></select>
              <select name="birthprovince"><option did="11" value="上海">上海</option><option did="12" value="北京">北京</option></select>
            ]]></root>
        """.trimIndent()
        val provinces = SpaceAccountParser.parseDistrictOptions(districtXml, level = 1)
        assertEquals(listOf("11" to "上海", "12" to "北京"), provinces.map { it.id to it.name })

        val avatarTarget = SpaceAccountParser.parseAvatarUploadTarget(
            """<script>var params = "stl_src,https://bbs.yamibo.com/uc_server/index.php?m=user&a=rectavatar&input=xyz,other";</script>"""
        )
        assertEquals("https://bbs.yamibo.com/uc_server/index.php?m=user&a=rectavatar&input=xyz", avatarTarget)

        val blogFormHtml = """
            <form action="home.php?mod=spacecp&amp;ac=blog&amp;blogid=55" method="post">
              <input type="hidden" name="formhash" value="h55">
              <input type="text" name="subject" value="旧标题">
              <select name="classid"><option value="1" selected>随笔</option></select>
              <select name="friend"><option value="0">全站</option><option value="3" selected>仅自己</option></select>
              <textarea name="message">第一段
第二段</textarea>
            </form>
        """.trimIndent()
        val editor = SpaceAccountParser.parseBlogEditorData(blogFormHtml, "https://bbs.yamibo.com/home.php", "55")
        assertEquals("55", editor.blogId)
        assertEquals("旧标题", editor.subject)
        assertEquals("第一段\n第二段", editor.messageHtml)
        assertEquals("1", editor.classId)
        assertEquals("3", editor.visibility)
        assertFalse(editor.visibilities.isEmpty())
    }

    @Test
    fun parseUserGroupPage_readsForumPermissionMatrix() {
        val html = """
            <table class="tdat ftb mtm mbm">
              <tr><th>版块名称</th><td>浏览版块</td><td>发表主题</td></tr>
              <tr><th><a href="forum.php?mod=forumdisplay&amp;fid=33">海域区</a></th>
                <td><i class="fico-valid fc-v"></i></td>
                <td><img src="static/image/common/data_invalid.gif">需认证</td>
              </tr>
              <tr><th><a href="forum-35-1.html">摘星区</a></th><td></td><td></td></tr>
            </table>
        """.trimIndent()
        val page = SpaceAccountParser.parseUserGroupPage(html, "https://bbs.yamibo.com/home.php?mod=spacecp&ac=usergroup&do=forum")
        assertTrue(page.isForumPermissions)
        val board = page.boardPermissions.single()
        assertEquals("海域区", board.boardName)
        assertEquals(listOf("浏览版块" to "支持", "发表主题" to "不支持 · 需认证"), board.permissions)
    }

    @Test
    fun parseUserGroupPage_readsTitleTabsAndPermissionIcons() {
        val html = """
            <html><body>
              <ul class="tb">
                <li class="a"><a href="home.php?mod=spacecp&amp;ac=usergroup">我的用户组</a></li>
                <li><a href="home.php?mod=spacecp&amp;ac=usergroup&amp;do=forum">站点权限</a></li>
              </ul>
              <div class="tbmu"><p>升级还需积分 131</p></div>
              <table class="tdats">
                <tr class="c0"><th>当前用户组</th><td class="c0"><h4>百合达人</h4></td></tr>
                <tr><th>阅读权限</th><td class="c0">50</td></tr>
                <tr><th>允许发帖</th><td class="c0"><img src="static/image/common/data_valid.gif"></td></tr>
                <tr><th>允许匿名</th><td class="c0"><img src="static/image/common/data_invalid.gif"></td></tr>
              </table>
            </body></html>
        """.trimIndent()

        val info = SpaceAccountParser.parseUserGroupPage(html)
        assertEquals("百合达人", info.currentGroupTitle)
        assertEquals(2, info.tabs.size)
        assertTrue(info.tabs[0].active)
        assertEquals(listOf("升级还需积分 131"), info.summaryLines)
        assertEquals("50", info.permissions.first { it.first == "阅读权限" }.second)
        assertEquals("支持", info.permissions.first { it.first == "允许发帖" }.second)
        assertEquals("不支持", info.permissions.first { it.first == "允许匿名" }.second)
    }
}
