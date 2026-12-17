package org.shirakawatyu.yamibo.novel.util.forum

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Drafts persist only the opaque IDs (and the same-origin URL for blog images).
 * Never restore form credentials or arbitrary request fields from local data.
 */
internal fun restoreDraftImage(id: String, url: String, blog: Boolean): UploadedImage? {
    val numericId = id.toLongOrNull()?.takeIf { it > 0 } ?: return null
    if (numericId.toString() != id) return null
    if (!blog) {
        if (url.isNotEmpty()) return null
        return UploadedImage(id, "[attachimg]$id[/attachimg]", mapOf("attachnew[$id][description]" to ""))
    }

    val parsedUrl = url.toHttpUrlOrNull() ?: return null
    if (!parsedUrl.isHttps || parsedUrl.host != "bbs.yamibo.com" || parsedUrl.port != 443 ||
        parsedUrl.username.isNotEmpty() || parsedUrl.password.isNotEmpty()
    ) return null
    val safeUrl = parsedUrl.toString()
    val escapedUrl = safeUrl.replace("&", "&amp;").replace("\"", "&quot;")
    return UploadedImage(id, "<img src=\"$escapedUrl\">", mapOf("picids[$id]" to id), safeUrl)
}
