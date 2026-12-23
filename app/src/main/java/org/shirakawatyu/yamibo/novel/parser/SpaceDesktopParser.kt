package org.shirakawatyu.yamibo.novel.parser

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.jsoup.Jsoup
import org.shirakawatyu.yamibo.novel.util.PrivateMessageLinks
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.shirakawatyu.yamibo.novel.bean.space.BlogComment
import org.shirakawatyu.yamibo.novel.bean.space.BlogContentBlock
import org.shirakawatyu.yamibo.novel.bean.space.BlogDetail
import org.shirakawatyu.yamibo.novel.bean.space.DoingComment
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage
import org.shirakawatyu.yamibo.novel.util.forum.forumSmileyEditorText
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageBubble
import org.shirakawatyu.yamibo.novel.bean.space.PrivateMessageConversation
import org.shirakawatyu.yamibo.novel.bean.space.SpaceCategory
import org.shirakawatyu.yamibo.novel.bean.space.SpaceFriendFilter
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListPage
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.util.AppErrorLog

/** 电脑版空间日志解析器。权限由页面实际输出的操作链接决定。 */
object SpaceDesktopParser {
    private const val ORIGIN = "https://bbs.yamibo.com"
    private val datePattern = Regex("\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}\\s+\\d{1,2}:\\d{2}")

    fun parseListPage(kind: SpacePageKind, html: String): SpaceListPage {
        val document = Jsoup.parse(html, ORIGIN)
        val items = when (kind) {
            SpacePageKind.BLOG -> parseBlogList(document)
            SpacePageKind.DOING -> parseDoingList(document)
            SpacePageKind.FRIEND -> parseFriendList(document)
            SpacePageKind.USER_THREAD -> parseThreadList(document)
            SpacePageKind.PRIVATE_MESSAGE -> parseMessageList(document)
            SpacePageKind.NOTICE -> parseNoticeList(document)
        }
        return SpaceListPage(
            items = items,
            previousUrl = pageUrl(document, true),
            nextUrl = pageUrl(document, false),
            categories = if (kind != SpacePageKind.BLOG) emptyList() else document.select("a[href*='classid=']").mapNotNull { link ->
                Regex("[?&]classid=(\\d+)").find(link.attr("href"))?.groupValues?.get(1)
                    ?.let { SpaceCategory(it, link.text().trim()) }
            }.filter { it.name.isNotBlank() }.distinctBy { it.id },
            friendFilters = if (kind != SpacePageKind.BLOG) emptyList() else document.select("select[name=fuidsel] option[value]").mapNotNull { option ->
                val uid = option.attr("value")
                if (uid.matches(Regex("[1-9]\\d*"))) SpaceFriendFilter(uid, option.text().trim()) else null
            }.filter { it.name.isNotBlank() }.distinctBy { it.uid }
        )
    }

    /**
     * 点评列表本身没有时间列；从精确楼层页优先匹配点评正文取得发布时间，
     * 找不到点评节点时退回该楼层的发布时间，避免列表长期显示空时间。
     */
    fun parseUserThreadTargetTimes(
        html: String,
        postId: String,
        excerpts: List<String>
    ): Map<String, String> {
        if (postId.isBlank() || html.isBlank() || excerpts.isEmpty()) return emptyMap()
        val document = Jsoup.parse(html, ORIGIN)
        val whitespace = Regex("\\s+")
        val comments = ForumApiParser.parseComments(document, postId).map {
            it.message.trim().replace(whitespace, " ") to it.createdAt
        }
        val publishedTime by lazy(LazyThreadSafetyMode.NONE) {
            val candidates = sequence {
                document.selectFirst("#authorposton$postId")?.let { yield(it) }
                document.selectFirst("#authorposton_$postId")?.let { yield(it) }
                document.selectFirst("#post_$postId .authi em[id^=authorposton]")?.let { yield(it) }
                document.selectFirst("table#pid$postId .authi em[id^=authorposton]")?.let { yield(it) }
                document.select("#post_$postId .authi em, table#pid$postId .authi em")
                    .filterNot { it.hasClass("authicn") || it.id().startsWith("authicon") }
                    .forEach { yield(it) }
            }
            candidates.firstNotNullOfOrNull { element -> datePattern.find(element.text())?.value }.orEmpty()
        }
        return excerpts.associateWith { excerpt ->
            val normalized = excerpt.trim().replace(whitespace, " ")
            val time = comments.firstOrNull { (message, _) ->
                normalized.isNotBlank() && (message.contains(normalized) || normalized.contains(message))
            }?.second.orEmpty()
            datePattern.find(time)?.value ?: publishedTime
        }
    }

