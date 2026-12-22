package org.shirakawatyu.yamibo.novel.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Convert a forum-provided personal PM entry to its full conversation, never a compose popup. */
internal object PrivateMessageLinks {
    private val origin = "https://bbs.yamibo.com/".toHttpUrlOrNull()!!

    fun normalize(url: String, expectedUid: String? = null): HttpUrl? {
        val parsed = origin.resolve(url.trim().replace("&amp;", "&")) ?: return null
        if (!YamiboPostLinkUtil.isForumUrl(parsed.toString()) || parsed.encodedPath != "/home.php") return null
        if (listOf("mod", "do", "subop", "ac", "op", "touid", "page").any {
                parsed.queryParameterValues(it).size > 1
            }) return null
        val uid = parsed.queryParameter("touid")?.takeIf { it.matches(Regex("[1-9][0-9]*")) } ?: return null
        if (expectedUid != null && uid != expectedUid) return null
        val direct = parsed.queryParameter("mod") == "space" && parsed.queryParameter("do") == "pm" &&
            parsed.queryParameter("subop") in listOf(null, "view")
        val composer = parsed.queryParameter("mod") == "spacecp" && parsed.queryParameter("ac") == "pm" &&
            parsed.queryParameter("op") in listOf(null, "showmsg") &&
            "pmsubmit" !in parsed.queryParameterNames
        if (!direct && !composer) return null
        val page = if (direct) parsed.queryParameter("page") else null
        if (page != null && (page.toIntOrNull() ?: 0) <= 0) return null
        return origin.newBuilder().addPathSegment("home.php")
            .addQueryParameter("mod", "space").addQueryParameter("do", "pm")
            .addQueryParameter("subop", "view").addQueryParameter("touid", uid)
            .apply { if (page != null) addQueryParameter("page", page) }
            .addQueryParameter("mobile", "no").build()
    }
}
