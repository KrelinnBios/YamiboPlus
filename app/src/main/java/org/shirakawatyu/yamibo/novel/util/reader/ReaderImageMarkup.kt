package org.shirakawatyu.yamibo.novel.util.reader

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.shirakawatyu.yamibo.novel.bean.Content
import org.shirakawatyu.yamibo.novel.bean.ContentType
import org.shirakawatyu.yamibo.novel.constant.RequestConfig

/** Shared novel-image normalization, including Discuz's lazy image and attachment markup. */
internal object ReaderImageMarkup {
    private val sourceAttributes = listOf("zoomfile", "file", "zsrc", "data-src", "data-original", "src")
    private val tooltipSelector = ".aimg_tip, [id^=aimg_][id$=_menu], ignore_js_op .tip_4, .savephotop"
    private const val signatureSelector = ".sign, .signature, [id^=signature_], .quote, blockquote"
    private const val messageSelector = "[id^=postmessage_], .message, .postmessage"
    private val imageMarker = Regex("""\|\|\|YAMIBO_READER_IMG_(\d+)\|\|\|""")
    private val ignoredPaths = listOf("/static/image/", "/uc_server/avatar.php", "/uc_server/data/avatar/", "/template/", "/common/", "/block/")

    fun resolveImageUrl(raw: String, baseUrl: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        val base = baseUrl.toHttpUrlOrNull() ?: "${RequestConfig.BASE_URL}/".toHttpUrlOrNull() ?: return null
        val url = base.resolve(value) ?: return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        val path = url.encodedPath.lowercase()
        if (ignoredPaths.any { it in path } || path.endsWith("/none.gif") || path.endsWith("/loading.gif")) return null
        return if (url.host == "bbs.yamibo.com" && url.scheme == "http" && url.port == 80) {
            url.newBuilder().scheme("https").port(443).build().toString()
        } else url.toString()
    }

    fun imageUrl(image: Element): String? = sourceAttributes.firstNotNullOfOrNull {
        resolveImageUrl(image.attr(it), image.baseUri())
    }

    fun hasAttachmentHints(message: Element): Boolean =
        message.selectFirst("$tooltipSelector, .pattl, img[id^=aimg_], a[href*=mod=attachment]") != null ||
            Regex("""\[attach(?:img)?]\d+\[/attach(?:img)?]""", RegexOption.IGNORE_CASE).containsMatchIn(message.wholeText())

    /** Keep authorized inline images and explicitly marked image attachments from the same post. */
    fun cleanMessage(source: Element, includeAdjacent: Boolean = false): Element {
        val copy = source.clone()
        copy.select(tooltipSelector).remove()
        copy.select("ignore_js_op a[href*=mod=attachment]").filter { link ->
            link.text().trim() in setOf("\u4e0b\u8f7d\u9644\u4ef6", "\u4e0b\u8f09\u9644\u4ef6", "\u4fdd\u5b58\u5230\u56fe\u5e93", "\u4fdd\u5b58\u5230\u5716\u5eab")
        }.forEach { it.remove() }
        val seen = linkedSetOf<String>()
        val seenIds = linkedSetOf<String>()
        copy.select("img").forEach { image ->
            val url = imageUrl(image)
            if (url == null) {
                image.remove()
            } else {
                seen += url
                image.id().takeIf { it.startsWith("aimg_") }?.let(seenIds::add)
                sourceAttributes.forEach(image::removeAttr)
                image.attr("src", url)
            }
        }
        if (includeAdjacent) {
            val container = source.parents().firstOrNull {
                it.id().startsWith("post_") || it.id().startsWith("pid")
            }
            container?.select("img[id^=aimg_], .pattl img, .img_one img, .img_list img")
                ?.filter { it.closest(messageSelector) == null && it.closest(signatureSelector) == null && it.closest(tooltipSelector) == null }
                ?.forEach { image ->
                    val url = imageUrl(image) ?: return@forEach
                    val id = image.id().takeIf { it.startsWith("aimg_") }
                    if (url in seen || id != null && id in seenIds) return@forEach
                    seen += url
                    if (id != null) seenIds += id
                    copy.appendElement("img").attr("src", url).apply {
                        if (id != null) attr("id", id)
                    }
                }
        }
        return copy
    }

    data class ApiImage(val aid: String, val file: String, val baseUrl: String)

