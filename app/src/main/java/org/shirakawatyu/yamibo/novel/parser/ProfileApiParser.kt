package org.shirakawatyu.yamibo.novel.parser

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONReader
import com.alibaba.fastjson2.JSONObject
import org.jsoup.Jsoup
import org.shirakawatyu.yamibo.novel.bean.forum.UserProfile
import org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil

object ProfileApiParser {
    private const val FORUM_ORIGIN = "https://bbs.yamibo.com"

    fun parseProfile(rawJson: String): UserProfile {
        val variables = variables(rawJson)
        val uid = variables.stringValue("member_uid").orEmpty()
        val fields = linkedSetOf<String>()
        fun collect(raw: String?): String = stripHtml(raw).also { if (it.isNotBlank()) fields += it }
        val rawUsername = collect(variables.getString("member_username"))
        val formhash = variables.getString("formhash").orEmpty()
        val rawGroupTitle = collect(variables.getString("group_title"))
        val translations = LanguageModeUtil.displayLabels(fields)
        val username = translations[rawUsername] ?: rawUsername
        val groupTitle = translations[rawGroupTitle] ?: rawGroupTitle
        // Discuz 的 credits 是按积分公式计算后的总积分；extcredits2 是单项“积分”。
        val totalCredits = variables.intValue("credits")
        val credits = variables.intValue("extcredits2").takeIf { it > 0 }
            ?: totalCredits
        val partner = variables.intValue("extcredits3")
        val posts = variables.intValue("posts")
        val threads = variables.intValue("threads")
        val digestCount = variables.intValue("digests")
        val notice = variables.getJSONObject("notice")
        val avatarUrl = uid.takeIf { it.isNotEmpty() }?.let {
            "$FORUM_ORIGIN/uc_server/avatar.php?uid=$it&size=small"
        }
        return UserProfile(
            uid = uid,
            username = username,
            avatarUrl = avatarUrl,
            groupTitle = groupTitle,
            credits = credits,
            totalCredits = totalCredits,
            partner = partner,
            posts = posts,
            threads = threads,
            digestCount = digestCount,
            formhash = formhash,
            hasNewMessage = notice?.hasNewMessage() == true,
            hasNewPrompt = notice?.hasNewPrompt() == true,
            unreadStatus = notice?.unreadStatus() ?: MessageUnreadStatus()
        )
    }

    /** 只读当前账号的未读标志，缺失数据不能当成已读。 */
    internal fun parseMessageBadge(rawJson: String, uid: String): Boolean? =
        parseMessageUnreadStatus(rawJson, uid)?.anyUnread

    internal fun parseMessageUnreadStatus(rawJson: String, uid: String): MessageUnreadStatus? {
        val variables = variables(rawJson)
        if (uid.isBlank() || variables.stringValue("member_uid") != uid) return null
        return variables.getJSONObject("notice")?.unreadStatus()
    }

    /** 论坛接口的 Variables 前部包含账号和未读状态，读到这两项即可，不解析帖子正文。 */
    internal fun parseForumMessageBadge(prefix: ByteArray, uid: String): Boolean? =
        parseForumMessageUnreadStatus(prefix, uid)?.anyUnread

    internal fun parseForumMessageUnreadStatus(prefix: ByteArray, uid: String): MessageUnreadStatus? {
        if (uid.isBlank() || uid == "0") return null
        JSONReader.of(prefix).use { reader ->
            if (!reader.nextIfObjectStart()) return null
            while (!reader.isEnd && !reader.nextIfObjectEnd()) {
                when (reader.readFieldName()) {
                    null, "Message" -> return null
                    "Variables" -> break
                    else -> reader.skipValue()
                }
            }
            if (!reader.nextIfObjectStart()) return null
            var memberUid: String? = null
            var notice: JSONObject? = null
            while (!reader.isEnd && !reader.nextIfObjectEnd()) {
                when (reader.readFieldName()) {
                    null -> return null
                    "member_uid" -> memberUid = reader.readString()
                    "notice" -> notice = reader.readJSONObject()
                    else -> reader.skipValue()
                }
                if (memberUid != null && memberUid != uid) return null
                if (memberUid == uid && notice != null) return notice.unreadStatus()
            }
        }
        return null
    }

    private fun JSONObject.unreadStatus() = MessageUnreadStatus(
        privateMessage = intValue("newpm", -1).takeIf { it >= 0 }?.let { it > 0 },
        notice = intValue("newprompt", -1).takeIf { it >= 0 }?.let { it > 0 }
    )

    private fun JSONObject.hasNewMessage() = intValue("newpm") > 0 || hasNewPrompt()
    private fun JSONObject.hasNewPrompt() = intValue("newprompt") > 0

    /**
     * 电脑版个人资料页会提供移动接口缺失的积分和用户组数据。
     * 选择器与论坛实际个人中心结构保持一致，供移动 JSON 接口缺字段时兜底。
     */
    fun parseProfileHtml(html: String): UserProfile {
        val document = Jsoup.parse(html, FORUM_ORIGIN)
        val rawUsername = stripHtml(document.selectFirst(".avatar_bg .name")?.text())
        if (rawUsername.isNullOrBlank()) {
            val desktop = runCatching { SpaceAccountParser.parseUserSpaceProfile(html) }.getOrNull()
                ?: throw IllegalStateException("未读取到个人资料")
            val creditVal = { key: String ->
                desktop.stats.firstOrNull { it.first.contains(key) }?.second
                    ?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() } ?: 0
            }
            val rawDesktopName = stripHtml(desktop.username)
            val rawDesktopGroup = stripHtml(desktop.groupTitle)
            val translations = LanguageModeUtil.displayLabels(
                setOf(rawDesktopName, rawDesktopGroup).filterTo(linkedSetOf(), String::isNotBlank)
            )
            return UserProfile(
                uid = desktop.uid,
                username = translations[rawDesktopName] ?: rawDesktopName,
                avatarUrl = desktop.avatarUrl,
                groupTitle = (translations[rawDesktopGroup] ?: rawDesktopGroup).takeIf(String::isNotBlank),
                credits = creditVal("积分"),
                totalCredits = creditVal("总积分").takeIf { it > 0 } ?: creditVal("积分"),
                partner = creditVal("对象"),
                formhash = document.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
            )
        }