    private fun parseBlogList(document: Document): List<SpaceListItem> =
        document.select(".xld > dl.bbda").mapNotNull { item ->
            val link = item.selectFirst("dt a[href*='blog-']") ?: return@mapNotNull null
            val id = Regex("blog-\\d+-(\\d+)").find(link.attr("href"))?.groupValues?.get(1)
                ?: return@mapNotNull null
            val authorLinks = item.select(
                "dd a[href*='space-uid-'], " +
                    "dd a[href*='mod=space'][href*='uid=']:not([href*='do=blog'])"
            )
            // 电脑版好友日志的第一个空间链接位于 dd.m 头像内，没有文本；
            // 作者名要取后面正文 dd 中的非空链接，uid 则允许从头像链接兜底。
            val authorLink = authorLinks.firstOrNull { it.text().trim().isNotBlank() }
            val authorUid = extractUid(authorLink?.attr("href").orEmpty())
                ?: authorLinks.firstNotNullOfOrNull { extractUid(it.attr("href")) }
                ?: ""
            val metadataTexts = item.select("dd .xg1, dt .xg1")
                .map { it.text().trim() }
            val managementLinks = item.select(
                "dd.xg1 a[href*='spacecp'][href*='ac=blog']"
            )
            val stickLink = managementLinks.firstOrNull {
                it.id().startsWith("blog_stick_") || it.attr("href").contains("op=stick")
            }
            SpaceListItem.Blog(
                blogId = id,
                title = link.text().trim(),
                category = item.selectFirst("a[href*='classid=']")?.text()?.trim().orEmpty(),
                time = metadataTexts.firstOrNull { datePattern.containsMatchIn(it) }.orEmpty(),
                summary = item.selectFirst("dd[id^=blog_article_]")?.text()?.trim().orEmpty(),
                authorName = authorLink?.text()?.trim().orEmpty(),
                url = link.absUrl("href"),
                authorUid = authorUid,
                authorAvatarUrl = item.selectFirst(
                    "a[href*='space-uid-'] img, " +
                        "a[href*='mod=space'][href*='uid=']:not([href*='do=blog']) img, " +
                        "img[src*='avatar'], img[zsrc*='avatar'], img[data-src*='avatar']"
                )?.let(::listAvatarUrl)
                    ?: authorUid.takeIf(String::isNotBlank)
                        ?.let { "$ORIGIN/uc_server/avatar.php?uid=$it&size=small" },
                visibilityText = extractBlogVisibilityText(metadataTexts),
                editUrl = managementLinks.firstOrNull {
                    it.attr("href").contains("op=edit")
                }?.absUrl("href").orEmpty(),
                deleteUrl = managementLinks.firstOrNull {
                    it.id().startsWith("blog_delete_") || it.attr("href").contains("op=delete")
                }?.absUrl("href").orEmpty(),
                stickUrl = stickLink?.absUrl("href").orEmpty(),
                isPinned = item.select("dt > span.xi1")
                    .any { it.text().trim() == "置顶" } ||
                    stickLink?.text()?.trim() == "取消置顶"
            )
        }

    private fun parseDoingList(document: Document): List<SpaceListItem> =
        document.select(".xld.xlda > dl, .doing_list_box li.doing_list_li").mapNotNull { item ->
            // 电脑版第一条空间链接位于头像中，本身没有文本；作者名必须从正文 dd 中取。
            val contentCell = item.selectFirst("dd.ptm.xs2, .do_comment, .message")
                ?: return@mapNotNull null
            val user = contentCell.children().firstOrNull { child ->
                child.tagName() == "a" && extractUid(child.attr("href")) != null
            } ?: return@mapNotNull null
            val uid = extractUid(user.attr("href")) ?: return@mapNotNull null
            val content = contentCell.children().firstOrNull { it.tagName() == "span" }
                ?.let(::forumTextWithImages)
                ?.takeIf { it.text.isNotBlank() }
                ?: forumTextWithImages(contentCell.clone().apply {
                        children().firstOrNull { child ->
                            child.tagName() == "a" && extractUid(child.attr("href")) != null
                        }?.remove()
                    })
            val normalizedContent = content.withoutDoingPrefix()
            val comments = parseDoingComments(item.select("dd.cmt > ul > li"), uid, user.text().trim())
            val commentBox = item.selectFirst("dd.cmt[id]")
            val doId = commentBox?.id()?.substringAfterLast('_').orEmpty().ifBlank {
                Regex("dl(\\d+)$").find(item.id())?.groupValues?.getOrNull(1).orEmpty()
            }
            val replyLink = item.selectFirst("dd.ptn.xg1 a[onclick*='docomment_form']")
            SpaceListItem.Doing(
                doId = doId,
                uid = uid,
                name = user.text().trim(),
                avatarUrl = item.selectFirst("dd.m.avt img, .avatar img, .mimg img")
                    ?.let(::listAvatarUrl)
                    ?: "$ORIGIN/uc_server/avatar.php?uid=$uid&size=small",
                // 评论也使用 .xg1；只取条目底部的发布时间，避免误取第一条评论时间。
                time = item.selectFirst("dd.ptn.xg1 > span.y, .mtime > span, .mtime")
                    ?.text()
                    ?.trim()
                    .orEmpty(),
                content = normalizedContent.text,
                contentImages = normalizedContent.images,
                comments = comments,
                spaceUrl = user.absUrl("href"),
                replyUrl = doingReplyUrl(replyLink),
                deleteUrl = item.selectFirst(
                    "dd.ptn.xg1 a[href*='ac=doing'][href*='op=delete']"
                )?.absUrl("href").orEmpty()
            )
        }

    private val doingIndent = Regex("""(?:^|;)\s*padding-left\s*:\s*(\d+)em\s*(?:;|$)""", RegexOption.IGNORE_CASE)

    // Discuz 的两个模板均按树的先序输出平铺列表，每层缩进 2em。
    // dtls / dtll 会循环复用，不能单凭类名认定层数，更不能按相邻昵称配对。
    internal fun parseDoingComments(rows: List<Element>, ownerUid: String, ownerName: String): List<DoingComment> {
        val parents = mutableMapOf<Int, DoingComment>()
        return rows.mapNotNull { item ->
            val style = item.attr("style")
            val indent = doingIndent.find(style)?.groupValues?.get(1)?.toIntOrNull()
            val depth = when {
                indent != null && indent % 2 == 0 -> indent / 2
                style.isBlank() && item.hasClass("ptn") && item.hasClass("pbn") &&
                    !item.hasClass("dtls") && !item.hasClass("dtll") -> 0
                // 精简模板可能不带 style。仅在树中只有根评论时，紧随的 dtls 才能确定为第一层。
                style.isBlank() && item.hasClass("dtls") && parents.size == 1 && parents.containsKey(0) -> 1
                else -> null
            }
            if (depth == null) parents.clear() else parents.keys.removeAll { it >= depth }
            val comment = parseDoingComment(item) ?: return@mapNotNull null
            val parent = depth?.let { parents[it - 1] }
            if (depth != null) parents[depth] = comment
            when {
                depth == 0 -> comment.copy(replyToName = ownerName, replyToUid = ownerUid, repliesToRecord = true)
                parent != null -> comment.copy(replyToName = parent.authorName, replyToUid = parent.authorUid)
                else -> comment
            }
        }
    }

