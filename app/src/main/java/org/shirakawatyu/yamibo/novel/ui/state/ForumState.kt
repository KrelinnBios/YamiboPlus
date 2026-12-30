package org.shirakawatyu.yamibo.novel.ui.state

import org.shirakawatyu.yamibo.novel.bean.forum.ForumBanner
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThread
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail

data class ForumDisplayQuery(
    val orderBy: String,
    val filter: String? = null,
    val typeId: String? = null,
    val digest: Int? = null
)

enum class ForumSort(
    val orderBy: String,
    val filter: String?,
    val digest: Int?,
    val label: String
) {
    LAST_REPLY("lastpost", null, null, "最新回复"),
    HOT("heats", "heat", null, "热门"),
   精华("lastpost", "digest", 1, "精华"),
    NEW("dateline", "author", null, "新帖");

    val apiValue: String get() = orderBy

    fun resolveQuery(filterType: String?): ForumDisplayQuery {
        val cleanType = filterType?.takeIf(String::isNotBlank)
        return ForumDisplayQuery(
            orderBy = orderBy,
            filter = if (cleanType != null) "typeid" else filter,
            typeId = cleanType,
            digest = digest
        )
    }
}

data class ForumState(
    val categories: List<ForumCategory> = emptyList(),
    val banners: List<ForumBanner> = emptyList(),
    val selectedForum: ForumBoard? = null,
    val threads: List<ForumThread> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val sortBy: ForumSort = ForumSort.LAST_REPLY,
    val filterType: String? = null,
    val availableTypes: Map<String, String> = emptyMap(),
    val avatarRetryGeneration: Int = 0
) {
    // 排序/精华、分类 ID、可选分类和分页均只属于当前板块，进入首页、切区或刷新时恢复默认。
    internal fun forBoard(board: ForumBoard?) = ForumState(
        categories = categories,
        banners = banners,
        selectedForum = board,
        sortBy = ForumSort.LAST_REPLY
    )
}

/** Filtered replies may omit categories; keep the board's catalog and its established order. */
internal fun mergeBoardTypes(
    current: Map<String, String>,
    incoming: Map<String, String>,
    selectedTypeId: String?
): Map<String, String> = when {
    incoming.isEmpty() -> current
    selectedTypeId == null -> incoming
    else -> current + incoming
}

data class ForumThreadState(
    val thread: ForumThreadDetail? = null,
    val posts: List<ForumPost> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMore: Boolean = false,
    val onlyOriginalPoster: Boolean = false,
    val reverseOrder: Boolean = false,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val verificationUrl: String? = null,
    val threadHtml: String = "",
    val initialPostId: String = "",
    val avatarRetryGeneration: Int = 0
) {
    internal val canSavePosition: Boolean get() = !onlyOriginalPoster && !reverseOrder
}
