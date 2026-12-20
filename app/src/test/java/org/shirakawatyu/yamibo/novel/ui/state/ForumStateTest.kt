package org.shirakawatyu.yamibo.novel.ui.state

import org.junit.Assert.assertEquals
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory

class ForumStateTest {
    @Test
    fun boardAndIndexNavigationDropBoardSpecificFiltersAndPagination() {
        val board = ForumBoard("30", "中文百合漫画区")
        val subforum = ForumBoard("37", "百合漫画图源区")
        val categories = listOf(ForumCategory("1", "漫画", listOf(board)))
        val initial = ForumState(categories = categories, sortBy = ForumSort.LAST_REPLY)
        val filtered = initial.copy(
            selectedForum = board, sortBy = ForumSort.精华, filterType = "8",
            availableTypes = mapOf("8" to "分类"),
            page = 3, totalPages = 8, hasMore = true, isLoading = true, error = "加载失败"
        )
        assertEquals(initial, filtered.forBoard(null))
        assertEquals(initial.copy(selectedForum = subforum), filtered.forBoard(subforum))
    }

    @Test
    fun forumSortResolveQueryMapsDiscuzSortAndDigestParameters() {
        assertEquals(
            ForumDisplayQuery(orderBy = "lastpost", filter = null, typeId = null, digest = null),
            ForumSort.LAST_REPLY.resolveQuery(null)
        )
        assertEquals(
            ForumDisplayQuery(orderBy = "heats", filter = "heat", typeId = null, digest = null),
            ForumSort.HOT.resolveQuery(null)
        )
        assertEquals(
            ForumDisplayQuery(orderBy = "lastpost", filter = "digest", typeId = null, digest = 1),
            ForumSort.精华.resolveQuery(null)
        )
        assertEquals(
            ForumDisplayQuery(orderBy = "dateline", filter = "author", typeId = null, digest = null),
            ForumSort.NEW.resolveQuery(null)
        )
        assertEquals(
            ForumDisplayQuery(orderBy = "lastpost", filter = "typeid", typeId = "12", digest = 1),
            ForumSort.精华.resolveQuery("12")
        )
        assertEquals(
            ForumDisplayQuery(orderBy = "heats", filter = "typeid", typeId = "12", digest = null),
            ForumSort.HOT.resolveQuery("12")
        )
    }

    @Test
    fun filteredPagesKeepTheFullCategoryCatalogAndItsOrder() {
        val catalog = linkedMapOf("4" to "Announcements", "399" to "Events", "400" to "Anime")
        val filtered = linkedMapOf("399" to "Events", "400" to "Anime")
        assertEquals(catalog.toList(), mergeBoardTypes(catalog, filtered, selectedTypeId = "4").toList())
        assertEquals(catalog, mergeBoardTypes(catalog, emptyMap(), selectedTypeId = "399"))
        assertEquals(filtered, mergeBoardTypes(catalog, filtered, selectedTypeId = null))
        assertEquals(filtered, mergeBoardTypes(emptyMap(), filtered, selectedTypeId = "399"))
    }

}