    private fun parseDoingComment(item: Element): DoingComment? {
        val author = item.children().firstOrNull()?.takeIf {
            it.tagName() == "a" && (it.hasClass("lit") || extractUid(it.attr("href")) != null)
        }
        val content = forumTextWithImages(item.clone().apply {
            if (author != null) children().firstOrNull()?.remove()
            select(".xg1, a[onclick*='docomment_form'], " +
                "a[href*='ac=doing'][href*='op=delete'], div[id*='_form_']")
                .remove()
        }).withoutDoingPrefix()
        if (author == null && content.text.isBlank()) return null
        val replyLink = item.selectFirst("a[onclick*='docomment_form']")
        return DoingComment(
            id = doingReplyArguments(replyLink)?.second.orEmpty(),
            authorName = author?.text()?.trim().orEmpty(),
            authorUid = author?.let { extractUid(it.attr("href")) }.orEmpty(),
            time = item.selectFirst(".xg1")?.text()?.trim()?.removeSurrounding("(", ")").orEmpty(),
            content = content.text,
            contentImages = content.images,
            replyUrl = doingReplyUrl(replyLink),
            deleteUrl = item.selectFirst(
                "a[href*='ac=doing'][href*='op=delete']"
            )?.absUrl("href").orEmpty()
        )
    }

    private fun doingReplyUrl(link: Element?): String {
        val (doId, commentId, key) = doingReplyArguments(link) ?: return ""
        return "$ORIGIN/home.php?mod=spacecp&ac=doing&op=docomment" +
            "&handlekey=msg_$commentId&doid=$doId&id=$commentId&key=$key&mobile=no"
    }

    private fun doingReplyArguments(link: Element?): Triple<String, String, String>? {
        val match = Regex(
            "docomment_form\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*['\"]([^'\"]+)['\"]"
        ).find(link?.attr("onclick").orEmpty()) ?: return null
        return Triple(match.groupValues[1], match.groupValues[2], match.groupValues[3])
    }

    /** 保留记录正文中表情的位置和真实 URL；加载失败时仍显示可读占位。 */
    private fun forumTextWithImages(element: Element): ParsedForumText {
        val copy = element.clone()
        val sourceImages = copy.select("img").mapIndexed { index, image ->
            val url = image.absUrl("src")
            val label = image.attr("alt").trim()
                .ifBlank { image.attr("title").trim() }
                .ifBlank { "[表情]" }
            val marker = "\uE000${index}\uE001"
            image.after(" $marker ")
            image.remove()
            Triple(marker, url, label)
        }
        var text = copy.text().trim()
        val images = mutableListOf<ForumInlineImage>()
        sourceImages.forEach { (marker, url, label) ->
            val markerIndex = text.indexOf(marker)
            if (markerIndex >= 0) {
                text = text.replaceRange(markerIndex, markerIndex + marker.length, label)
                if (url.isNotBlank()) {
                    images += ForumInlineImage(markerIndex, url, label)
                }
            }
        }
        return ParsedForumText(text, images)
    }

    internal data class ParsedForumText(
        val text: String,
        val images: List<ForumInlineImage>
    ) {
        fun withoutDoingPrefix(): ParsedForumText {
            val withoutSeparator = text.removePrefix(":").removePrefix("：")
            val normalized = withoutSeparator.trim()
            val start = text.indexOf(normalized).coerceAtLeast(0)
            return copy(
                text = normalized,
                images = images.mapNotNull { image ->
                    val newOffset = image.offset - start
                    image.takeIf { newOffset in normalized.indices }
                        ?.copy(offset = newOffset)
                }
            )
        }
    }

    private fun parseMessageList(document: Document): List<SpaceListItem> =
        document.select(".pml > dl[id^=pmlist_], #pmlist li, .imglist li").mapNotNull { item ->
            val conversationUrl = item.select("a[href*='subop=view'], a[href*='touid=']").firstNotNullOfOrNull {
                PrivateMessageLinks.normalize(it.absUrl("href"))
            } ?: return@mapNotNull null
            val uid = conversationUrl.queryParameter("touid") ?: return@mapNotNull null
            val content = item.selectFirst("dd.pm_c, .pm_c")
            val peerLink = content?.selectFirst(
                "a[href*='space-uid-'], a[href*='mod=space'][href*='uid=']"
            )
            val time = content?.select(".xg1")
                ?.map { it.text().trim() }
                ?.firstNotNullOfOrNull { datePattern.find(it)?.value }
                ?: datePattern.find(content?.text().orEmpty())?.value.orEmpty()
            SpaceListItem.PrivateMessage(
                touid = uid,
                name = peerLink?.text()?.trim().orEmpty().ifBlank {
                    item.selectFirst(".mtit")?.ownText()?.trim().orEmpty()
                },
                time = time,
                summary = content?.let(::privateMessageSummary).orEmpty(),
                avatarUrl = item.selectFirst("img")?.let { avatarUrl(it) },
                url = conversationUrl.toString(),
                messageCount = item.selectFirst(".pm_o .xg1")?.text()
                    ?.let { Regex("\\d+").find(it)?.value }
                    .orEmpty(),
                isUnread = item.hasClass("newpm") || item.selectFirst(".mtit .mnum") != null
            )
        }

