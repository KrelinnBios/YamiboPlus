package org.shirakawatyu.yamibo.novel.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy

/** A profile action may only target the same user and the corresponding forum form. */
internal object FriendActionLinks {
    fun peer(url: String, operation: String, expectedUid: String? = null): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        if (!ForumImageSessionPolicy.isTrustedForumOrigin(parsed) || parsed.encodedPath != "/home.php") return null
        if (operation !in setOf("add", "ignore")) return null
        if (listOf("mod", "ac", "op", "uid").any { parsed.queryParameterValues(it).size != 1 }) return null
        if (parsed.queryParameter("mod") != "spacecp" || parsed.queryParameter("ac") != "friend" ||
            parsed.queryParameter("op") != operation) return null
        val uid = parsed.queryParameter("uid")?.takeIf { it.matches(Regex("[1-9][0-9]*")) } ?: return null
        return uid.takeIf { expectedUid == null || expectedUid == uid }
    }

    fun formUrl(uid: String, operation: String): String {
        require(uid.matches(Regex("[1-9][0-9]*")) && operation in setOf("add", "ignore"))
        return HttpUrl.Builder().scheme("https").host("bbs.yamibo.com").addPathSegment("home.php")
            .addQueryParameter("mod", "spacecp").addQueryParameter("ac", "friend")
            .addQueryParameter("op", operation).addQueryParameter("uid", uid)
            .apply { if (operation == "ignore") addQueryParameter("confirm", "1") }
            .addQueryParameter("mobile", "no").build().toString()
    }
}
