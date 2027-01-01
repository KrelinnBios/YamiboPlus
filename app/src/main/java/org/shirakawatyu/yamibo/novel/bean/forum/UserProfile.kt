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
    // HTML unread markers are positive evidence; their absence is not a read receipt.
    fun withProfileEvidence(profile: MessageUnreadStatus?): MessageUnreadStatus =
        MessageUnreadStatus(
            if (profile?.privateMessage == true) true else privateMessage,
            if (profile?.notice == true) true else notice
        )

    // Opportunistic forum responses may contain zeros even when the member profile
    // shows an unread marker. Only an explicit member-profile check clears badges.
    fun positiveEvidence(): MessageUnreadStatus =
        MessageUnreadStatus(privateMessage.takeIf { it == true }, notice.takeIf { it == true })

    val anyUnread: Boolean?
        get() = if (privateMessage == true || notice == true) true
        else if (privateMessage == false && notice == false) false else null
}