    private fun privateMessageSummary(content: Element): String {
        val cleaned = content.clone().apply {
            select(".o, .pm_o, input, .xg1").remove()
        }
        val lines = Regex("(?i)<br\\s*/?>")
            .split(cleaned.html())
            .map { Jsoup.parseBodyFragment(it, ORIGIN).text().trim() }
            .filter(String::isNotBlank)
        return lines.drop(1).firstOrNull().orEmpty().ifBlank {
            cleaned.selectFirst(".mtxt")?.text()?.trim().orEmpty()
        }
    }

    private fun parseNoticeList(document: Document): List<SpaceListItem> =
        document.select(".nts dl, .imglist li").mapNotNull { item ->
            val body = item.selectFirst(".ntc_body, .mbody, .mtxt") ?: return@mapNotNull null
            val actor = body.selectFirst(
                "a[href*='space-uid-'], a[href*='mod=space'][href*='uid=']"
            )
            val destination = body.select("a[href]").lastOrNull { candidate ->
                val href = candidate.attr("href")
                val isProfileOnly = href.contains("space-uid-", ignoreCase = true) ||
                    (href.contains("mod=space", ignoreCase = true) &&
                        href.contains("uid=", ignoreCase = true) &&
                        !href.contains("do=", ignoreCase = true)) ||
                    href.contains("do=profile", ignoreCase = true)
                !isProfileOnly
            } ?: actor ?: return@mapNotNull null
            val bodyText = body.text().trim().removeSuffix("查看").trim()
            val actorName = actor?.text()?.trim().orEmpty()
            val summary = if (actorName.isNotBlank() && bodyText.startsWith(actorName)) {
                bodyText.removePrefix(actorName).trim()
            } else {
                bodyText
            }
            SpaceListItem.Notice(
                title = actorName.ifBlank { bodyText.take(24) },
                time = item.select("dt .xg1, .mtime, .mtit span")
                    .map { it.text().trim() }
                    .firstNotNullOfOrNull { datePattern.find(it)?.value }
                    .orEmpty(),
                summary = summary,
                avatarUrl = item.selectFirst("img")?.let { avatarUrl(it) },
                url = destination.absUrl("href"),
                isUnread = noticeBodyIsUnread(body),
                noticeId = item.attr("notice").ifBlank { item.id().removePrefix("notice_").takeIf { it.all(Char::isDigit) }.orEmpty() }
            )
        }

    /** 解析电脑版私信会话。列表页直接进入的是 desktop 模板，不能套用手机版气泡选择器。 */
    fun parsePrivateMessageConversation(html: String, url: String): PrivateMessageConversation {
        val document = Jsoup.parse(html, ORIGIN)
        val form = document.selectFirst("#pmform")
        val messages = document.select("#pm_ul > dl[id^=pmlist_]").mapNotNull { item ->
            val content = item.selectFirst("dd.ptm") ?: return@mapNotNull null
            val authorLink = content.selectFirst(
                "a.xw1[href*='space-uid-'], a.xw1[href*='uid=']"
            )
            val authorText = content.selectFirst(".xw1")?.text()?.trim().orEmpty()
            val isSelf = authorLink == null && authorText == "您"
            val message = privateMessageConversationContent(content)
            if (message.text.isBlank()) return@mapNotNull null
            PrivateMessageBubble(
                isSelf = isSelf,
                authorName = if (isSelf) "您" else authorLink?.text()?.trim().orEmpty(),
                avatarUrl = item.selectFirst("dd.avt img")?.let { avatarUrl(it) },
                content = message.text,
                contentImages = message.images,
                time = datePattern.find(content.text())?.value.orEmpty(),
                messageId = item.id()
            )
        }
        val touid = form?.selectFirst("input[name=topmuid], input[name=touid]")
            ?.attr("value")
            ?.trim()
            .orEmpty()
            .ifBlank {
                Regex("[?&]touid=(\\d+)").find(url)?.groupValues?.getOrNull(1).orEmpty()
            }
        val peerName = document.selectFirst(
            ".tbmu .xw1 a[href*='space-uid-'], .tbmu .xw1 a[href*='uid=']"
        )?.text()?.trim().orEmpty()
        return PrivateMessageConversation(
            touid = touid,
            title = peerName.ifBlank { "私信" },
            pmid = Regex("[?&]pmid=(\\d+)")
                .find(form?.attr("action").orEmpty())
                ?.groupValues
                ?.getOrNull(1)
                .orEmpty(),
            formHash = form?.selectFirst("input[name=formhash]")?.attr("value").orEmpty(),
            messages = messages,
            previousUrl = pageUrl(document, previous = true),
            nextUrl = pageUrl(document, previous = false)
        )
    }

    private fun privateMessageConversationContent(content: Element): ParsedForumText {
        val cleaned = content.clone().apply {
            select(".xw1, .xg1").remove()
        }
        return parsePrivateMessageText(cleaned)
    }

