package org.shirakawatyu.yamibo.novel.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForumDesktopParserTest {
    @Test
    fun parsesDesktopForumDisplayWithoutDroppingExtraServerRows() {
        val normalRows = (1..21).joinToString("\n") { index ->
            """
            <tbody id="normalthread_${575400 + index}">
              <tr>
                <th><em>[<a href="forum.php?mod=forumdisplay&amp;fid=33&amp;filter=typeid&amp;typeid=411">水库科研</a>]</em>
                  <a class="s xst" href="thread-${575400 + index}-1-1.html">普通主题 $index</a>
                  ${if (index == 19) """<i class="fico-vote"></i>""" else ""}
                </th>
                <td class="by"><cite><a href="space-uid-${1000 + index}.html">作者$index</a></cite><em>2026-8-22 04:38</em></td>
                <td class="num"><a>12</a><em>169</em></td>
                <td class="by"><cite><a>最后回复者$index</a></cite><em><a>2026-8-22 23:14</a></em></td>
              </tr>
            </tbody>
            """.trimIndent()
        }
        val html = """
            <html><body id="nv_forum" class="pg_forumdisplay">
              <div class="bm_h"><h1><a href="forum-33-1.html">海域區</a>
                <span>今日: <strong>261</strong> | 主题: <strong>72858</strong> | 排名: <strong>2</strong></span>
              </h1></div>
              <div id="forum_rules_33">电脑版版规</div>
              <div id="fd_page_top"><div class="pg"><strong>2</strong>
                <a class="last" href="forum-33-1215.html">... 1215</a>
                <label><span title="共 1215 页"> / 1215 页</span></label>
              </div></div>
              <ul id="thread_types"><li><a href="forum.php?mod=forumdisplay&amp;fid=33&amp;filter=typeid&amp;typeid=411">水库科研<span>229</span></a></li></ul>
              <table id="threadlisttableid">
                <tbody id="stickthread_533721"><tr>
                  <th><a class="s xst" href="thread-533721-1-1.html">电脑版置顶主题</a></th>
                  <td class="by"><cite><a href="space-uid-8.html">筱林透</a></cite><em>2026-5-1 10:00</em></td>
                  <td class="num"><a>5</a><em>77592</em></td>
                  <td class="by"><cite><a>最后回复者</a></cite><em><a>2026-5-9 10:54</a></em></td>
                </tr></tbody>
                $normalRows
              </table>
            </body></html>
        """.trimIndent()

        val result = ForumApiParser.parseDesktopThreadPage(html, forumId = "33", requestedPage = 2)

        assertEquals("海域區", result.forum.name)
        assertEquals(261, result.forum.todayPostCount)
        assertEquals(72858, result.forum.threadCount)
        assertEquals(2, result.forum.rank)
        assertEquals(2, result.page)
        assertEquals(1215, result.totalPages)
        assertTrue(result.hasMore)
        assertEquals("水库科研", result.availableTypes["411"])
        assertEquals(22, result.threads.size)
        assertEquals("575421", result.threads.last().id)
        val sample = result.threads[19]
        assertTrue(result.threads.first().isSticky)
        assertEquals("533721", result.threads.first().id)
        assertEquals("575419", sample.id)
        assertEquals("普通主题 19", sample.subject)
        assertEquals("作者19", sample.authorName)
        assertEquals("最后回复者19", sample.lastPoster)
        assertEquals("2026-8-22 04:38", sample.createdAt)
        assertEquals("2026-8-22 23:14", sample.lastPostAt)
        assertEquals("水库科研", sample.typeName)
        assertEquals("1019", sample.authorId)
        assertEquals(12, sample.replyCount)
        assertEquals(169, sample.viewCount)
        assertFalse(sample.isSticky)
        assertTrue(sample.isPoll)
        assertFalse(result.threads.first().isPoll)
        assertTrue(result.threads.none { it.isDigest })

        val digests = ForumApiParser.parseDesktopThreadPage(html, forumId = "33", requestedPage = 2, digestOnly = true)
        assertTrue(digests.threads.last().isDigest)
        assertFalse(digests.threads.last().isSticky)
    }

    @Test
    fun readsActiveCategoryWithoutTypeIdInHrefAndDigestInTheSameMixedList() {
        val html = """
            <div class="bm_h"><h1><a>Anime</a></h1></div>
            <ul id="thread_types">
              <li id="ttp_all"><a href="forum-5-1.html">All</a></li>
              <li class="xw1 a"><a href="forum-5-1.html">Announcements<span class="xg1 num">75</span></a></li>
              <li><a href="forum.php?mod=forumdisplay&amp;typeid=399">Events<span>35</span></a></li>
            </ul>
            <table id="threadlisttableid">
              <tbody id="stickthread_4"><tr><th><a class="xst" href="thread-4-1-1.html">Pinned</a></th></tr></tbody>
              <tbody id="normalthread_557857"><tr><th><a class="xst" href="thread-557857-1-1.html">Digest</a>
                <span class="tbox tdigest"><i></i></span></th></tr></tbody>
              <tbody id="normalthread_6"><tr><th><a class="xst" href="thread-6-1-1.html">Ordinary</a>
                <span class="tbox thot">Popular</span></th></tr></tbody>
            </table>
        """.trimIndent()
        val page = ForumApiParser.parseDesktopThreadPage(html, "5", 1, selectedTypeId = "4")
        assertEquals(listOf("4" to "Announcements", "399" to "Events"), page.availableTypes.toList())
        assertEquals(listOf("557857"), page.threads.filter { it.isDigest }.map { it.id })
        assertEquals(listOf("4"), page.threads.filter { it.isSticky }.map { it.id })
        val all = ForumApiParser.parseDesktopThreadPage(
            html.replace("id=\"ttp_all\"", "id=\"ttp_all\" class=\"a\"").replace("class=\"xw1 a\"", ""),
            "5", 1, selectedTypeId = "4"
        )
        assertFalse(all.availableTypes.containsKey("4"))
    }

}
