package org.shirakawatyu.yamibo.novel.bean.space

import org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm

data class UserSpaceProfile(
    val uid: String,
    val username: String,
    val avatarUrl: String?,
    val groupTitle: String = "",
    val stats: List<Pair<String, String>> = emptyList(),
    val details: List<Pair<String, String>> = emptyList(),
    val signature: String = "",
    val befriendUrl: String? = null,
    val removeFriendUrl: String? = null,
    val pmUrl: String? = null
)

data class SpaceTabLink(
    val name: String,
    val url: String,
    val active: Boolean = false
)

data class CreditLogEntry(
    val name: String,
    val detail: String,
    val change: String,
    val time: String
)

data class CreditLogPage(
    val tabs: List<SpaceTabLink>,
    val entries: List<CreditLogEntry>,
    val page: Int = 1,
    val totalPages: Int = 1,
    val nextUrl: String? = null,
    val previousUrl: String? = null
)

data class SpaceAlbum(
    val uid: String,
    val id: String,
    val name: String,
    val coverUrl: String,
    val picCount: Int = 0
)

data class SpaceAlbumPicture(
    val thumbUrl: String,
    val originalUrl: String
)

data class SpaceAlbumPage(
    val name: String = "",
    val tabs: List<SpaceTabLink> = emptyList(),
    val albums: List<SpaceAlbum> = emptyList(),
    val pictures: List<String> = emptyList(),
    val pictureItems: List<SpaceAlbumPicture> = pictures.map { SpaceAlbumPicture(it, it) },
    val page: Int = 1,
    val totalPages: Int = 1,
    val nextUrl: String? = null,
    val previousUrl: String? = null
)

data class SpaceWallComment(
    val id: String,
    val authorUid: String,
    val authorName: String,
    val avatarUrl: String?,
    val time: String,
    val content: String,
    val replyUrl: String = "",
    val deleteUrl: String = "",
    val quoteText: String = "",
    val contentImages: List<ForumInlineImage> = emptyList(),
    val quoteImages: List<ForumInlineImage> = emptyList()
)

data class SpaceWallPage(
    val comments: List<SpaceWallComment>,
    val canPost: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val nextUrl: String? = null,
    val previousUrl: String? = null
)

data class ProfileFormChoice(
    val value: String,
    val label: String
)

data class ProfileFormItem(
    val name: String,
    val label: String,
    val hint: String = "",
    val value: String = "",
    val options: List<ProfileFormChoice> = emptyList(),
    val privacyField: String? = null,
    val privacyValue: String? = null,
    val privacyOptions: List<ProfileFormChoice> = emptyList(),
    val isLongText: Boolean = false,
    val regionPrefix: String? = null
)

data class DistrictOption(
    val id: String,
    val name: String
)

data class BlogEditorData(
    val blogId: String?,
    val subject: String,
    val messageHtml: String,
    val classId: String,
    val visibility: String,
    val categories: List<ProfileFormChoice>,
    val visibilities: List<ProfileFormChoice>,
    val form: DiscuzForm
)

data class ForumPermissionRow(
    val boardName: String,
    val permissions: List<Pair<String, String>>
)

data class UserGroupInfo(
    val currentGroupTitle: String,
    val summaryLines: List<String> = emptyList(),
    val permissions: List<Pair<String, String>> = emptyList(),
    val tabs: List<SpaceTabLink> = emptyList(),
    val isForumPermissions: Boolean = false,
    val boardPermissions: List<ForumPermissionRow> = emptyList()
)