    private fun parseFriendList(document: Document): List<SpaceListItem> =
        document.select("#friend_ul li, .buddy li, .xld dl, .imglist li").mapNotNull { item ->
            val link = item.selectFirst("h4 > a[href*='space-uid-'], h4 > a[href*='uid=']")
                ?: item.select("a[href*='space-uid-'], a[href*='uid=']").lastOrNull {
                    extractUid(it.attr("href")) != null
                }
                ?: return@mapNotNull null
            val uid = extractUid(link.attr("href")) ?: return@mapNotNull null
            SpaceListItem.Friend(
                uid = uid,
                name = link.text().trim(),
                avatarUrl = item.selectFirst("img")?.let { avatarUrl(it) },
                statusText = item.selectFirst(".xg1, .mtxt, dd")?.text()?.trim().orEmpty(),
                spaceUrl = link.absUrl("href"),
                pmUrl = item.select("a[href*='ac=pm'], a[href*='do=pm']").firstNotNullOfOrNull {
                    PrivateMessageLinks.normalize(it.absUrl("href"), uid)?.toString()
                }.orEmpty()
            )
        }

    private fun parseThreadList(document: Document): List<SpaceListItem> {
        val entryType = when {
            document.selectFirst("a.a[href*='type=postcomment']") != null -> "点评"
            document.selectFirst("a.a[href*='type=reply']") != null -> "回复"
            else -> ""
        }
        return document.select("#threadlisttableid tr, .tl tbody tr").mapNotNull { row ->
            val link = row.selectFirst("th > a[href]") ?: return@mapNotNull null
            val tid = extractUserThreadId(link.attr("href")) ?: return@mapNotNull null
            val detailCell = row.nextElementSibling()?.selectFirst("td[colspan].xg1")
            val detailLink = detailCell
                ?.selectFirst("a[href*='goto=findpost'][href*='pid=']")
            val destinationUrl = detailLink?.absUrl("href")?.takeIf(String::isNotBlank)
                ?: link.absUrl("href")
            SpaceListItem.UserThread(
                tid = tid,
                title = link.text().trim(),
                time = row.selectFirst("td.by em")?.text()?.trim().orEmpty(),
                forumName = row.selectFirst("th + td a")?.text()?.trim().orEmpty(),
                viewCount = row.selectFirst("td.num em")?.text()?.trim().orEmpty(),
                replyCount = row.selectFirst("td.num a")?.text()?.trim().orEmpty(),
                isClosed = row.selectFirst(".fico-lock, .lock, img[src*='lock']") != null ||
                    row.selectFirst("th .xg1")?.text()?.contains("已关闭") == true,
                isPoll = row.selectFirst(
                    ".fico-vote, [alt='投票'], [title='投票'], img[src*='poll']"
                ) != null,
                url = destinationUrl,
                replyExcerpt = detailLink?.text()?.trim()
                    ?: detailCell?.text()?.trim().orEmpty(),
                entryType = entryType,
                postId = Regex("[?&]pid=(\\d+)").find(destinationUrl)?.groupValues?.getOrNull(1)
                    .orEmpty()
            )
        }
    }

    private fun extractUserThreadId(url: String): String? =
        Regex("[?&](?:tid|ptid)=(\\d+)").find(url)?.groupValues?.getOrNull(1)
            ?: Regex("(?:^|/)thread-(\\d+)").find(url)?.groupValues?.getOrNull(1)

    private fun pageUrl(document: Document, previous: Boolean): String? {
        val labels = if (previous) setOf("上一页", "上一頁", "prev") else setOf("下一页", "下一頁", "next")
        val pageLinks = document.select(
            ".pg a[href], .pgs a[href], a.prev[href], a.nxt[href], " +
                ".prev a[href], .nxt a[href], a[rel=prev][href], a[rel=next][href]"
        )
        val direct = pageLinks.firstOrNull { link ->
            val classes = link.classNames().map(String::lowercase)
            val parentClasses = link.parent()?.classNames()?.map(String::lowercase).orEmpty()
            val classMatches = if (previous) {
                "prev" in classes || "prev" in parentClasses
            } else {
                "nxt" in classes || "next" in classes ||
                    "nxt" in parentClasses || "next" in parentClasses
            }
            val semanticText = listOf(
                link.text(),
                link.attr("title"),
                link.attr("aria-label"),
                link.attr("rel")
            ).joinToString(" ")
            val textMatches = labels.any { semanticText.trim().contains(it, ignoreCase = true) }
            (classMatches || textMatches) &&
                !link.attr("href").startsWith("javascript:", ignoreCase = true)
        }?.absUrl("href")?.takeIf { it.startsWith("http") }
        if (direct != null) return direct

        return numericPageUrl(pageLinks, previous)
    }

    private fun numericPageUrl(pageLinks: List<Element>, previous: Boolean): String? {
        val current = pageLinks
            .flatMap { it.parent()?.select("strong, .a")?.map { node -> node.text().trim() }.orEmpty() }
            .firstNotNullOfOrNull { it.toIntOrNull() }
            ?: return null
        val candidates = pageLinks.mapNotNull { link ->
            val page = Regex("[?&]page=(\\d+)").find(link.attr("href"))
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: link.text().trim().toIntOrNull()
                ?: return@mapNotNull null
            page to link
        }
        val target = if (previous) {
            candidates.filter { it.first < current }.maxByOrNull { it.first }
        } else {
            candidates.filter { it.first > current }.minByOrNull { it.first }
        }
        return target?.second?.absUrl("href")?.takeIf { it.startsWith("http") }
    }

    private fun extractUid(href: String): String? =
        Regex("space-uid-(\\d+)").find(href)?.groupValues?.get(1)
            ?: Regex("[?&]uid=(\\d+)").find(href)?.groupValues?.get(1)