    /** Use only explicit image attachment metadata returned by the authorized API. */
    fun apiMessage(message: String, images: List<ApiImage>, base: String): Element {
        val root = Jsoup.parseBodyFragment(message, base).body()
        val byId = images.mapNotNull { image ->
            val raw = image.file.trim()
            if (raw.isEmpty()) return@mapNotNull null
            val address = when {
                raw.startsWith("https://") || raw.startsWith("http://") || raw.startsWith("//") || raw.startsWith("/") -> raw
                image.baseUrl.isNotBlank() -> image.baseUrl.trimEnd('/') + "/" + raw.trimStart('/')
                else -> return@mapNotNull null
            }
            resolveImageUrl(address, base)?.let { image.aid to it }
        }.toMap()
        val seen = root.select("img").mapNotNull(::imageUrl).toMutableSet()
        val seenIds = root.select("img[id^=aimg_]").map { it.id().removePrefix("aimg_") }.toMutableSet()
        val attachmentMarker = Regex("""\[attach(?:img)?](\d+)\[/attach(?:img)?]""", RegexOption.IGNORE_CASE)
        fun replaceMarkers(node: org.jsoup.nodes.Node) {
            if (node is TextNode) {
                val value = node.wholeText
                var cursor = 0
                var changed = false
                attachmentMarker.findAll(value).forEach { match ->
                    val aid = match.groupValues[1]
                    val address = byId[aid] ?: return@forEach
                    if (match.range.first > cursor) node.before(TextNode(value.substring(cursor, match.range.first)))
                    if (aid !in seenIds && seen.add(address)) {
                        node.before(Element("img").attr("id", "aimg_$aid").attr("src", address))
                        seenIds += aid
                    }
                    cursor = match.range.last + 1
                    changed = true
                }
                if (changed) {
                    if (cursor < value.length) node.before(TextNode(value.substring(cursor)))
                    node.remove()
                }
            } else {
                node.childNodes().toList().forEach(::replaceMarkers)
            }
        }
        replaceMarkers(root)
        byId.forEach { (aid, address) ->
            if (aid !in seenIds && seen.add(address)) {
                root.appendElement("img").attr("src", address).attr("id", "aimg_$aid")
            }
        }
        return cleanMessage(root)
    }

    data class MarkedText(val text: String, val images: List<String>)

    /** Insert an inert marker on its own line before text extraction so the novel keeps image order. */
    fun markImages(node: Element, loadImages: Boolean): MarkedText {
        val copy = node.clone()
        val urls = mutableListOf<String>()
        copy.select("img").forEach { image ->
            val url = imageUrl(image)
            if (loadImages && url != null) {
                val marker = "|||YAMIBO_READER_IMG_${urls.size}|||"
                urls += url
                image.before(Element("br"))
                image.before(TextNode(marker))
                image.before(Element("br"))
            }
            image.remove()
        }
        return MarkedText(
            HTMLUtil.toText(copy.html()).replace(Regex("""\[attachimg]\d+\[/attachimg]""", RegexOption.IGNORE_CASE), ""),
            urls
        )
    }

    fun withoutMarkers(text: String): String = imageMarker.replace(text, "")

    /** Split after heading recognition so the images inherit the correct chapter and order. */
    fun contentParts(
        text: String,
        images: List<String>,
        chapterTitle: String?,
        chapterStart: Boolean
    ): List<Content> {
        if (images.isEmpty()) return if (text.isNotBlank()) {
            listOf(Content(text, ContentType.TEXT, chapterTitle, chapterStart = chapterStart))
        } else emptyList()
        val result = mutableListOf<Content>()
        var cursor = 0
        var startsChapter = chapterStart
        fun add(value: String, type: ContentType) {
            if (value.isBlank()) return
            result += Content(value, type, chapterTitle, chapterStart = startsChapter)
            startsChapter = false
        }
        imageMarker.findAll(text).forEach { match ->
            val index = match.groupValues[1].toIntOrNull() ?: return@forEach
            val url = images.getOrNull(index) ?: return@forEach
            add(text.substring(cursor, match.range.first).trim(), ContentType.TEXT)
            add(url, ContentType.IMG)
            cursor = match.range.last + 1
        }
        add(text.substring(cursor).trim(), ContentType.TEXT)
        return result
    }
}
