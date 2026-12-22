package org.shirakawatyu.yamibo.novel.bean.forum

data class UserProfile(
    val uid: String,
    val username: String,
    val avatarUrl: String?,
    val groupTitle: String?,
    val credits: Int = 0,
    val totalCredits: Int = 0,
    val partner: Int = 0,
    val posts: Int = 0,
    val threads: Int = 0,
    val digestCount: Int = 0,
    val formhash: String = "",
    val hasNewMessage: Boolean = false,
    val hasNewPrompt: Boolean = false,
    val unreadStatus: MessageUnreadStatus = MessageUnreadStatus()
)

/** Null means the server did not supply this channel's status. */
data class MessageUnreadStatus(val privateMessage: Boolean? = null, val notice: Boolean? = null) {
    val anyUnread: Boolean?
        get() = if (privateMessage == true || notice == true) true
        else if (privateMessage == false && notice == false) false else null
}