    private fun listAvatarUrl(image: Element): String? =
        sequenceOf("data-src", "zsrc")
            .map(image::absUrl)
            .firstOrNull { it.isNotBlank() }
            ?.replaceFirst(Regex("^http://(?=[^/]*yamibo\\.com)", RegexOption.IGNORE_CASE), "https://")
            ?: avatarUrl(image)

    private fun avatarUrl(image: Element): String? =
        (image.absUrl("src").takeIf(String::isNotBlank)
            ?: image.absUrl("zsrc").takeIf(String::isNotBlank))
            ?.replaceFirst(Regex("^http://(?=[^/]*yamibo\\.com)", RegexOption.IGNORE_CASE), "https://")

    // 正文开始前的分类区才算读取完整，null 表示还需继续读取。
    fun parseBlogCategory(html: String): String? {
        val document = Jsoup.parse(html, ORIGIN)
        if (document.getElementById("blog_article") == null) return null
        return blogCategory(document)
    }

    private fun blogCategory(document: Document): String =
        document.selectFirst(".vw .h p.xg2 a[href*='classid=']")?.text()?.trim().orEmpty()

    fun parseBlogDetail(html: String, url: String): BlogDetail {
        val document = Jsoup.parse(html, ORIGIN)
        val article = document.selectFirst("#blog_article")
            ?: throw IllegalStateException("日志内容为空")
        val expectedOwnerUid = Regex("blog-([1-9][0-9]*)-[0-9]+")
            .find(url)?.groupValues?.get(1)
            ?: Regex("[?&]uid=([1-9][0-9]*)(?:[&#]|$)").find(url)?.groupValues?.get(1)
        val profileLinks = document.select(
            "#pcd a[href], .vw .hm a[href], .vw .h a.xw1[href]"
        ).mapNotNull { link ->
            val href = link.attr("href")
            val isProfile = href.contains("space-uid-") ||
                (href.contains("mod=space") && !href.contains("mod=spacecp") && !href.contains("do=blog"))
            if (isProfile) extractUid(href)?.takeIf { it.toLongOrNull()?.let { uid -> uid > 0 } == true }
                ?.let { it to link }
            else null
        }
        val ownerUid = expectedOwnerUid ?: profileLinks.map { it.first }.distinct().singleOrNull().orEmpty()
        val ownerLinks = profileLinks.filter { it.first == ownerUid }.map { it.second }
        val authorName = ownerLinks.firstNotNullOfOrNull { it.text().trim().takeIf(String::isNotBlank) }.orEmpty()
        val authorAvatar = ownerLinks.firstNotNullOfOrNull { it.selectFirst("img")?.let(::avatarUrl) }
            ?: ownerUid.takeIf(String::isNotBlank)?.let { "$ORIGIN/uc_server/avatar.php?uid=$it&size=small" }
        val blogId = Regex("blog-\\d+-(\\d+)")
            .find(url)
            ?.groupValues
            ?.getOrNull(1)
            ?: Regex("[?&]id=(\\d+)")
                .find(url)
                ?.groupValues
                ?.getOrNull(1)
                .orEmpty()
        val title = document.selectFirst(".vw .ph")?.text()?.trim().orEmpty()
        val category = blogCategory(document)
        val tags = document.select(".vw .h p.xg2 .ptg a")
            .map { it.text().trim() }
            .filter(String::isNotBlank)
        val metaText = document.selectFirst(".vw .h p.xg2")?.text().orEmpty()
        val visibilityText = extractBlogVisibilityText(
            document.select(".vw .h p.xg2 .y, .vw .h p.xg2 .xg1")
                .map { it.text().trim() }
        )
        val viewCount = Regex("已有\\s*(\\d+)\\s*次阅读")
            .find(metaText)
            ?.groupValues
            ?.getOrNull(1)
            .orEmpty()
        val time = datePattern.find(metaText)?.value.orEmpty()
        val comments = parseComments(document)
        val actionLinks = document.select(".vw .o a")
        val managementLinks = document.select(".vw a")
        val commentForm = document.selectFirst("form[id^=quickcommentform]")
        val commentReferer = commentForm
            ?.selectFirst("input[name=referer]")
            ?.attr("value")
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let(::absoluteUrl)
            ?: url

        return BlogDetail(
            blogId = blogId,
            ownerUid = ownerUid,
            category = category,
            title = title,
            authorName = authorName,
            authorAvatarUrl = authorAvatar,
            time = time,
            viewCount = viewCount,
            commentCount = document.selectFirst("#comment_replynum")?.text()?.trim().orEmpty(),
            blocks = parseBlogBlocks(article),
            comments = comments,
            favoriteUrl = actionLinks.firstOrNull { it.id() == "a_favorite" }?.absUrl("href").orEmpty(),
            shareUrl = actionLinks.firstOrNull { it.id() == "a_share" }?.absUrl("href").orEmpty(),
            inviteUrl = actionLinks.firstOrNull { it.id() == "a_invite" }?.absUrl("href").orEmpty(),
            stickUrl = managementLinks.firstOrNull {
                it.text().trim() == "置顶" || it.attr("href").contains("op=stick")
            }?.absUrl("href").orEmpty(),
            editUrl = managementLinks.firstOrNull {
                it.text().trim() == "编辑" || it.attr("href").contains("op=edit")
            }?.absUrl("href").orEmpty(),
            deleteUrl = managementLinks.firstOrNull {
                it.id().contains("delete") || it.attr("href").contains("op=delete")
            }?.absUrl("href").orEmpty(),
            reportUrl = actionLinks.firstOrNull { it.text().trim() == "举报" }
                ?.let { actionUrl(it) }
                .orEmpty(),
            tags = tags,
            visibilityText = visibilityText,
            commentFormUrl = commentForm?.absUrl("action").orEmpty(),
            commentFormHash = commentForm
                ?.selectFirst("input[name=formhash]")
                ?.attr("value")
                ?.trim()
                .orEmpty(),
            commentReferer = commentReferer
        )
    }

