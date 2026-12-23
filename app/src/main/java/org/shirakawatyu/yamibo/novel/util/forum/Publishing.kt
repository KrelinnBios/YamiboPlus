package org.shirakawatyu.yamibo.novel.util.forum

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser
import org.shirakawatyu.yamibo.novel.util.looksLikeChallengePage

/** 仅接收日志、发主题、编辑楼层三个入口。删除、管理和其它操作不能落到编辑器。 */
internal data class EditorTarget(
    val blog: Boolean,
    val blogId: String? = null,
    val fid: String = "",
    val tid: String = "",
    val pid: String = "",
    val poll: Boolean = false
) {
    val editing get() = blogId != null || pid.isNotEmpty()
    val title get() = when {
        blog -> if (editing) "编辑日志" else "写日志"
        editing -> "编辑帖子"
        poll -> "发布投票"
        else -> "发表主题"
    }

    fun draftKey(uid: String) =
        "$uid:${if (blog) "blog" else "post"}:${blogId.orEmpty()}:$fid:$tid:$pid" +
            if (poll) ":poll" else ""

    fun validate(form: DiscuzForm) {
        val action = form.action.toHttpUrlOrNull()
        check(action != null && action.isHttps && action.host == "bbs.yamibo.com" && action.port == 443 &&
            !form["formhash"].isNullOrBlank() && form["message"] != null) {
            "论坛未返回完整的编辑表单，请检查登录状态和编辑权限"
        }
        fun field(key: String) = action.queryParameter(key) ?: form[key]
        if (blog) {
            check(action.encodedPath == "/home.php" && field("mod") == "spacecp" &&
                field("ac") == "blog" && field("op").orEmpty() in listOf("", "edit") &&
                field("blogid").orEmpty().ifEmpty { "0" } == (blogId ?: "0") && form["subject"] != null) {
                "日志编辑目标不匹配，已停止提交"
            }
            val visibility = form["friend"]
            check(visibility in blogVisibilities &&
                form.choices["friend"].orEmpty().any { it.first == visibility }) {
                "此日志的可见范围需要在论坛编辑器中确认"
            }
        } else {
            check(action.encodedPath == "/forum.php" && field("mod") == "post" &&
                field("action") == (if (editing) "edit" else "newthread") && field("fid") == fid &&
                (if (editing) field("tid") == tid && field("pid") == pid else form["subject"] != null)) {
                "帖子编辑目标不匹配，已停止提交"
            }
            if (poll) {
                check(field("special") == "1" && form["tpolloption"] == "1" &&
                    form["polloption[]"] != null && form["maxchoices"] != null &&
                    form["expiration"] != null) {
                    "论坛没有提供可用的投票表单，请确认当前板块的发帖权限"
                }
            } else if (!editing) {
                check(field("special").orEmpty() in setOf("", "0")) { "论坛返回了不同类型的发帖表单" }
            }
        }
    }

    companion object {
        val blogVisibilities = listOf("0", "1", "3")

        fun restoredVisibility(current: String, draft: String): String =
            if (blogVisibilities.indexOf(draft) > blogVisibilities.indexOf(current)) draft else current

        fun parse(url: String): EditorTarget? {
            val u = url.toHttpUrlOrNull() ?: return null
            if (!u.isHttps || u.host != "bbs.yamibo.com" || u.port != 443) return null
            fun id(key: String) = u.queryParameter(key)?.takeIf { it.matches(Regex("[1-9][0-9]*")) }
            if (u.encodedPath == "/home.php" && u.queryParameter("mod") == "spacecp" &&
                u.queryParameter("ac") == "blog") {
                return when (u.queryParameter("op")) {
                    null -> if (u.queryParameter("blogid") == null) EditorTarget(true) else null
                    "edit" -> EditorTarget(true, blogId = id("blogid") ?: return null)
                    else -> null
                }
            }
            if (u.encodedPath != "/forum.php" || u.queryParameter("mod") != "post") return null
            val fid = id("fid") ?: return null
            return when (u.queryParameter("action")) {
                "newthread" -> when (u.queryParameter("special")) {
                    null, "0" -> EditorTarget(false, fid = fid)
                    "1" -> EditorTarget(false, fid = fid, poll = true)
                    else -> null
                }
                "edit" -> EditorTarget(false, fid = fid, tid = id("tid") ?: return null, pid = id("pid") ?: return null)
                else -> null
            }
        }
    }
}

