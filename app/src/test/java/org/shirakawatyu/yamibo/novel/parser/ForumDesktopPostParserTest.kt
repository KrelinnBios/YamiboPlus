package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock
import org.shirakawatyu.yamibo.novel.bean.forum.flattenedImages

class ForumDesktopPostParserTest {
    @Test
    fun parseDesktopPostPage_parsesRichBlocksDesktopPollRatingsAndDedupedExtraImages() {
        val html = """
            <html>
              <body>
                <div id="pt"><a href="forum.php">首页</a> &rsaquo; <a href="forum.php?mod=forumdisplay&amp;fid=33">海域區</a> &rsaquo; <a href="forum.php?mod=forumdisplay&amp;fid=33&amp;filter=typeid&amp;typeid=1">水库</a></div>
                <h1 class="ts"><span id="thread_subject">电脑版富文本主贴</span></h1>
                <div class="pls ptn pbn"><span class="xi1">520</span><span class="xi1">19</span></div>
                <div class="pg"><strong>1</strong><a href="thread-575000-2-1.html">2</a><label><span title="共 2 页"> / 2 页</span></label></div>
                <div id="post_1001">
                  <div class="authi">
                    <a class="xw1" href="space-uid-77.html">楼主百合</a>
                    <em id="authorposton1001">发表于 2026-8-25 12:30</em>
                  </div>
                  <div class="pi"><strong><a><em>1</em></a></strong></div>
                  <table><tbody><tr><td class="t_f" id="postmessage_1001">
                    <i class="pstatus">本帖最后由 楼主百合 于 2026-8-25 13:00 编辑</i>
                    <b>加粗</b><i>斜体</i><s>删除线</s><font color="red">红字</font><span style="color:#4EA1FF">蓝字</span>
                    <img src="/static/image/smiley/yami/01.gif">
                    <div class="quote"><blockquote>引用第一行<br>引用第二行</blockquote></div>
                    <div class="blockcode"><ul><li>val x = 1</li><li>println(x)</li></ul></div>
                    <div class="showcollapse_box">
                      <div class="showcollapse_title">剧透折叠</div>
                      <div class="showcollapse_content">
                        剧透正文
                        <img zoomfile="https://bbs.yamibo.com/data/attachment/forum/collapse.jpg" src="/static/image/common/none.gif">
                        <div class="showcollapse_gather">忽略收起栏</div>
                      </div>
                    </div>
                    <div class="locked">本帖隐藏的内容需要<a href="forum.php?mod=post&amp;action=reply">回复</a>才可浏览</div>
                    <iframe src="https://player.example.com/v/1"></iframe>
                    <img zoomfile="http://bbs.yamibo.com/data/attachment/forum/inline.jpg" src="/static/image/common/none.gif">
                  </td></tr></tbody></table>
                  <div class="pattl">
                    <img id="aimg_1" file="https://bbs.yamibo.com/data/attachment/forum/inline.jpg">
                    <img id="aimg_2" file="/data/attachment/forum/extra.jpg" alt="附图">
                  </div>
                  <a href="forum.php?mod=attachment&amp;aid=88">资料包.zip</a>
                  <form id="poll" action="forum.php?mod=misc&amp;action=votepoll&amp;fid=33&amp;tid=575000">
                    <input type="hidden" name="formhash" value="hash123">
                    <div class="pinf"><strong>多选投票</strong>: ( 最多可选 2 项 ) , 共有 10 人参与投票</div>
                    <p class="ptmr">距结束还有: 3 天</p>
                    <div class="pcht">
                      <table>
                        <tr>
                          <td class="pslt"><input type="checkbox" name="pollanswers[]" value="10"></td>
                          <td class="pvt"><label>选项A</label><img src="/data/attachment/forum/opt_a.jpg"></td>
                        </tr>
                        <tr><td></td><td>60.00% (6)</td></tr>
                        <tr>
                          <td class="pslt"><input type="checkbox" name="pollanswers[]" value="11"></td>
                          <td class="pvt"><label>选项B</label></td>
                        </tr>
                        <tr><td></td><td>40.00% (4)</td></tr>
                      </table>
                    </div>
                    <input type="submit" name="pollsubmit" value="提交">
                  </form>
                  <dl id="ratelog_1001">
                    <table class="ratl">
                      <tr><th><a href="forum.php?mod=misc&amp;action=viewratings&amp;tid=575000&amp;pid=1001">参与人数 1</a></th><th>积分 +3</th></tr>
                      <tbody class="ratl_l">
                        <tr id="rate_1001_88">
                          <td><a href="space-uid-88.html">评分人</a></td>
                          <td>+3</td>
                          <td>支持</td>
                        </tr>
                      </tbody>
                    </table>
                  </dl>
                  <div class="pob"><a onclick="showWindow('rate', 'forum.php?mod=misc&amp;action=rate&amp;tid=575000&amp;pid=1001')">评分</a></div>
                </div>
              </body>
            </html>
        """.trimIndent()

        val page = ForumApiParser.parseDesktopPostPage(html, threadId = "575000", requestedPage = 1)
        assertEquals("575000", page.thread.id)
        assertEquals("33", page.thread.forumId)
        assertEquals("海域區", page.thread.forumName)
        assertEquals("电脑版富文本主贴", page.thread.subject)
        assertEquals(520, page.thread.viewCount)
        assertEquals(19, page.thread.replyCount)
        assertEquals(2, page.totalPages)
        assertTrue(page.hasMore)

        val post = page.posts.single()
        assertEquals("1001", post.id)
        assertEquals("77", post.author.id)
        assertEquals("2026-8-25 13:00", post.editedAt)
        assertTrue(post.canRate)
        assertFalse(post.canComment)

        val textParts = post.blocks.filterIsInstance<ForumPostBlock.Text>().flatMap { it.parts }
        assertTrue(textParts.any { it.text == "加粗" && it.bold })
        assertTrue(textParts.any { it.text == "斜体" && it.italic })
        assertTrue(textParts.any { it.text == "删除线" && it.strike })
        assertTrue(textParts.any { it.text == "红字" && it.color == 0xFF0000 })
        assertTrue(textParts.any { it.text == "蓝字" && it.color == 0x4EA1FF })
        assertTrue(textParts.any { it.smileyUrl == "https://bbs.yamibo.com/static/image/smiley/yami/01.gif" })

        val quote = post.blocks.filterIsInstance<ForumPostBlock.Quote>().single()
        assertEquals("引用第一行\n引用第二行", quote.text)

        val code = post.blocks.filterIsInstance<ForumPostBlock.Code>().single()
        assertEquals("val x = 1\nprintln(x)", code.text)

        val collapse = post.blocks.filterIsInstance<ForumPostBlock.Collapse>().single()
        assertEquals("剧透折叠", collapse.title)
        assertFalse(collapse.blocks.filterIsInstance<ForumPostBlock.Text>().flatMap { it.parts }.any { it.text.contains("忽略收起栏") })

        assertTrue(post.blocks.any { it is ForumPostBlock.Locked })
        assertEquals("https://player.example.com/v/1", post.blocks.filterIsInstance<ForumPostBlock.Media>().single().url)

        val allImages = post.blocks.flattenedImages
        assertEquals(
            listOf(
                "https://bbs.yamibo.com/data/attachment/forum/collapse.jpg",
                "https://bbs.yamibo.com/data/attachment/forum/inline.jpg",
                "https://bbs.yamibo.com/data/attachment/forum/extra.jpg"
            ),
            allImages
        )
        assertEquals("资料包.zip", post.attachments.single().filename)

        val poll = requireNotNull(post.poll)
        assertTrue(poll.isMultipleChoice)
        assertEquals(2, poll.maxChoices)
        assertEquals(10, poll.participantCount)
        assertEquals("https://bbs.yamibo.com/data/attachment/forum/opt_a.jpg", poll.options[0].imageUrl)
        assertEquals(60f, poll.options[0].percent)
        assertEquals(6, poll.options[0].voteCount)

        assertEquals("88", post.ratingSummary?.ratings?.single()?.authorUid)
    }