    private fun parseComments(document: Document): List<BlogComment> =
        document.select("#comment_ul dl").mapNotNull { item ->
            val id = Regex("comment_(\\d+)_li")
                .find(item.id())
                ?.groupValues
                ?.getOrNull(1)
                ?: return@mapNotNull null
            val authorLink = item.selectFirst("dt a[id^=author_]")
            val authorUid = extractUid(authorLink?.attr("href").orEmpty()).orEmpty()
            val contentElement = item.children().firstOrNull { child ->
                child.tagName() == "dd" && child.id().startsWith("comment_")
            }
            val quoteElement = contentElement?.selectFirst(".quote blockquote")
            val quotedAuthor = quoteElement?.selectFirst("b")?.text()?.trim().orEmpty()
            val quotedContent = quoteElement
                ?.clone()
                ?.apply { select("b").remove() }
                ?.let { formattedForumText(it, captureSmileys = true, stripQuoteSeparator = true) }
            val content = contentElement
                ?.clone()
                ?.apply { select(".quote").remove() }
                ?.let { formattedForumText(it, captureSmileys = true) }
            val actions = item.select("dt span.y a")
            BlogComment(
                id = id,
                authorName = authorLink?.text()?.trim().orEmpty(),
                authorUid = authorUid,
                avatarUrl = item.selectFirst("dd.avt img")?.let { avatarUrl(it) },
                time = item.selectFirst("dt span.xg1")?.text()?.trim().orEmpty(),
                content = content?.text.orEmpty(),
                quotedAuthor = quotedAuthor,
                quotedContent = quotedContent?.text.orEmpty(),
                contentImages = content?.images.orEmpty(),
                quotedContentImages = quotedContent?.images.orEmpty(),
                replyUrl = actions.firstOrNull { it.text().trim() == "回复" }
                    ?.absUrl("href")
                    .orEmpty(),
                editUrl = actions.firstOrNull { it.text().trim() == "编辑" }
                    ?.absUrl("href")
                    .orEmpty(),
                deleteUrl = actions.firstOrNull { it.text().trim() == "删除" }
                    ?.absUrl("href")
                    .orEmpty()
            )
        }

    /** 保留评论中的 br/段落边界，同时给无 alt 的论坛表情留下可见占位。 */
    internal fun parseSmileyText(element: Element): ParsedForumText =
        formattedForumText(element, captureSmileys = true)

    internal fun parsePrivateMessageText(element: Element): ParsedForumText =
        formattedForumText(element, captureSmileys = true, canonicalPmSmileys = true)

