package org.shirakawatyu.yamibo.novel.util.forum

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup

/** Only the recognized album uploader of an authenticated blog editor may accept local photos. */
internal object BlogImagePublishing {
    const val PUBLIC = "0"
    private val uploadUrl = Regex("""(?i)\bupload_url\s*:\s*["']([^"']+)["']""")
    private val positiveId = Regex("[1-9][0-9]*")
    private val validHash = Regex("[0-9a-zA-Z]+")

    fun ticket(html: String, pageUrl: String): UploadTicket? {
        val base = pageUrl.toHttpUrlOrNull()?.takeIf { it.sameForum() && it.encodedPath == "/home.php" &&
            it.queryParameter("mod") == "spacecp" && it.queryParameter("ac") == "blog" } ?: return null
        val doc = Jsoup.parse(DiscuzFormClient.unwrapCdata(html), pageUrl)
        val matches = mutableListOf<UploadTicket>()
        doc.select("form[method=post][enctype=multipart/form-data]").forEach { form ->
            if (base.resolve(form.attr("action"))?.isAlbumUpload() != true ||
                form.selectFirst("input[type=file][name=Filedata]:not([disabled])") == null
            ) return@forEach
            val uid = form.select("input[type=hidden][name=uid]:not([disabled])").singleOrNull()?.attr("value")
            val hash = form.select("input[type=hidden][name=hash]:not([disabled])").singleOrNull()?.attr("value")
            if (uid != null && hash != null) matches += UploadTicket(uid, hash)
        }
        // The standard editor template only renders this button when image upload is allowed.
        if (doc.selectFirst("#icoImg_btn_imgattachlist") != null) {
            doc.select("script:not([src])").forEach { script ->
                val code = script.data()
                val urls = uploadUrl.findAll(code).toList()
                if (urls.size != 1 || base.resolve(urls.single().groupValues[1].replace("&amp;", "&"))
                        ?.isAlbumUpload() != true
                ) return@forEach
                runCatching { ForumImageUploader.parseUploadTicket(code) }.getOrNull()?.let(matches::add)
            }
        }
        return matches.distinct().singleOrNull()?.takeIf {
            positiveId.matches(it.uid) && validHash.matches(it.hash)
        }
    }

    private fun HttpUrl.sameForum(): Boolean =
        isHttps && host == "bbs.yamibo.com" && port == 443 && username.isEmpty() && password.isEmpty()

    private fun HttpUrl.isAlbumUpload(): Boolean =
        sameForum() && encodedPath == "/misc.php" &&
            queryParameterValues("mod") == listOf("swfupload") &&
            queryParameterValues("action") == listOf("swfupload") &&
            queryParameterValues("operation") == listOf("album")

    fun includedIn(body: String, source: Boolean, images: List<UploadedImage>): List<UploadedImage> {
        val plainLines = if (source) emptySet() else body.lineSequence().map(String::trim).toSet()
        val sources = if (source) Jsoup.parseBodyFragment(body).select("img[src]")
            .map { it.attr("src") }.toSet() else emptySet()
        return images.mapNotNull { restoreDraftImage(it.id, it.url, blog = true) }
            .filter { if (source) it.url in sources else it.code in plainLines }
            .distinctBy(UploadedImage::id)
    }
}