    @Test(expected = DesktopThreadChallengeException::class)
    fun parseDesktopPostPage_throwsChallengeOnWafScript() {
        val html = """<html><head><script src="/nox_challenge.js"></script></head><body>Checking...</body></html>"""
        ForumApiParser.parseDesktopPostPage(html, threadId = "1", requestedPage = 1)
    }

    @Test(expected = IllegalStateException::class)
    fun parseDesktopPostPage_throwsDirectErrorOnDiscuzMessage() {
        val html = """<html><body><div id="messagetext"><p>抱歉，本帖要求阅读权限高于 50</p></div></body></html>"""
        ForumApiParser.parseDesktopPostPage(html, threadId = "1", requestedPage = 1)
    }

    @Test
    fun parseDesktopThreadPage_parsesSubforumsAndAllowsEmptyFilteredThreadList() {
        val html = """
            <html><body>
              <div class="bm_h"><h1><a href="forum-49-1.html">文學區</a></h1></div>
              <div id="subforum_49">
                <table>
                  <tr>
                    <td><h2><a href="forum-55-1.html">轻小说/译文区</a><em>(今日: <strong class="xi1">8</strong>)</em></h2><p class="xg2">轻小说译文</p></td>
                  </tr>
                </table>
              </div>
              <table id="threadlisttableid"></table>
            </body></html>
        """.trimIndent()

        val page = ForumApiParser.parseDesktopThreadPage(html, forumId = "49", requestedPage = 1)
        assertTrue(page.threads.isEmpty())
        assertEquals(1, page.forum.subforums.size)
        assertEquals("55", page.forum.subforums.single().id)
        assertEquals("轻小说/译文区", page.forum.subforums.single().name)
        assertEquals(8, page.forum.subforums.single().todayPostCount)
    }