    private fun formattedForumText(
        element: Element,
        captureSmileys: Boolean = false,
        stripQuoteSeparator: Boolean = false,
        canonicalPmSmileys: Boolean = false
    ): ParsedForumText {
        val copy = element.clone()
        if (captureSmileys) {
            // HTML indentation is whitespace, not an intentional comment line break.
            fun collapseSourceLineBreaks(node: org.jsoup.nodes.Node) {
                if (node is TextNode) {
                    node.text(node.wholeText.replace(Regex("[\\r\\n]+"), " "))
                } else {
                    node.childNodes().forEach(::collapseSourceLineBreaks)
                }
            }
            collapseSourceLineBreaks(copy)
        }
        var markerPrefix = "\uE000"
        val originalText = copy.wholeText()
        while (markerPrefix in originalText) markerPrefix += "\uE000"
        val sourceImages = copy.select("img").mapIndexed { index, image ->
            val label = image.attr("alt").trim()
                .ifBlank { image.attr("title").trim() }
                .ifBlank { "[表情]" }
            val url = if (captureSmileys) {
                sequenceOf("src", "data-src", "file")
                    .filter { image.blogImageSource(it) != null }
                    .map { image.absUrl(it) }
                    .firstOrNull(::isTrustedForumSmiley)
                    .orEmpty()
            } else ""
            val marker = "$markerPrefix$index\uE001"
            image.after(TextNode(if (canonicalPmSmileys) marker else " $marker "))
            image.remove()
            val displayLabel = if (canonicalPmSmileys && url.isNotBlank()) {
                forumSmileyEditorText(label, listOf(ForumInlineImage(0, url, label)))
            } else label
            url to displayLabel
        }
        copy.select("br").forEach { lineBreak ->
            lineBreak.after(TextNode("\n"))
            lineBreak.remove()
        }
        copy.select("p, li").forEach { block ->
            block.before(TextNode("\n"))
            block.after(TextNode("\n"))
        }
        val normalized = copy.wholeText()
            .replace("\r\n", "\n")
            .replace(Regex("[\\t\\u000B\\f ]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
            .let { if (stripQuoteSeparator) it.removePrefix(":").removePrefix("：").trim() else it }
        return restoreInlineImages(normalized, markerPrefix, sourceImages)
    }

    private fun restoreInlineImages(
        normalized: String,
        markerPrefix: String,
        sourceImages: List<Pair<String, String>>
    ): ParsedForumText {
        val images = mutableListOf<ForumInlineImage>()
        val text = buildString {
            var cursor = 0
            Regex("${Regex.escape(markerPrefix)}(\\d+)\uE001").findAll(normalized).forEach { match ->
                append(normalized.substring(cursor, match.range.first))
                val (url, label) = sourceImages[match.groupValues[1].toInt()]
                if (url.isNotBlank()) images += ForumInlineImage(length, url, label)
                append(label)
                cursor = match.range.last + 1
            }
            append(normalized.substring(cursor))
        }
        return ParsedForumText(text, images)
    }

    // 内嵌图片可能长达数百 KB，先排除本地数据，避免 absUrl 把整段 Base64 当成网址解析。
    private fun Element.blogImageSource(name: String): String? {
        val value = attr(name).trim()
        return value.takeUnless {
            it.isEmpty() || it.startsWith("data:", ignoreCase = true) || it.startsWith("blob:", ignoreCase = true)
        }
    }

    private fun isTrustedForumSmiley(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return ForumImageSessionPolicy.isTrustedForumOrigin(parsed) &&
            parsed.encodedPath.startsWith("/static/image/smiley/", ignoreCase = true)
    }


    fun isPrivateSpace(html: String): Boolean {
        val document = Jsoup.parse(html, ORIGIN)
        val targets = document.select("#ct h2, #messagetext, .showmessage, .alert_error")
        return targets.any { node ->
            val text = node.text()
            text.contains("隐私设置") && (text.contains("不能访问") || text.contains("不允许"))
        }
    }

    private fun parseBlogBlocks(message: Element): List<BlogContentBlock> {
        val working = message.clone()
        working.select("script, style, [style*=display:none], [style*=display: none]").remove()
        val blocks = mutableListOf<BlogContentBlock>()
        val textBuffer = StringBuilder()
        val sourceImages = mutableListOf<Pair<String, String>>()
        var markerPrefix = "\uE000"
        val originalText = working.wholeText()
        while (markerPrefix in originalText) markerPrefix += "\uE000"

        fun flushText() {
            val cleaned = textBuffer.toString()
                .replace("\r\n", "\n")
                .replace(Regex("[\\t\\u000B\\f ]+"), " ")
                .replace(Regex(" *\\n *"), "\n")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
            textBuffer.clear()
            if (cleaned.isNotEmpty()) {
                val rich = restoreInlineImages(cleaned, markerPrefix, sourceImages)
                blocks += BlogContentBlock.Text(rich.text, rich.images)
            }
        }

        fun appendNewline() {
            if (textBuffer.isNotEmpty() && !textBuffer.endsWith("\n")) {
                textBuffer.append('\n')
            }
        }

        fun extractBlogImageUrl(image: Element): String? {
            val raw = listOf("zoomfile", "file", "data-src", "src")
                .firstNotNullOfOrNull { attr ->
                    val value = image.blogImageSource(attr) ?: return@firstNotNullOfOrNull null
                    val resolved = image.absUrl(attr).ifBlank { absoluteUrl(value) }
                    resolved.takeIf { it.startsWith("http", ignoreCase = true) && "/none.gif" !in it }
                }
                ?.takeIf { "static/image/common/" !in it && "static/image/filetype/" !in it }
                ?: return null
            return raw.replaceFirst(Regex("^http://(?=[^/]*yamibo\\.com)", RegexOption.IGNORE_CASE), "https://")
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    val value = node.wholeText.replace('\u00A0', ' ').replace(Regex("[\\r\\n\\t]+"), " ")
                    if (value.isNotEmpty()) textBuffer.append(value)
                }
                is Element -> {
                    val tag = node.normalName()
                    when {
                        tag == "blockquote" || node.hasClass("quote") -> {
                            flushText()
                            val quote = formattedForumText(node, captureSmileys = true)
                            if (quote.text.isNotBlank()) blocks += BlogContentBlock.Quote(quote.text, quote.images)
                        }
                        tag == "br" -> textBuffer.append('\n')
                        tag == "img" -> {
                            val smileyCandidates = sequenceOf("src", "data-src", "file", "zoomfile")
                                .filter { node.blogImageSource(it) != null }
                                .map { node.absUrl(it) }
                                .filter { url ->
                                    url.toHttpUrlOrNull()?.encodedPath?.contains("/smiley/", ignoreCase = true) == true
                                }
                                .toList()
                            if (smileyCandidates.isNotEmpty()) {
                                val label = node.attr("alt").trim()
                                    .ifBlank { node.attr("title").trim() }
                                    .ifBlank { "[表情]" }
                                val url = smileyCandidates.firstOrNull(::isTrustedForumSmiley).orEmpty()
                                val index = sourceImages.size
                                sourceImages += url to label
                                textBuffer.append(markerPrefix).append(index).append('\uE001')
                            } else {
                                extractBlogImageUrl(node)?.let { url ->
                                    flushText()
                                    blocks += BlogContentBlock.Image(url)
                                }
                            }
                        }
                        tag in setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "pre", "tr", "table", "ul", "ol") -> {
                            appendNewline()
                            node.childNodes().forEach(::walk)
                            appendNewline()
                        }
                        else -> node.childNodes().forEach(::walk)
                    }
                }
                else -> node.childNodes().forEach(::walk)
            }
        }

        working.childNodes().forEach(::walk)
        flushText()
        return blocks
    }

    private fun absoluteUrl(value: String): String {
        val trimmed = value.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        return "$ORIGIN/${trimmed.trimStart('/')}"
    }

    private fun actionUrl(link: Element): String {
        val href = link.absUrl("href")
        if (href.isNotBlank() && !href.startsWith("javascript:", ignoreCase = true)) return href
        val onclick = link.attr("onclick")
        val match = Regex("['\"]((?:misc|home)\\.php\\?[^'\"]+)['\"]")
            .find(onclick)
            ?.groupValues
            ?.getOrNull(1)
        return match?.let(::absoluteUrl).orEmpty()
    }
}