        var uid = ""
        var rawGroupTitle: String? = null
        document.select(".myinfo_list li").forEach { item ->
            val label = item.ownText().trim()
            val value = stripHtml(item.selectFirst("span")?.text())
            when {
                label == "UID" -> uid = value
                label.contains("用户组") || label.contains("用戶組") -> {
                    rawGroupTitle = stripHtml(item.selectFirst("span font")?.text()).ifBlank { value }
                }
            }
        }
        val translations = LanguageModeUtil.displayLabels(
            listOfNotNull(rawUsername, rawGroupTitle).filterTo(linkedSetOf(), String::isNotBlank)
        )
        val username = translations[rawUsername] ?: rawUsername
        val groupTitle = rawGroupTitle?.let { translations[it] ?: it }

        var credits = 0
        var totalCredits = 0
        var partner = 0
        document.select(".user_box li").forEach { item ->
            val text = item.text()
            val value = item.selectFirst("span")?.text()
                ?.replace("点", "")
                ?.replace("點", "")
                ?.trim()
                ?.toIntOrNull() ?: 0
            when {
                text.contains("总积分") || text.contains("總積分") -> totalCredits = value
                text.contains("对象") || text.contains("對象") -> partner = value
                text.contains("积分") || text.contains("積分") -> credits = value
            }
        }

        val hasNewMessage = document.select("a[href]").any { link ->
            link.attr("href").contains("do=pm") && link.selectFirst(".ico_msg") != null
        }
        val hasNewPrompt = document.select("a[href]").any { link ->
            link.attr("href").contains("do=notice") && link.selectFirst(".ico_notice") != null
        }

        val avatarUrl = document.selectFirst(".avatar_m img")?.attr("abs:src")
            ?.substringBefore("?")
            ?.takeIf(String::isNotBlank)
        val formhash = document.selectFirst("input[name=formhash]")?.attr("value").orEmpty()
        return UserProfile(
            uid = uid,
            username = username,
            avatarUrl = avatarUrl,
            groupTitle = groupTitle,
            credits = credits,
            totalCredits = totalCredits,
            partner = partner,
            formhash = formhash,
            hasNewMessage = hasNewMessage || hasNewPrompt,
            hasNewPrompt = hasNewPrompt,
            unreadStatus = MessageUnreadStatus(
                hasNewMessage.takeIf { it }, hasNewPrompt.takeIf { it }
            )
        )
    }

    fun mergeProfile(preferred: UserProfile, fallback: UserProfile): UserProfile = preferred.copy(
        uid = preferred.uid.ifBlank { fallback.uid },
        username = preferred.username.ifBlank { fallback.username },
        avatarUrl = preferred.avatarUrl ?: fallback.avatarUrl,
        groupTitle = preferred.groupTitle ?: fallback.groupTitle,
        credits = preferred.credits.takeIf { it > 0 } ?: fallback.credits,
        totalCredits = preferred.totalCredits.takeIf { it > 0 } ?: fallback.totalCredits,
        partner = preferred.partner.takeIf { it > 0 } ?: fallback.partner,
        posts = preferred.posts.takeIf { it > 0 } ?: fallback.posts,
        threads = preferred.threads.takeIf { it > 0 } ?: fallback.threads,
        digestCount = preferred.digestCount.takeIf { it > 0 } ?: fallback.digestCount,
        formhash = preferred.formhash.ifBlank { fallback.formhash },
        hasNewMessage = preferred.hasNewMessage || fallback.hasNewMessage,
        hasNewPrompt = preferred.hasNewPrompt || fallback.hasNewPrompt,
        unreadStatus = when {
            preferred.uid.isBlank() -> fallback.unreadStatus
            preferred.uid == fallback.uid -> fallback.unreadStatus.withProfileEvidence(preferred.unreadStatus)
            else -> preferred.unreadStatus
        }
    )

    private fun variables(rawJson: String): JSONObject {
        val root = runCatching { JSON.parseObject(rawJson) }
            .getOrElse { throw IllegalStateException("无法解析用户数据", it) }
        val message = root.getJSONObject("Message")
        val messageCode = message?.getString("messageval").orEmpty()
        if (messageCode.isNotBlank()) {
            val detail = message?.getString("messagestr")
                ?.let(::cleanText)
                ?.takeIf(String::isNotBlank)
            throw IllegalStateException(detail ?: "获取用户数据失败（$messageCode）")
        }
        return root.getJSONObject("Variables")
            ?: throw IllegalStateException("用户数据不完整")
    }

    private fun stripHtml(text: String?): String =
        text?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty()

    private fun cleanText(text: String?): String {
        return LanguageModeUtil.displayText(stripHtml(text))
    }

    private fun JSONObject.stringValue(key: String): String? =
        get(key)?.toString()?.trim()?.takeIf(String::isNotBlank)

    private fun JSONObject.intValue(key: String, fallback: Int = 0): Int =
        get(key)?.toString()?.toIntOrNull() ?: fallback
}