private val forumSmileyTokenPattern = Regex("""\[em:([1-9]|[12][0-9]|30):\]""")

internal fun forumSmileyHtml(token: String): String? {
    val id = forumSmileyTokenPattern.matchEntire(token)?.groupValues?.get(1) ?: return null
    return """<img src="https://bbs.yamibo.com/static/image/smiley/comcom/$id.gif" />"""
}

/** Converts displayed forum smileys back to the editable token without trusting arbitrary image URLs. */
internal fun forumSmileyEditorText(text: String, images: List<ForumInlineImage>): String {
    val pathPattern = Regex("""/static/image/smiley/comcom/([1-9]|[12][0-9]|30)\.gif""", RegexOption.IGNORE_CASE)
    val result = StringBuilder(text)
    var nextOffset = text.length
    for (image in images.sortedByDescending { it.offset }) {
        val label = image.alternateText
        val end = image.offset + label.length
        if (label.isEmpty() || image.offset < 0 || end > nextOffset ||
            end > text.length || !text.regionMatches(image.offset, label, 0, label.length)
        ) continue
        val url = image.url.toHttpUrlOrNull() ?: continue
        if (!ForumImageSessionPolicy.isTrustedForumOrigin(url)) continue
        val id = pathPattern.matchEntire(url.encodedPath)?.groupValues?.get(1) ?: continue
        result.replace(image.offset, end, "[em:$id:]")
        nextOffset = image.offset
    }
    return result.toString()
}

internal data class BlogText(val text: String, val source: Boolean) {
    fun html(images: List<UploadedImage> = emptyList()): String {
        val imageCodes = BlogImagePublishing.includedIn(text, source, images).map(UploadedImage::code).toSet()
        val html = if (source) text else text.replace("\r\n", "\n").split('\n')
            .joinToString("<br />") { line ->
                line.trim().takeIf { it in imageCodes } ?: forumSmileyTokenPattern.replace(TextNode(line).outerHtml()) { match ->
                    requireNotNull(forumSmileyHtml(match.value))
                }
            }
        val doc = Jsoup.parseBodyFragment(html)
        require(doc.text().isNotBlank() || doc.selectFirst("img[src]") != null) { "请输入日志正文" }
        return html
    }

    companion object {
        fun read(html: String): BlogText {
            val lines = html.replace(Regex("(?i)<br\\s*/?>"), "\n")
            // 富文本保留原始标签和图片，避免解析为纯文本后覆盖已有排版。
            return if (Regex("<[!/a-zA-Z][^>]*>").containsMatchIn(lines)) BlogText(html, true)
            else BlogText(Parser.unescapeEntities(lines, false), false)
        }
    }
}

internal fun confirmPublication(body: String, posted: String, final: String, blog: Boolean) {
    val url = final.toHttpUrlOrNull()
    check(url != null && url.host == "bbs.yamibo.com" && url.isHttps &&
        url.queryParameter("mod") != "logging") { "请先重新登录，再核对发表结果" }
    val destination = if (blog) {
        url.queryParameter("do") == "blog" || url.encodedPath.startsWith("/blog-")
    } else {
        url.queryParameter("mod") == "viewthread" || url.encodedPath.startsWith("/thread-")
    }
    check(body.isNotBlank()) { "未收到发表结果，请先核对论坛记录" }
    if (SpaceMobileParser.isLoginRequired(body)) error("登录已过期，请重新登录")
    if (looksLikeChallengePage(body)) error("论坛要求验证，请先核对发表结果")
    // 登录、验证和未知重定向都不能单独作为发表成功的依据。
    DiscuzFormClient.requireActionSuccess(body, posted, if (destination) final else posted, isAjax = false)
}