    @Test
    fun parseDesktopPostPage_ignoresImageTooltipDownloadLinksWhileKeepingRealAttachments() {
        val html = """
            <html><body>
              <div id="post_2001">
                <div class="authi"><a class="xw1" href="space-uid-1.html">作者</a></div>
                <div id="postmessage_2001">
                  <ignore_js_op>
                    <img id="aimg_901" zoomfile="/data/attachment/forum/manga_01.jpg" src="/static/image/common/none.gif">
                    <div class="tip tip_4 aimg_tip" id="aimg_901_menu">
                      <a href="forum.php?mod=attachment&amp;aid=abc123&amp;nothumb=yes">下载附件</a>
                    </div>
                  </ignore_js_op>
                  <ignore_js_op>
                    <a href="forum.php?mod=attachment&amp;aid=def456">下载附件</a>
                  </ignore_js_op>
                  <a href="forum.php?mod=attachment&amp;aid=real789">novel.epub</a>
                </div>
              </div>
            </body></html>
        """.trimIndent()

        val page = ForumApiParser.parseDesktopPostPage(html, threadId = "999", requestedPage = 1)
        val post = page.posts.single()
        assertEquals(listOf("https://bbs.yamibo.com/data/attachment/forum/manga_01.jpg"), post.blocks.flattenedImages)
        assertEquals(1, post.attachments.size)
        assertEquals("real789", post.attachments.single().id)
        assertEquals("novel.epub", post.attachments.single().filename)
        assertFalse(post.attachments.single().isImage)
    }

    @Test
    fun parseDesktopSearchPage_parsesResultsAndNextPage() {
        val html = """
            <html><body>
              <div id="threadlist">
                <ul>
                  <li class="pbw">
                    <h3 class="xs3"><a href="forum.php?mod=viewthread&amp;tid=576001">搜索命中的主题</a></h3>
                    <p>12 个回复 - 345 次查看</p>
                    <p>这里是正文摘要</p>
                    <p><span>2026-8-26 10:00</span> - <a href="space-uid-9.html">作者甲</a> - <a href="forum-49-1.html">文學區</a></p>
                  </li>
                </ul>
              </div>
              <div class="pg"><strong>1</strong><a class="nxt" href="search.php?mod=forum&amp;searchid=99&amp;page=2">下一页</a></div>
            </body></html>
        """.trimIndent()

        val result = ForumApiParser.parseDesktopSearchPage(html, "https://bbs.yamibo.com/search.php?mod=forum")
        assertEquals(1, result.items.size)
        val item = result.items.single()
        assertEquals("576001", item.id)
        assertEquals("搜索命中的主题", item.title)
        assertEquals(12, item.replyCount)
        assertEquals(345, item.viewCount)
        assertEquals("这里是正文摘要", item.excerpt)
        assertEquals("作者甲", item.authorName)
        assertEquals("9", item.authorId)
        assertEquals("文學區", item.forumName)
        assertNotNull(result.nextUrl)
        assertTrue(result.nextUrl!!.contains("page=2"))
    }

    @Test
    fun parseDesktopPostPage_parsesPublishTimeWhenAuthorIconEmPrecedesAuthorposton() {
        val html = """
            <html><body>
              <div id="post_41324297">
                <div class="authi">
                  <a class="xw1" href="space-uid-165700.html">楼主</a>
                </div>
                <div class="authi">
                  <em class="authicn fico-person fic4 fnmr vm" id="authicon41324297" title="楼主"></em>
                  &nbsp;楼主<span class="pipe">|</span>
                  <em id="authorposton41324297">发表于 2025-9-1 00:52</em>
                </div>
                <div class="pi"><strong><a><em>16</em></a></strong></div>
                <div id="postmessage_41324297">楼主回复内容</div>
              </div>
              <div id="post_41324298">
                <div class="authi">
                  <a class="xw1" href="space-uid-2.html">普通用户</a>
                  <em class="authicn" id="authicon999"></em>
                  <em>发表于 2026-12-22 01:05</em>
                </div>
                <div class="pi"><strong><a><em>17</em></a></strong></div>
                <div id="postmessage_41324298">回退测试内容</div>
              </div>
            </body></html>
        """.trimIndent()

        val page = ForumApiParser.parseDesktopPostPage(html, threadId = "533721", requestedPage = 1)
        assertEquals(2, page.posts.size)
        assertEquals("2025-9-1 00:52", page.posts[0].createdAt)
        assertEquals("2026-12-22 01:05", page.posts[1].createdAt)
    }
}
