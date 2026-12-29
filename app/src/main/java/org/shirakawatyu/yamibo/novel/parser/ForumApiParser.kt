package org.shirakawatyu.yamibo.novel.parser

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONArray
import com.alibaba.fastjson2.JSONObject
import org.shirakawatyu.yamibo.novel.util.forum.pinnedReplyIds
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBoard
import org.shirakawatyu.yamibo.novel.bean.forum.ForumBanner
import org.shirakawatyu.yamibo.novel.bean.forum.ForumCategory
import org.shirakawatyu.yamibo.novel.bean.forum.ForumComment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumIndex
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostActionForm
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAttachment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostBlock
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPoll
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPollOption
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRating
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostRatingSummary
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostTextPart
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRateOption
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRatePopout
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchItem
import org.shirakawatyu.yamibo.novel.bean.forum.ForumSearchPage
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThread
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadDetail
import org.shirakawatyu.yamibo.novel.bean.forum.ForumThreadPage
import org.shirakawatyu.yamibo.novel.bean.forum.flattenedImages
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzFormClient
import org.shirakawatyu.yamibo.novel.util.looksLikeChallengePage
import kotlin.math.ceil

data class ForumPageMetadata(
    val headImageUrl: String? = null,
    val todayPostCount: Int? = null,
    val threadCount: Int? = null,
    val rank: Int? = null
)

class DesktopThreadChallengeException(val reason: String) : IllegalStateException(reason)

sealed class ForumReplyResult {
    object Posted : ForumReplyResult()
    data class PendingModeration(val message: String) : ForumReplyResult()
    data class Failed(val message: String) : ForumReplyResult()
}

object ForumApiParser {
    private const val FORUM_ORIGIN = "https://bbs.yamibo.com"
    private val postEditTimeRegex =
        Regex("""([0-9]{4}-[0-9]{1,2}-[0-9]{1,2}[ ]*[0-9]{1,2}:[0-9]{2})""")
    private val encodedHtmlTag = Regex(
        """</?([a-z][a-z0-9]*)(?:\s+[^<>]*?)?\s*/?>""",
        RegexOption.IGNORE_CASE
    )
    private val inlineFormattingTags = setOf(
        "a", "b", "big", "del", "em", "font", "i", "ins", "mark", "s", "small",
        "span", "strike", "strong", "sub", "sup", "u"
    )
    private val blockFormattingTags = setOf("br", "div", "p")

    fun parseForumIndex(rawJson: String): ForumIndex {
        val variables = variables(rawJson)
        val forumArray = variables.getJSONArray("forumlist")
            ?: throw IllegalStateException("论坛未返回板块列表")
        val categoryArray = variables.getJSONArray("catlist")
            ?: throw IllegalStateException("论坛未返回板块分类")

        val fields = linkedSetOf<String>()
        fun collectText(value: String?): String = normalizedText(value).also { fields.add(it) }

        val rawForums = forumArray.objects().map { parseBoardRaw(it, ::collectText) }
        val rawCategories = categoryArray.objects().mapNotNull { category ->
            val id = category.stringValue("fid") ?: return@mapNotNull null
            val forumIds = category.getJSONArray("forums")
                ?.mapNotNull { value -> value?.toString()?.takeIf(String::isNotBlank) }
                .orEmpty()
            Triple(id, collectText(category.getString("name")), forumIds)
        }

        val translations = LanguageModeUtil.displayLabels(fields)
        fun display(text: String): String = translations[text] ?: LanguageModeUtil.displayText(text)
        fun translateBoard(board: ForumBoard): ForumBoard = board.copy(
            name = display(board.name),
            description = display(board.description),
            subforums = board.subforums.map(::translateBoard)
        )

        val forumsById = rawForums.map(::translateBoard).associateBy(ForumBoard::id)
        val categories = rawCategories.mapNotNull { (id, rawName, forumIds) ->
            val mappedForums = forumIds.mapNotNull(forumsById::get)
            if (mappedForums.isEmpty()) null else ForumCategory(id = id, name = display(rawName), forums = mappedForums)
        }

        return ForumIndex(categories = categories)
    }

    fun parseFavoriteForums(rawJson: String): List<ForumBoard> {
        val favoriteArray = variables(rawJson).getJSONArray("list") ?: return emptyList()
        val fields = linkedSetOf<String>()
        fun collectText(value: String?): String = normalizedText(value).also { fields.add(it) }

        val rawFavorites = favoriteArray.objects().mapNotNull { favorite ->
            val id = favorite.stringValue("id")
                ?: favorite.stringValue("fid")
                ?: return@mapNotNull null
            val name = collectText(favorite.getString("title") ?: favorite.getString("name"))
            if (name.isBlank()) return@mapNotNull null
            ForumBoard(
                id = id,
                name = name,
                description = collectText(favorite.getString("description")),
                threadCount = favorite.intValue("threads"),
                postCount = favorite.intValue("posts"),
                todayPostCount = favorite.intValue("todayposts")
            )
        }.distinctBy(ForumBoard::id)

        if (rawFavorites.isEmpty()) return emptyList()
        val translations = LanguageModeUtil.displayLabels(fields)
        fun display(text: String): String = translations[text] ?: LanguageModeUtil.displayText(text)
        return rawFavorites.map { board ->
            board.copy(name = display(board.name), description = display(board.description))
        }
    }

    fun parseForumBanners(rawHtml: String): List<ForumBanner> {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        // 论坛首页轮播在不同模板/UA 下可能有多种容器类名
        val slideSelectors = listOf(
            "#forum .index-top-wrapper .yami-swiper .swiper-slide",
            ".index-top-wrapper .yami-swiper .swiper-slide",
            ".slidebox .swiper-slide",
            "#slide .swiper-slide",
            ".img_slide .swiper-slide",
            ".scrool_img .swiper-slide",
            ".scroll_img .swiper-slide",
            ".slide .swiper-slide",
            ".yami-swiper .swiper-slide",
            ".swiper-wrapper .swiper-slide",
            ".swiper-slide",
            ".slidebox ul.slideshow > li",
            "#imgbox ul.slideshow > li",
            "ul.slideshow > li"
        )
        val slides = slideSelectors.asSequence()
            .map { document.select(it) }
            .firstOrNull { it.isNotEmpty() }
            ?: return emptyList()
        return slides.mapNotNull { slide ->
            val image = slide.selectFirst("img[src]")
            val backgroundImage = Regex(
                """background-image\s*:\s*url\(\s*['\"]?([^'\")]+)['\"]?\s*\)""",
                RegexOption.IGNORE_CASE
            ).find(slide.attr("style"))?.groupValues?.getOrNull(1)
            val imageUrl = image?.absUrl("src")?.ifBlank {
                absoluteUrl(image.attr("src")).orEmpty()
            } ?: absoluteUrl(backgroundImage).orEmpty()
            if (imageUrl.isBlank()) return@mapNotNull null
            val link = slide.selectFirst("a[href]")?.attr("href")
                ?.takeIf(String::isNotBlank)
                ?: slide.attr("onclick")
            ForumBanner(
                imageUrl = imageUrl,
                threadId = extractThreadId(link)
            )
        }.distinctBy(ForumBanner::imageUrl)
    }

    fun parseForumPageMetadata(rawHtml: String): ForumPageMetadata =
        parseForumPageMetadata(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"))

    private fun parseForumPageMetadata(document: org.jsoup.nodes.Document): ForumPageMetadata {
        val image = document.selectFirst(
            "#forum > div.forum-headimg img[src], .forum-headimg img[src], " +
                "[id^=forum_rules_] .ptn img.zoom[src], " +
                "[id^=forum_rules_] .ptn img[src], " +
                "[id^=forum_rules_] img.zoom[src]"
        )
        val headImageUrl = image?.let {
            it.absUrl("src").ifBlank {
                absoluteUrl(it.attr("src")).orEmpty()
            }.takeIf(String::isNotBlank)
        }
        val statistics = document.selectFirst(".forumdisplay-top p")
            ?.select("span")
            .orEmpty()
            .map { it.text().trim().replace(",", "").toIntOrNull() }
        return ForumPageMetadata(
            headImageUrl = headImageUrl,
            todayPostCount = statistics.getOrNull(0),
            threadCount = statistics.getOrNull(1),
            rank = statistics.getOrNull(2)
        )
    }

    fun parseForumHeadImage(rawHtml: String): String? =
        parseForumPageMetadata(rawHtml).headImageUrl

    fun parseThreadPage(rawJson: String): ForumThreadPage {
        val variables = variables(rawJson)
        val forumObject = variables.getJSONObject("forum")
            ?: throw IllegalStateException("论坛未返回板块信息")
        val threadArray = variables.getJSONArray("forum_threadlist")
            ?: throw IllegalStateException("论坛未返回主题列表")
        val fields = linkedSetOf<String>()
        fun collect(value: String?): String = normalizedText(value).also { if (it.isNotBlank()) fields += it }
        val typeNames = variables.getJSONObject("threadtypes")
            ?.getJSONObject("types")
            ?.entries
            ?.associate { (id, name) -> id to collect(name?.toString()) }
            .orEmpty()

        val page = variables.intValue("page", 1).coerceAtLeast(1)
        val pageSize = variables.intValue("tpp", 20).coerceAtLeast(1)
        val forum = parseBoardRaw(forumObject, ::collect)
        val threads = threadArray.objects().mapNotNull { value ->
            val id = value.stringValue("tid") ?: return@mapNotNull null
            val typeId = value.stringValue("typeid")?.takeUnless { it == "0" }
            ForumThread(
                id = id,
                subject = collect(value.getString("subject")),
                authorId = value.stringValue("authorid")?.takeUnless { it == "0" },
                authorName = collect(value.getString("author")),
                createdAt = collect(value.getString("dateline")),
                lastPostAt = collect(value.getString("lastpost")),
                lastPoster = collect(value.getString("lastposter")),
                replyCount = value.intValue("replies"),
                viewCount = value.intValue("views"),
                displayOrder = value.intValue("displayorder"),
                isDigest = value.intValue("digest") > 0,
                isPoll = value.intValue("special") == 1,
                typeId = typeId,
                typeName = typeId?.let(typeNames::get)?.takeIf(String::isNotBlank)
            )
        }
        val translations = LanguageModeUtil.displayLabels(fields)
        val subjects = LanguageModeUtil.displayForumPostTexts(threads.mapTo(linkedSetOf()) { it.subject })
        fun display(text: String): String = translations[text] ?: text
        fun translateBoard(board: ForumBoard): ForumBoard = board.copy(
            name = display(board.name),
            description = display(board.description),
            subforums = board.subforums.map(::translateBoard)
        )
        val translatedTypeNames = typeNames.mapValues { (_, v) -> display(v) }
        val translatedThreads = threads.map { thread ->
            thread.copy(
                subject = subjects[thread.subject] ?: thread.subject,
                authorName = display(thread.authorName),
                createdAt = display(thread.createdAt),
                lastPostAt = display(thread.lastPostAt),
                lastPoster = display(thread.lastPoster),
                typeName = thread.typeName?.let(::display)
            )
        }
        val totalThreads = forumObject.intValue("threadcount")
        val hasMore = if (totalThreads > 0) {
            page * pageSize < totalThreads
        } else {
            translatedThreads.count { !it.isSticky } >= pageSize
        }
        val totalPages = if (totalThreads > 0) {
            ceil(totalThreads.toDouble() / pageSize).toInt().coerceAtLeast(1)
        } else if (hasMore) {
            page + 1
        } else {
            page
        }

        return ForumThreadPage(
            forum = translateBoard(forum),
            threads = translatedThreads,
            page = page,
            totalPages = totalPages,
            hasMore = hasMore,
            availableTypes = translatedTypeNames
        )
    }

    /**
     * 解析电脑版 forumdisplay。原生版块页只消费这里产出的结构化数据，
     * 不再依赖 Discuz 移动 API，也不会把电脑版页面直接展示给用户。
     */
    fun parseDesktopThreadPage(
        rawHtml: String,
        forumId: String,
        requestedPage: Int,
        digestOnly: Boolean = false,
        selectedTypeId: String? = null
    ): ForumThreadPage {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        val resolvedPage = document.selectFirst("#fd_page_top .pg strong, .pg strong")
            ?.text()
            ?.trim()
            ?.toIntOrNull()
            ?: requestedPage.coerceAtLeast(1)
        val totalPages = buildList {
            add(resolvedPage)
            document.select(".pg a[href], .pg label span").forEach { element ->
                Regex("(?:page=|forum-\\d+-)(\\d+)")
                    .find(element.attr("href"))
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
                    ?.let(::add)
                Regex("(?:共|/)\\s*(\\d+)\\s*页")
                    .find(element.attr("title") + " " + element.text())
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
                    ?.let(::add)
            }
        }.maxOrNull()?.coerceAtLeast(resolvedPage) ?: resolvedPage

        val heading = document.selectFirst(".bm_h h1")
        // 清理后的字段没有换行，可按整页调用一次 OpenCC，避免逐行重复加载转换词典。
        val fields = linkedSetOf<String>()
        fun collectText(value: String?): String = normalizedText(value).also { fields.add(it) }
        val rawForumName = collectText(
            heading?.selectFirst("a")?.text()
                ?.takeIf(String::isNotBlank)
                ?: document.select("#pt a").lastOrNull()?.text()
        )
        val rawDescription = collectText(document.selectFirst("#forum_rules_$forumId")?.text())
        val headingText = heading?.text().orEmpty().replace(",", "")
        fun headingCount(label: String): Int = Regex("$label\\s*[:：]\\s*(\\d+)")
            .find(headingText)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: 0

        val typeNames = linkedMapOf<String, String>()
        document.select("#thread_types li > a[href]").forEach { link ->
            val typeId = Regex("[?&]typeid=(\\d+)")
                .find(link.attr("href"))
                ?.groupValues
                ?.getOrNull(1)
                ?: selectedTypeId?.takeIf {
                    link.parent()?.let { item -> item.id() != "ttp_all" && item.hasClass("a") } == true
                }
                ?: return@forEach
            val nameNode = link.clone()
            nameNode.select("span").remove()
            collectText(nameNode.text()).takeIf(String::isNotBlank)?.let { typeNames[typeId] = it }
        }

        val threads = document
            .select("tbody[id^=stickthread_], tbody[id^=normalthread_]")
            .asSequence()
            .mapNotNull { row ->
                val id = row.id().substringAfter('_', "").takeIf(String::isNotBlank)
                    ?: return@mapNotNull null
                val subjectLink = row.selectFirst("th a.xst[href]") ?: return@mapNotNull null
                val authorCells = row.select("td.by")
                val authorLink = authorCells.getOrNull(0)?.selectFirst("cite a[href]")
                val lastPostCell = authorCells.getOrNull(1)
                val typeLink = row.selectFirst("th em a[href*='typeid=']")
                val typeId = typeLink?.attr("href")?.let { href ->
                    Regex("[?&]typeid=(\\d+)").find(href)?.groupValues?.getOrNull(1)
                }
                val authorId = authorLink?.attr("href")?.let { href ->
                    Regex("(?:[?&]uid=|space-uid-)(\\d+)")
                        .find(href)
                        ?.groupValues
                        ?.getOrNull(1)
                }
                ForumThread(
                    id = id,
                    subject = collectText(subjectLink.text()),
                    authorId = authorId,
                    authorName = collectText(authorLink?.text()).ifBlank { "匿名" },
                    createdAt = collectText(authorCells.getOrNull(0)?.selectFirst("em")?.text()),
                    lastPostAt = collectText(lastPostCell?.selectFirst("em")?.text()),
                    lastPoster = collectText(lastPostCell?.selectFirst("cite a")?.text()),
                    replyCount = row.selectFirst("td.num a")?.text()?.replace(",", "")
                        ?.toIntOrNull() ?: 0,
                    viewCount = row.selectFirst("td.num em")?.text()?.replace(",", "")
                        ?.toIntOrNull() ?: 0,
                    displayOrder = if (row.id().startsWith("stickthread_")) 1 else 0,
                    isDigest = digestOnly || row.selectFirst(
                        "th .tdigest, td.icn .tdigest, th img[src*=digest_], td.icn img[src*=digest_]"
                    ) != null,
                    isPoll = row.selectFirst(
                        "td.icn .fico-vote, th .fico-vote, td.icn img[src*=poll], th img[src*=poll], " +
                            "td.icn [title=投票], th [title=投票], td.icn img[alt=投票], th img[alt=投票]"
                    ) != null,
                    typeId = typeId,
                    typeName = typeId?.let(typeNames::get)
                        ?: collectText(typeLink?.text()).takeIf(String::isNotBlank)
                )
            }
            // Some boards ignore tpp; their next page still advances by the actual server page size.
            // Trimming here would permanently hide threads between pages.
            .toList()

        val subforums = parseDesktopSubforums(document, forumId, ::collectText)

        if (threads.isEmpty()) {
            val message = document.selectFirst("#messagetext, .showmessage, .alert_error, .nfl .f_c")
                ?.text()
                ?.trim()
            if (!message.isNullOrBlank()) throw IllegalStateException(message)
            if (document.selectFirst("#threadlisttableid, .bm_h") == null) {
                throw IllegalStateException("电脑版版块页未返回主题列表")
            }
        }

        val translations = LanguageModeUtil.displayLabels(fields)
        val subjects = LanguageModeUtil.displayForumPostTexts(threads.mapTo(linkedSetOf()) { it.subject })
        fun display(text: String) = translations[text] ?: LanguageModeUtil.displayText(text)
        val metadata = parseForumPageMetadata(document)
        return ForumThreadPage(
            forum = ForumBoard(
                id = forumId,
                name = display(rawForumName),
                description = display(rawDescription),
                headImageUrl = metadata.headImageUrl,
                threadCount = metadata.threadCount ?: headingCount("主题"),
                todayPostCount = metadata.todayPostCount ?: headingCount("今日"),
                rank = metadata.rank ?: headingCount("排名").takeIf { it > 0 },
                subforums = subforums.map { sub ->
                    sub.copy(
                        name = display(sub.name),
                        description = display(sub.description)
                    )
                }
            ),
            threads = threads.map { thread ->
                thread.copy(
                    subject = subjects[thread.subject] ?: thread.subject,
                    authorName = display(thread.authorName),
                    createdAt = display(thread.createdAt),
                    lastPostAt = display(thread.lastPostAt),
                    lastPoster = display(thread.lastPoster),
                    typeName = thread.typeName?.let(::display)
                )
            },
            page = resolvedPage,
            totalPages = totalPages,
            hasMore = resolvedPage < totalPages,
            availableTypes = typeNames.mapValues { display(it.value) }
        )
    }

    private fun parseDesktopSubforums(
        document: org.jsoup.nodes.Document,
        forumId: String,
        collectText: (String?) -> String = ::normalizedText
    ): List<ForumBoard> {
        val containers = document.select("#subforum_$forumId, .bm.bmw.fl")
        if (containers.isEmpty()) return emptyList()
        return containers.select("a[href]")
            .mapNotNull { link ->
                val href = link.attr("href")
                if (href.contains("typeid=", ignoreCase = true) || href.contains("filter=", ignoreCase = true)) {
                    return@mapNotNull null
                }
                val id = Regex("(?:[?&]fid=|forum-)(\\d+)").find(href)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() && it != forumId }
                    ?: return@mapNotNull null
                val name = collectText(link.text())
                if (name.isBlank()) return@mapNotNull null
                val row = link.closest("tr, dl, li")
                val xi1Count = row?.selectFirst(".xi1")?.text()?.replace(",", "")?.trim()?.toIntOrNull()
                val todayText = row?.selectFirst("h2, dt, .xg1, em")?.text().orEmpty()
                val todayCount = xi1Count
                    ?: Regex("(?:今日\\s*[:：]?\\s*|\\()(\\d+)").find(todayText)
                        ?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: 0
                val description = collectText(row?.selectFirst("p.xg2, dd")?.text())
                ForumBoard(
                    id = id,
                    name = name,
                    description = description,
                    todayPostCount = todayCount
                )
            }
            .distinctBy(ForumBoard::id)
    }

    /**
     * 解析电脑版 viewthread（mobile=no），供 OkHttp 直连帖子详情使用。
     * 若页面未返回楼层且检测到 WAF/验证或空白页，抛出 [DesktopThreadChallengeException] 由调用方回退浏览器数据源。
     */
    fun parseDesktopPostPage(
        rawHtml: String,
        threadId: String,
        requestedPage: Int
    ): ForumPostPage {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        val postContainers = document.select("[id^=post_], .plc[id^=pid]")
            .filter { node ->
                (node.id().matches(Regex("post_\\d+")) || node.id().matches(Regex("pid\\d+"))) &&
                    node.selectFirst("[id^=postmessage_], .message") != null
            }
        if (postContainers.isEmpty()) {
            val hasChallengeScript = document.select("script").any { script ->
                val sig = script.attr("src") + " " + script.data()
                Regex("__noxexpire|/nox_|gangplank_", RegexOption.IGNORE_CASE).containsMatchIn(sig)
            }
            if (hasChallengeScript) {
                throw DesktopThreadChallengeException("论坛触发网页验证")
            }
            val errorText = document.selectFirst("#messagetext, .showmessage, .alert_error, .nfl .f_c")
                ?.text()
                ?.trim()
                ?.takeIf(String::isNotBlank)
            if (errorText != null) {
                throw IllegalStateException(errorText)
            }
            throw DesktopThreadChallengeException("电脑版帖子未返回楼层")
        }

        val resolvedPage = document.selectFirst(".pg strong, .page span")
            ?.text()
            ?.trim()
            ?.toIntOrNull()
            ?: requestedPage.coerceAtLeast(1)
        val totalPages = buildList {
            add(resolvedPage)
            document.select(".pg a[href], .pg label span, .page option").forEach { element ->
                Regex("(?:page=|thread-\\d+-)(\\d+)").find(element.attr("href"))
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::add)
                Regex("(?:共|/)\\s*(\\d+)\\s*页").find(element.attr("title") + " " + element.text())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::add)
                element.text().trim().toIntOrNull()?.let(::add)
            }
        }.maxOrNull()?.coerceAtLeast(resolvedPage) ?: resolvedPage

        val subjectNode = document.selectFirst("#thread_subject, .view_tit, h1.ts, .thread_subject")
            ?.clone()
            ?.apply { select("em").remove() }
        val subject = normalizedText(subjectNode?.text())

        val breadcrumbBoard = document.select("#pt a[href], .z a[href*='mod=forumdisplay']")
            .filter { link ->
                val href = link.attr("href")
                val hasBoardId = Regex("(?:[?&]fid=|forum-)(\\d+)").containsMatchIn(href)
                hasBoardId && !Regex("[?&](?:typeid|filter)=", RegexOption.IGNORE_CASE).containsMatchIn(href)
            }
            .lastOrNull()
        val forumHref = breadcrumbBoard?.attr("href").orEmpty()
        val forumId = Regex("(?:[?&]fid=|forum-)(\\d+)").find(forumHref)
            ?.groupValues?.getOrNull(1).orEmpty()
        val forumName = normalizedText(breadcrumbBoard?.text())

        val statNums = document.select(".pls.ptn.pbn .xi1, .hm.ptn .xi1")
            .mapNotNull { it.text().replace(",", "").trim().toIntOrNull() }
        val viewCount = statNums.getOrNull(0)
            ?: labeledDesktopCount(document, "查看")
            ?: 0
        val replyCount = statNums.getOrNull(1)
            ?: labeledDesktopCount(document, "回复")
            ?: if (totalPages == 1) (postContainers.size - 1).coerceAtLeast(0) else 0

        val isClosed = document.selectFirst("img[src*='locked'], .fico-lock") != null ||
            document.select("#postlist .hm, .ts, .bm_h, .pbn, #fastpostform .ptm")
                .any { it.text().contains("主题已关闭") || it.text().contains("本主题已关闭") }

        val poll = parseForumPoll(document, textTransform = ::normalizedText)
        val ratingSummaries = parseForumPostRatingSummaries(document, textTransform = ::normalizedText)
        val allComments = parseForumPostComments(document, textTransform = ::normalizedText)
        val actionForms = parseAllPostActionForms(document)

        val pinnedIds = pinnedReplyIds(document)
        val posts = postContainers.take(20).mapIndexed { index, container ->
            val messageEl = container.selectFirst("[id^=postmessage_], .message")!!
            val pid = container.id().removePrefix("post_").removePrefix("pid")
                .ifBlank { messageEl.id().removePrefix("postmessage_") }
            val authorLink = container.selectFirst(
                ".authi a.xw1, .authi a[href*='space-uid-'], .authi a[href*='uid='], .pls .pi .authi a"
            )
            val authorId = authorLink?.attr("href")?.let(::extractUidFromSpaceUrl)
            val anonymous = authorId == null
            val authorName = normalizedText(authorLink?.text())
                .ifBlank { normalizedText(container.selectFirst(".authi .xw1, .author")?.text()) }
                .ifBlank { "匿名" }
            val createdAt = extractDesktopPostCreatedAt(container)
            val floorText = container.selectFirst(
                ".pi strong a em, .pi strong a, a[id^=postnum] em, a[id^=postnum], .authi .mtit .y"
            )?.text().orEmpty()
            val floor = Regex("\\d+").find(floorText)?.value?.toIntOrNull() ?: (index + 1)
            val isFirst = floor == 1 || index == 0 && resolvedPage == 1

            val (bodyBlocks, signatureBlocks) = parsePostSections(messageEl, container, ::normalizedText)
            val blocks = bodyBlocks.toMutableList()
            val existingImages = blocks.flattenedImages.toMutableSet()
            container.select("img[id^=aimg_], .pattl img, .img_one img, .img_list img")
                .filter { it.closest("[id^=postmessage_], .message, $postSignatureSelector") == null }
                .forEach { img ->
                    extractImageUrl(img)?.let { imgUrl ->
                        if (existingImages.add(imgUrl)) {
                            blocks += ForumPostBlock.Image(imgUrl, img.attr("alt").trim())
                        }
                    }
                }

            val attachments = container.select("a[href*='mod=attachment'][href*='aid=']")
                .mapIndexedNotNull { attachIndex, link ->
                    if (link.closest(postSignatureSelector) != null ||
                        isImageTooltipAttachmentLink(link, textTransform = ::normalizedText)
                    ) return@mapIndexedNotNull null
                    val href = link.absUrl("href").ifBlank { absoluteUrl(link.attr("href")).orEmpty() }
                    if (href.isBlank() || href.contains("nothumb=yes", ignoreCase = true)) {
                        return@mapIndexedNotNull null
                    }
                    val aid = Regex("[?&]aid=([^&#]+)").find(href)?.groupValues?.getOrNull(1)
                        ?: "${pid}_$attachIndex"
                    val filename = normalizedText(link.selectFirst(".link.f_b, .f_b")?.text())
                        .ifBlank { normalizedText(link.text()) }
                        .ifBlank { "附件 $aid" }
                    if (isImageTooltipActionLabel(filename)) return@mapIndexedNotNull null
                    val ext = href.substringBefore('?').substringAfterLast('.', "").lowercase()
                    val nameExt = filename.substringAfterLast('.', "").lowercase()
                    val isImage = ext in IMAGE_ATTACHMENT_EXTS || nameExt in IMAGE_ATTACHMENT_EXTS
                    ForumPostAttachment(aid, filename, href, isImage)
                }
                .distinctBy(ForumPostAttachment::id)

            val (rateForm, commentForm) = actionForms[pid] ?: (null to null)
            val hasActionBar = container.selectFirst(".pob, .threadlist_foot") != null
            val canRate = if (hasActionBar) {
                container.selectFirst(".pob a[onclick*='action=rate'], .pob a[href*='action=rate'], .threadlist_foot a[href*='action=rate']") != null || rateForm != null
            } else true
            val canComment = if (hasActionBar) {
                container.selectFirst(".pob a[onclick*='action=reply'][onclick*='comment'], .pob a[href*='action=comment'], .threadlist_foot a[href*='action=comment']") != null || commentForm != null
            } else true

            ForumPost(
                id = pid,
                threadId = threadId,
                author = ForumPostAuthor(
                    id = authorId,
                    name = authorName,
                    avatarUrl = avatarUrl(authorId).takeUnless { anonymous },
                    isAnonymous = anonymous
                ),
                createdAt = createdAt,
                editedAt = extractPostEditedAt(messageEl, textTransform = ::normalizedText),
                floor = floor,
                isOriginalPost = isFirst,
                isPinnedReply = !isFirst && pid in pinnedIds,
                blocks = blocks,
                attachments = attachments,
                poll = poll.takeIf { isFirst },
                ratingSummary = ratingSummaries[pid],
                comments = allComments[pid].orEmpty(),
                rateForm = rateForm,
                commentForm = commentForm,
                canRate = canRate,
                canComment = canComment,
                signatureBlocks = signatureBlocks
            )
        }

        val ownerIdFromLink = document.selectFirst("a[href*='authorid=']")?.attr("href")?.let { href ->
            Regex("[?&]authorid=(\\d+)").find(href)?.groupValues?.getOrNull(1)
        }
        val firstAuthor = posts.firstOrNull()?.author ?: ForumPostAuthor(id = ownerIdFromLink, name = "匿名")
        val resolvedAuthor = if (firstAuthor.id == null && ownerIdFromLink != null) {
            firstAuthor.copy(id = ownerIdFromLink, avatarUrl = avatarUrl(ownerIdFromLink))
        } else firstAuthor

        return translatePostPage(
            ForumPostPage(
                thread = ForumThreadDetail(
                    id = threadId,
                    forumId = forumId,
                    subject = subject,
                    author = resolvedAuthor,
                    replyCount = replyCount,
                    viewCount = viewCount,
                    isClosed = isClosed,
                    forumName = forumName,
                    lastPoster = posts.lastOrNull()?.author?.name.orEmpty()
                ),
                posts = posts,
                page = resolvedPage,
                totalPages = totalPages,
                hasMore = resolvedPage < totalPages,
                html = rawHtml
            )
        )
    }

    private fun labeledDesktopCount(document: org.jsoup.nodes.Document, label: String): Int? =
        document.select(".hm, .xg1, .xi1, .thread-stat, .viewthread")
            .asSequence()
            .mapNotNull { node ->
                Regex("$label\\s*[:：]?\\s*([0-9,]+)").find(node.text())
                    ?.groupValues?.getOrNull(1)?.replace(",", "")?.toIntOrNull()
            }
            .firstOrNull()

    /** 解析电脑版全站搜索结果页（search.php?mod=forum）。 */
    fun parseDesktopSearchPage(rawHtml: String, currentUrl: String): ForumSearchPage {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        val fields = linkedSetOf<String>()
        fun collect(value: String?): String = normalizedText(value).also { if (it.isNotBlank()) fields += it }
        val items = document.select("#threadlist li.pbw, .slst li.pbw, .slst li").mapNotNull { row ->
            val titleLink = row.selectFirst("h3.xs3 a[href], a[href*='mod=viewthread'], a[href*='thread-']")
                ?: return@mapNotNull null
            val href = titleLink.absUrl("href").ifBlank { absoluteUrl(titleLink.attr("href")).orEmpty() }
            val tid = extractThreadId(href) ?: return@mapNotNull null
            val title = collect(titleLink.text())
            if (title.isBlank()) return@mapNotNull null
            val paragraphs = row.select("p")
            val statText = paragraphs.firstOrNull { p ->
                p.text().contains("回复") || p.text().contains("查看")
            }?.text().orEmpty()
            val replyCount = Regex("(\\d+)\\s*个?回复").find(statText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val viewCount = Regex("(\\d+)\\s*次?查看").find(statText)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            val metaP = paragraphs.lastOrNull()
            val authorLink = metaP?.selectFirst("a[href*='space-uid-'], a[href*='uid=']")
            val forumLink = metaP?.selectFirst("a[href*='mod=forumdisplay'], a[href*='forum-'], a.xi1")
            val createdAt = metaP?.selectFirst("span")?.text()?.let(::collect)
                ?: postEditTimeRegex.find(metaP?.text().orEmpty())?.value.orEmpty()
            val excerpt = paragraphs.firstOrNull { p ->
                p != metaP && !p.text().contains("个回复") && p.selectFirst("h3") == null
            }?.text()?.let(::collect).orEmpty()
            ForumSearchItem(
                id = tid,
                title = title,
                excerpt = excerpt,
                authorName = collect(authorLink?.text()),
                authorId = authorLink?.attr("href")?.let(::extractUidFromSpaceUrl),
                forumName = collect(forumLink?.text()),
                createdAt = createdAt,
                replyCount = replyCount,
                viewCount = viewCount
            )
        }.distinctBy(ForumSearchItem::id)
        val translations = LanguageModeUtil.displayLabels(fields)
        val authored = LanguageModeUtil.displayForumPostTexts(buildSet {
            items.forEach { item -> add(item.title); add(item.excerpt) }
        })
        fun tr(text: String): String = translations[text] ?: text
        val translatedItems = items.map { item ->
            item.copy(
                title = authored[item.title] ?: item.title,
                excerpt = authored[item.excerpt] ?: item.excerpt,
                authorName = tr(item.authorName),
                forumName = tr(item.forumName),
                createdAt = tr(item.createdAt)
            )
        }

        val resolvedPage = document.selectFirst(".pg strong")?.text()?.trim()?.toIntOrNull() ?: 1
        val totalPages = buildList {
            add(resolvedPage)
            document.select(".pg a[href], .pg label span").forEach { el ->
                Regex("[?&]page=(\\d+)").find(el.attr("href"))?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::add)
                Regex("(?:共|/)\\s*(\\d+)\\s*页").find(el.attr("title") + " " + el.text())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::add)
            }
        }.maxOrNull()?.coerceAtLeast(resolvedPage) ?: resolvedPage

        val nextUrl = document.selectFirst(".pg a.nxt[href], .pgs a.nxt[href], a[rel=next][href]")
            ?.absUrl("href")
            ?.takeIf { it.startsWith("http") }
        val prevUrl = document.selectFirst(".pg a.prev[href], .pgs a.prev[href], a[rel=prev][href]")
            ?.absUrl("href")
            ?.takeIf { it.startsWith("http") }

        return ForumSearchPage(
            items = translatedItems,
            page = resolvedPage,
            totalPages = totalPages,
            nextUrl = nextUrl,
            previousUrl = prevUrl
        )
    }

    fun parsePostPage(rawJson: String, requestedPage: Int): ForumPostPage =
        buildPostPage(variables(rawJson), requestedPage)

    /** 从主题网页中提取当前登录会话的 CSRF formhash。 */
    fun parseFormHash(rawHtml: String): String? =
        Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
            .selectFirst("input[name=formhash][value]")
            ?.attr("value")
            ?.trim()
            ?.takeIf(String::isNotBlank)

    /**
     * 解析 WebView 提取的帖子页 JSON。结构与 [parsePostPage] 一致，但额外字段
     * `extrasHtml` 含有 ratelog/poll，而 `formsHtml` 含有 rate/comment 表单。
     */
    fun parseWebPostPage(rawJson: String, requestedPage: Int): ForumPostPage {
        val root = runCatching { JSON.parseObject(rawJson) }
            .getOrElse { throw IllegalStateException("论坛网页提取结果无法解析", it) }
        val variables = root.getJSONObject("Variables")
            ?: throw IllegalStateException("论坛网页提取结果不完整")
        val parsed = buildPostPage(variables, requestedPage)
        val totalPages = root.getString("totalPages")
            ?.toIntOrNull()
            ?.coerceAtLeast(parsed.page)
            ?: parsed.totalPages
        val extrasHtml = root.getString("extrasHtml").orEmpty()
        val formsHtml = root.getString("formsHtml").orEmpty()
        val ratingSummaries = if (extrasHtml.isBlank()) emptyMap()
        else parseForumPostRatingSummaries(extrasHtml)
        val poll = if (extrasHtml.isBlank()) null else parseForumPoll(extrasHtml)
        val formsSource = listOf(extrasHtml, formsHtml).joinToString(separator = "\n")
        return parsed.copy(
            totalPages = totalPages,
            hasMore = parsed.page < totalPages,
            posts = parsed.posts.map { post ->
                val (rateForm, commentForm) = if (formsSource.isBlank()) {
                    null to null
                } else {
                    parsePostActionForms(formsSource, post.id)
                }
                val comments = if (extrasHtml.isBlank()) emptyList()
                else parseComments(extrasHtml, post.id)
                post.copy(
                    ratingSummary = ratingSummaries[post.id] ?: post.ratingSummary,
                    poll = poll.takeIf { post.isOriginalPost } ?: post.poll,
                    rateForm = rateForm ?: post.rateForm,
                    commentForm = commentForm ?: post.commentForm,
                    comments = if (comments.isNotEmpty()) comments else post.comments
                )
            }
        )
    }

    fun parseForumPostRatingSummaries(rawHtml: String): Map<String, ForumPostRatingSummary> =
        parseForumPostRatingSummaries(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"), ::cleanText)

    private fun parseForumPostRatingSummaries(
        document: org.jsoup.nodes.Document,
        textTransform: (String?) -> String = ::normalizedText
    ): Map<String, ForumPostRatingSummary> {
        return document.select("[id]")
            .filter { it.id().startsWith("ratelog_") }
            .mapNotNull { rateLog ->
                val postId = rateLog.id().removePrefix("ratelog_")
                    .takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                    ?: return@mapNotNull null
                parseForumPostRatingSummary(rateLog, textTransform)?.let { postId to it }
            }
            .toMap()
    }

    /**
     * 解析“全部评分”弹窗（`viewratings`）。优先按桌面版 `table.list` 解析；
     * 若返回 CDATA，则回退到手机版 `li.flex-box.mli`。
     */
    fun parseViewRatings(rawHtml: String): List<Pair<String, String>> {
        val body = if (rawHtml.contains("<![CDATA[")) {
            rawHtml.substringAfter("<![CDATA[").substringBeforeLast("]]>")
        } else rawHtml
        val document = Jsoup.parse(body, "$FORUM_ORIGIN/")
        val results = mutableListOf<Pair<String, String>>()
        document.select("table.list tr").forEach { row ->
            val cells = row.select("td")
            if (cells.size < 3) return@forEach
            val userName = cleanText(cells.getOrNull(1)?.selectFirst("a[href]")?.text())
            val time = cleanText(cells.getOrNull(2)?.text())
            if (userName.isNotBlank() && time.isNotBlank()) {
                results += userName to time
            }
        }
        if (results.isNotEmpty()) return results
        document.select("li.flex-box.mli").mapNotNullTo(results) { row ->
            val userName = row.select(".flex-2.xs1.xg1 .z")
                .getOrNull(1)
                ?.let { cleanText(it.text()) }
                ?.ifBlank { null }
                ?: row.select("a[href*='uid='], a[href*='space-uid-']")
                    .lastOrNull()
                    ?.let { cleanText(it.text()) }
                    ?.ifBlank { null }
                ?: return@mapNotNullTo null
            val time = postEditTimeRegex.find(cleanText(row.text()))
                ?.value
                ?.replace(Regex("\\s+"), " ")
                ?: return@mapNotNullTo null
            userName to time
        }
        return results
    }

    /**
     * 解析“查看全部评分”的完整列表（`viewratings` 弹窗）。
     * 优先按桌面版 `table.list`（积分/用户名/时间/理由四列）解析；
     * 回退到无表头行扫描与手机版 `li.flex-box.mli`（积分/用户名/时间）。
     */
    fun parseAllRatings(rawHtml: String): List<ForumPostRating> {
        val rawRatings = parseAllRatingsRaw(rawHtml)
        if (rawRatings.isEmpty()) return emptyList()
        val fields = linkedSetOf<String>()
        rawRatings.forEach { r ->
            if (r.userName.isNotBlank()) fields += r.userName
            if (r.reason.isNotBlank()) fields += r.reason
            r.createdAt?.takeIf(String::isNotBlank)?.let { fields += it }
        }
        val translations = LanguageModeUtil.displayLabels(fields)
        fun tr(value: String): String = translations[value] ?: value
        return rawRatings.map { r ->
            r.copy(
                userName = tr(r.userName),
                reason = tr(r.reason),
                createdAt = r.createdAt?.let(::tr)
            )
        }
    }

    private fun parseAllRatingsRaw(rawHtml: String): List<ForumPostRating> {
        val body = if (rawHtml.contains("<![CDATA[")) {
            rawHtml.substringAfter("<![CDATA[").substringBeforeLast("]]>")
        } else rawHtml
        val document = Jsoup.parse(body, "$FORUM_ORIGIN/")

        fun isScoreHeader(cell: String): Boolean =
            cell == "积分" || cell == "積分" || cell == "评分" || cell == "評分" ||
                cell.contains("积分") || cell.contains("積分") ||
                cell.contains("评分") || cell.contains("評分") || cell.contains("威望")

        fun isUserHeader(cell: String): Boolean =
            cell == "用户名" || cell == "用戶名" || cell.contains("用户") || cell.contains("用戶")

        fun isSummaryHeaderValue(userName: String, scoreText: String): Boolean =
            userName in setOf("用户名", "用戶名", "总计", "總計") ||
                scoreText in setOf("积分", "積分", "评分", "評分")

        val table = document.selectFirst("table.list") ?: document.selectFirst("table")
        table?.let { ratingTable ->
            val rows = ratingTable.select("tr")
            var headerRowIndex = -1
            var scoreIndex = -1
            var userIndex = -1
            var timeIndex = -1
            var reasonIndex = -1
            for ((index, row) in rows.withIndex()) {
                val cells = row.select("th, td").map { normalizedText(it.text()) }
                val score = cells.indexOfFirst(::isScoreHeader)
                val user = cells.indexOfFirst(::isUserHeader)
                val time = cells.indexOfFirst { it == "时间" || it == "時間" || it.contains("时间") || it.contains("時間") }
                if (user >= 0 || (score >= 0 && cells.size >= 3)) {
                    headerRowIndex = index
                    scoreIndex = if (score >= 0) score else 0
                    userIndex = if (user >= 0) user else if (scoreIndex == 0) 1 else 0
                    timeIndex = if (time >= 0) time else maxOf(scoreIndex, userIndex) + 1
                    reasonIndex = cells.indexOfFirst { it.contains("理由") }
                    break
                }
            }
            if (headerRowIndex >= 0) {
                val ratings = rows.drop(headerRowIndex + 1).mapNotNull { row ->
                    val cells = row.select("td")
                    if (cells.size <= userIndex) return@mapNotNull null
                    // 用户名单元格可能包含头像链接（无文本），优先取带文本的链接。
                    val userAnchor = cells[userIndex].select("a[href]")
                        .firstOrNull { normalizedText(it.text()).isNotBlank() }
                    val userName = userAnchor
                        ?.let { normalizedText(it.text()) }
                        ?.takeIf(String::isNotBlank)
                        ?: normalizedText(cells[userIndex].text())
                    if (userName.isBlank()) return@mapNotNull null
                    val authorUid = userAnchor?.attr("href")?.let(::extractUidFromSpaceUrl)
                    val scoreText = cells.getOrNull(scoreIndex)
                        ?.let { normalizedText(it.text()) }
                        .orEmpty()
                    if (isSummaryHeaderValue(userName, scoreText)) return@mapNotNull null
                    val reason = when {
                        reasonIndex >= 0 -> cells.getOrNull(reasonIndex)?.let { normalizedText(it.text()) }.orEmpty()
                        timeIndex >= 0 && cells.size > timeIndex + 1 ->
                            normalizedText(cells[timeIndex + 1].text())
                        else -> row.selectFirst(".reason, .ratereason, [class*=reason]")
                            ?.let { normalizedText(it.text()) }
                            .orEmpty()
                    }
                    ForumPostRating(
                        userName = userName,
                        score = normalizeRatingScore(scoreText),
                        reason = reason,
                        createdAt = cells.getOrNull(timeIndex)
                            ?.let { normalizedText(it.text()) }
                            ?.takeIf(String::isNotBlank),
                        authorUid = authorUid
                    )
                }
                if (ratings.isNotEmpty()) return ratings
            }

            // 兜底：部分模板没有可读 th 表头，直接扫描包含用户空间链接与分值的 tr 数据行。
            val headerlessRatings = rows.mapNotNull { row ->
                val cells = row.select("td")
                if (cells.size < 2) return@mapNotNull null
                val userAnchor = row.select("a[href*='uid='], a[href*='space-uid-'], a[href*='mod=space']")
                    .firstOrNull { normalizedText(it.text()).isNotBlank() }
                    ?: return@mapNotNull null
                val userName = normalizedText(userAnchor.text())
                if (userName.isBlank()) return@mapNotNull null
                val userCellIdx = cells.indexOfFirst { it.selectFirst("a[href]") != null }
                val scoreCellIdx = cells.indices.firstOrNull { idx ->
                    idx != userCellIdx && Regex("^[+-]\\s*\\d+").containsMatchIn(normalizedText(cells[idx].text()))
                } ?: cells.indices.firstOrNull { idx ->
                    idx != userCellIdx && Regex("[+-]\\s*\\d+").containsMatchIn(normalizedText(cells[idx].text()))
                } ?: return@mapNotNull null
                val scoreText = normalizedText(cells[scoreCellIdx].text())
                if (isSummaryHeaderValue(userName, scoreText)) return@mapNotNull null
                val remainingIndices = cells.indices.filter { it != userCellIdx && it != scoreCellIdx }
                val timeCellIdx = remainingIndices.firstOrNull { idx ->
                    postEditTimeRegex.containsMatchIn(normalizedText(cells[idx].text()))
                } ?: remainingIndices.firstOrNull()
                val reasonCellIdx = remainingIndices.lastOrNull { it != timeCellIdx }
                ForumPostRating(
                    userName = userName,
                    score = normalizeRatingScore(scoreText),
                    reason = reasonCellIdx?.let { normalizedText(cells[it].text()) }.orEmpty(),
                    createdAt = timeCellIdx?.let { normalizedText(cells[it].text()) }?.takeIf(String::isNotBlank),
                    authorUid = userAnchor.attr("href").let(::extractUidFromSpaceUrl)
                )
            }
            if (headerlessRatings.isNotEmpty()) return headerlessRatings
        }

        // 手机版弹窗结构：表头行（积分/用户名/时间）→ 数据行（积分/用户名/时间）→
        // 理由独占一行（div.flex，无理由的评分没有这一行）。按顺序扫描，跳过表头，
        // 把理由行附加到最近一条评分上。
        val mobileRows = document.select("li.flex-box.mli")
        if (mobileRows.isNotEmpty()) {
            val result = mutableListOf<ForumPostRating>()
            for (row in mobileRows) {
                val rowText = normalizedText(row.text())
                val zSpans = row.select(".flex-2.xs1.xg1 .z")
                val secondSpan = zSpans.getOrNull(1)
                    ?.let { normalizedText(it.text()) }
                    ?.ifBlank { null }
                if (secondSpan != null) {
                    // 表头行：第二个 span 是“用户名”。
                    if (secondSpan == "用户名" || secondSpan == "用戶名") continue
                    val createdAt = postEditTimeRegex.find(rowText)
                        ?.value
                        ?.replace(Regex("\\s+"), " ")
                    result += ForumPostRating(
                        userName = secondSpan,
                        score = normalizeRatingScore(
                            zSpans.firstOrNull()?.let { normalizedText(it.text()) }.orEmpty()
                        ),
                        reason = row.select(".reason, .ratereason, [class*=reason]")
                            .firstOrNull()
                            ?.let { normalizedText(it.text()) }
                            .orEmpty(),
                        createdAt = createdAt,
                        authorUid = row.select("a[href]")
                            .firstOrNull {
                                val href = it.attr("href")
                                href.contains("space-uid", ignoreCase = true) ||
                                    href.contains("uid=", ignoreCase = true)
                            }
                            ?.attr("href")
                            ?.let(::extractUidFromSpaceUrl)
                    )
                } else {
                    // 无用户名列 → 可能是理由行（div.flex 单独一行）或“查看全部评分”行。
                    val reason = row.selectFirst("div.flex")
                        ?.let { normalizedText(it.text()) }
                        ?.takeIf(String::isNotBlank)
                        ?: continue
                    if (reason == "查看全部评分" ||
                        reason == "查看全部評分" ||
                        reason.contains("参与人数") ||
                        reason.contains("參與人數") ||
                        reason.contains("总计") ||
                        reason.contains("總計") ||
                        postEditTimeRegex.containsMatchIn(rowText)
                    ) continue
                    val last = result.lastOrNull() ?: continue
                    if (last.reason.isBlank()) {
                        result[result.lastIndex] = last.copy(reason = reason)
                    }
                }
            }
            if (result.isNotEmpty()) return result
        }
        return emptyList()
    }

    private fun normalizeRatingScore(value: String): String =
        Regex("[+-]?\\s*\\d+").find(value)?.value?.replace(" ", "") ?: value

    fun parseForumPoll(rawHtml: String): ForumPoll? =
        parseForumPoll(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"), ::cleanText)

    private fun parseForumPoll(
        document: org.jsoup.nodes.Document,
        textTransform: (String?) -> String = ::normalizedText
    ): ForumPoll? {
        val pollForm = document.selectFirst("form#poll") ?: return null
        val formHash = pollForm.selectFirst("input[name=formhash]")
            ?.attr("value")
            ?.trim()
            ?.takeIf(String::isNotBlank)
        val actionUrl = pollForm.absUrl("action").takeIf(String::isNotBlank)
        val resultRegex = Regex(
            """([0-9]+(?:[.][0-9]+)?)%[ ]*[(（]([0-9]+)\s*票?[)）]"""
        )

        val mobileOptions = pollForm.select(".poll_box p")
        if (mobileOptions.isNotEmpty()) {
            val infoLines = pollForm.select(".poll_txt")
                .map { textTransform(it.text()) }
                .filter(String::isNotBlank)
            val typeLine = infoLines.firstOrNull().orEmpty()
            val participantCount = Regex("""共有[ ]*([0-9]+)[ ]*人""")
                .find(typeLine)
                ?.groupValues
                ?.getOrNull(1)
                ?.toIntOrNull()
            val statusText = pollForm.selectFirst(".poll_box .xi1")
                ?.let { textTransform(it.text()) }
                ?.takeIf(String::isNotBlank)
            val options = mobileOptions.mapNotNull { option ->
                val text = textTransform(option.selectFirst("label")?.text())
                if (text.isBlank()) return@mapNotNull null
                val result = resultRegex.find(textTransform(option.selectFirst("em")?.text()))
                ForumPollOption(
                    text = text,
                    percent = result?.groupValues?.getOrNull(1)?.toFloatOrNull(),
                    voteCount = result?.groupValues?.getOrNull(2)?.toIntOrNull(),
                    id = option.selectFirst("input[name='pollanswers[]']")
                        ?.attr("value")
                        ?.trim()
                        ?.takeIf(String::isNotBlank),
                    imageUrl = option.selectFirst("img")?.let(::extractImageUrl)
                )
            }
            if (options.isEmpty()) return null
            val isMultiple = typeLine.contains("多选") || typeLine.contains("多選")
            val maxChoices = if (isMultiple) {
                Regex("""最多(?:可|能)?[选選](?:[择擇])?\s*(\d+)""").find(typeLine)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            } else 1
            return ForumPoll(
                typeText = typeLine.substringBefore(',').trim().ifBlank { "投票" },
                participantCount = participantCount,
                remainingText = infoLines.drop(1).firstOrNull(),
                options = options,
                statusText = statusText,
                formHash = formHash,
                actionUrl = actionUrl,
                isMultipleChoice = isMultiple,
                hasVoted = statusText?.contains("投过票") == true || statusText?.contains("投過票") == true,
                maxChoices = maxChoices
            )
        }

        val pinfText = textTransform(pollForm.selectFirst(".pinf")?.text())
        val remainingText = textTransform(pollForm.selectFirst(".ptmr")?.text()).takeIf(String::isNotBlank)
        val participantCount = Regex("""共有\s*(\d+)\s*人""").find(pinfText)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
        val isMultiple = pinfText.contains("多选") || pinfText.contains("多選")
        val maxChoices = if (isMultiple) {
            Regex("""最多(?:可|能)?[选選](?:[择擇])?\s*(\d+)""").find(pinfText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        } else 1
        val typeText = when {
            isMultiple -> "多选投票"
            pinfText.contains("单选") || pinfText.contains("單選") -> "单选投票"
            else -> pinfText.substringBefore(',').substringBefore(':').trim().ifBlank { "投票" }
        }

        val rows = pollForm.select(".pcht table tr")
        val desktopOptions = mutableListOf<ForumPollOption>()
        var i = 0
        while (i < rows.size) {
            val row = rows[i]
            val label = row.selectFirst("td.pvt label, label")
            if (label != null) {
                val text = textTransform(label.text())
                val optionId = row.selectFirst("input[name='pollanswers[]']")
                    ?.attr("value")?.trim()?.takeIf(String::isNotBlank)
                val optionImage = row.selectFirst("img")?.let(::extractImageUrl)
                var resultMatch = resultRegex.find(textTransform(row.text()))
                if (resultMatch == null && i + 1 < rows.size && rows[i + 1].selectFirst("td.pvt label, label") == null) {
                    val nextRowText = textTransform(rows[i + 1].text())
                    resultMatch = resultRegex.find(nextRowText)
                    if (resultMatch != null || rows[i + 1].selectFirst(".pbg, .pbr") != null) {
                        i++
                    }
                }
                if (text.isNotBlank()) {
                    desktopOptions += ForumPollOption(
                        text = text,
                        percent = resultMatch?.groupValues?.getOrNull(1)?.toFloatOrNull(),
                        voteCount = resultMatch?.groupValues?.getOrNull(2)?.toIntOrNull(),
                        id = optionId,
                        imageUrl = optionImage
                    )
                }
            }
            i++
        }
        if (desktopOptions.isEmpty()) return null
        val statusText = pollForm.select(".pcht > p, .pcht .xi1, > p")
            .map { textTransform(it.text()) }
            .firstOrNull { it.contains("投过票") || it.contains("投過票") || it.contains("结果") }
        val hasSubmit = pollForm.selectFirst("input[name=pollsubmit], button[name=pollsubmit]") != null
        return ForumPoll(
            typeText = typeText,
            participantCount = participantCount,
            remainingText = remainingText,
            options = desktopOptions,
            statusText = statusText,
            formHash = formHash,
            actionUrl = actionUrl,
            isMultipleChoice = isMultiple,
            hasVoted = !hasSubmit || statusText?.contains("投过票") == true || statusText?.contains("投過票") == true,
            maxChoices = maxChoices
        )
    }

    private fun variables(rawJson: String): JSONObject {
        val root = runCatching { JSON.parseObject(rawJson) }
            .getOrElse { throw IllegalStateException("论坛返回了无法解析的数据", it) }
        val message = root.getJSONObject("Message")
        val messageCode = message?.getString("messageval").orEmpty()
        if (messageCode.isNotBlank()) {
            val detail = message?.getString("messagestr")
                ?.let(::cleanText)
                ?.takeIf(String::isNotBlank)
            throw IllegalStateException(detail ?: "论坛暂时无法访问（$messageCode）")
        }
        return root.getJSONObject("Variables")
            ?: throw IllegalStateException("论坛返回数据不完整")
    }

    private fun parseBoard(value: JSONObject): ForumBoard = parseBoardRaw(value, ::cleanText)

    private fun parseBoardRaw(value: JSONObject, textTransform: (String?) -> String): ForumBoard {
        val id = value.stringValue("fid")
            ?: throw IllegalStateException("板块数据缺少 ID")
        val subforums = value.getJSONArray("sublist")
            ?.objects()
            ?.map { parseBoardRaw(it, textTransform) }
            .orEmpty()
        return ForumBoard(
            id = id,
            name = textTransform(value.getString("name")),
            description = textTransform(value.getString("description")),
            iconUrl = absoluteUrl(value.getString("icon")),
            parentId = value.stringValue("fup")?.takeUnless { it == "0" },
            threadCount = value.intValue("threads", value.intValue("threadcount")),
            postCount = value.intValue("posts"),
            todayPostCount = value.intValue("todayposts"),
            rank = value.getString("rank")?.toIntOrNull(),
            subforums = subforums
        )
    }

    private fun buildPostPage(variables: JSONObject, requestedPage: Int): ForumPostPage {
        val threadObject = variables.getJSONObject("thread")
            ?: throw IllegalStateException("论坛未返回主题详情")
        val postArray = variables.getJSONArray("postlist")
            ?: throw IllegalStateException("论坛未返回楼层数据")
        val thread = parseThreadDetailRaw(
            threadObject,
            variables.getJSONObject("forum")?.stringValue("name"),
            ::normalizedText
        )
        val pageSize = variables.intValue("ppp", 20).coerceAtLeast(1)
        val totalPages = ceil((thread.replyCount + 1).toDouble() / pageSize).toInt().coerceAtLeast(1)
        return postPage(thread, postArray, requestedPage, totalPages, ::normalizedText)
    }

    /** 整页收集帖子文本并只发起一次 OpenCC 批量转换，避免单页上百次重复加载词典。 */
    private fun translatePostPage(page: ForumPostPage): ForumPostPage {
        val fields = linkedSetOf<String>()
        fun collectBlock(block: ForumPostBlock) {
            when (block) {
                is ForumPostBlock.Text -> block.parts.forEach { if (it.text.isNotBlank()) fields += it.text }
                is ForumPostBlock.Image -> if (block.description.isNotBlank()) fields += block.description
                is ForumPostBlock.Quote -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Collapse -> {
                    if (block.title.isNotBlank()) fields += block.title
                    block.blocks.forEach(::collectBlock)
                }
                is ForumPostBlock.Locked -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Notice -> if (block.text.isNotBlank()) fields += block.text
                is ForumPostBlock.Code, is ForumPostBlock.Media -> Unit
            }
        }
        fields += page.thread.subject
        if (page.thread.forumName.isNotBlank()) fields += page.thread.forumName
        fields += page.thread.author.name
        if (page.thread.lastPoster.isNotBlank()) fields += page.thread.lastPoster
        page.posts.forEach { post ->
            fields += post.author.name
            if (post.createdAt.isNotBlank()) fields += post.createdAt
            post.editedAt?.takeIf(String::isNotBlank)?.let { fields += it }
            post.blocks.forEach(::collectBlock)
            post.attachments.forEach { if (it.filename.isNotBlank()) fields += it.filename }
            post.poll?.let { poll ->
                fields += poll.typeText
                poll.remainingText?.let { fields += it }
                poll.statusText?.let { fields += it }
                poll.options.forEach { fields += it.text }
            }
            post.ratingSummary?.let { summary ->
                if (summary.participantText.isNotBlank()) fields += summary.participantText
                if (summary.scoreText.isNotBlank()) fields += summary.scoreText
                summary.ratings.forEach { rating ->
                    if (rating.userName.isNotBlank()) fields += rating.userName
                    if (rating.reason.isNotBlank()) fields += rating.reason
                    rating.createdAt?.takeIf(String::isNotBlank)?.let { fields += it }
                }
            }
            post.comments.forEach { comment ->
                fields += comment.authorName
                if (comment.createdAt.isNotBlank()) fields += comment.createdAt
                if (comment.message.isNotBlank()) fields += comment.message
            }
        }
        fields.removeAll { it.isBlank() }
        if (fields.isEmpty()) return page
        val translations = LanguageModeUtil.displayForumPostTexts(fields)
        fun tr(value: String): String = translations[value] ?: value
        fun translateBlock(block: ForumPostBlock): ForumPostBlock = when (block) {
            is ForumPostBlock.Text -> block.copy(
                parts = block.parts.map { part ->
                    if (part.text.isBlank()) part else part.copy(text = tr(part.text))
                }
            )
            is ForumPostBlock.Image -> if (block.description.isBlank()) block else block.copy(description = tr(block.description))
            is ForumPostBlock.Quote -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Collapse -> block.copy(
                title = if (block.title.isBlank()) block.title else tr(block.title),
                blocks = block.blocks.map(::translateBlock)
            )
            is ForumPostBlock.Locked -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Notice -> if (block.text.isBlank()) block else block.copy(text = tr(block.text))
            is ForumPostBlock.Code, is ForumPostBlock.Media -> block
        }
        return page.copy(
            thread = page.thread.copy(
                subject = tr(page.thread.subject),
                forumName = if (page.thread.forumName.isBlank()) page.thread.forumName else tr(page.thread.forumName),
                author = page.thread.author.copy(name = tr(page.thread.author.name)),
                lastPoster = if (page.thread.lastPoster.isBlank()) page.thread.lastPoster else tr(page.thread.lastPoster)
            ),
            posts = page.posts.map { post ->
                post.copy(
                    author = post.author.copy(name = tr(post.author.name)),
                    createdAt = if (post.createdAt.isBlank()) post.createdAt else tr(post.createdAt),
                    editedAt = post.editedAt?.let(::tr),
                    blocks = post.blocks.map(::translateBlock),
                    signatureBlocks = post.signatureBlocks.map(::translateBlock),
                    attachments = post.attachments.map { att ->
                        if (att.filename.isBlank()) att else att.copy(filename = tr(att.filename))
                    },
                    poll = post.poll?.let { poll ->
                        poll.copy(
                            typeText = tr(poll.typeText),
                            remainingText = poll.remainingText?.let(::tr),
                            statusText = poll.statusText?.let(::tr),
                            options = poll.options.map { it.copy(text = tr(it.text)) }
                        )
                    },
                    ratingSummary = post.ratingSummary?.let { summary ->
                        summary.copy(
                            participantText = if (summary.participantText.isBlank()) summary.participantText else tr(summary.participantText),
                            scoreText = if (summary.scoreText.isBlank()) summary.scoreText else tr(summary.scoreText),
                            ratings = summary.ratings.map { rating ->
                                rating.copy(
                                    userName = if (rating.userName.isBlank()) rating.userName else tr(rating.userName),
                                    reason = if (rating.reason.isBlank()) rating.reason else tr(rating.reason),
                                    createdAt = rating.createdAt?.let(::tr)
                                )
                            }
                        )
                    },
                    comments = post.comments.map { comment ->
                        comment.copy(
                            authorName = tr(comment.authorName),
                            createdAt = if (comment.createdAt.isBlank()) comment.createdAt else tr(comment.createdAt),
                            message = if (comment.message.isBlank()) comment.message else tr(comment.message)
                        )
                    }
                )
            }
        )
    }

    private fun parseThreadDetailRaw(
        value: JSONObject,
        fallbackForumName: String? = null,
        textTransform: (String?) -> String
    ): ForumThreadDetail {
        val id = value.stringValue("tid") ?: throw IllegalStateException("主题数据缺少 ID")
        val authorId = value.stringValue("authorid")?.takeUnless { it == "0" }
        return ForumThreadDetail(
            id = id,
            forumId = value.stringValue("fid").orEmpty(),
            forumName = textTransform(
                value.getString("forumname")
                    ?: value.getString("fname")
                    ?: fallbackForumName
            ),
            lastPoster = textTransform(
                value.getString("lastposter")
                    ?: value.getString("lastpostername")
            ),
            subject = textTransform(value.getString("subject")),
            author = ForumPostAuthor(
                id = authorId,
                name = textTransform(value.getString("author")),
                avatarUrl = avatarUrl(authorId)
            ),
            replyCount = value.intValue("replies"),
            viewCount = value.intValue("views"),
            isClosed = value.intValue("closed") != 0
        )
    }

    private fun postPage(
        thread: ForumThreadDetail,
        postArray: JSONArray,
        requestedPage: Int,
        totalPages: Int,
        textTransform: (String?) -> String
    ): ForumPostPage {
        val posts = postArray.objects().map { parsePost(it, thread.id, textTransform) }
        return translatePostPage(
            ForumPostPage(
                thread = thread,
                posts = posts,
                page = requestedPage.coerceAtLeast(1),
                totalPages = totalPages,
                hasMore = requestedPage < totalPages
            )
        )
    }

    private fun parsePost(
        value: JSONObject,
        threadId: String,
        textTransform: (String?) -> String
    ): ForumPost {
        val id = value.stringValue("pid") ?: throw IllegalStateException("楼层数据缺少 ID")
        val authorId = value.stringValue("authorid")?.takeUnless { it == "0" }
        val anonymous = value.intValue("anonymous") != 0
        val position = value.intValue("position", value.intValue("number")).coerceAtLeast(1)
        val rawMessage = value.getString("message")
        val message = Jsoup.parseBodyFragment(rawMessage.orEmpty(), FORUM_ORIGIN).body()
        val (bodyBlocks, embeddedSignature) = parsePostSections(message, message, textTransform)
        val separateSignature = value.stringValue("signature")?.takeUnless { it in setOf("0", "false", "null") }
        return ForumPost(
            id = id,
            threadId = value.stringValue("tid") ?: threadId,
            author = ForumPostAuthor(
                id = authorId.takeUnless { anonymous },
                name = textTransform(value.getString("author")).ifBlank { "匿名" },
                avatarUrl = avatarUrl(authorId).takeUnless { anonymous },
                isAnonymous = anonymous
            ),
            createdAt = textTransform(value.getString("dateline")),
            editedAt = parsePostEditedAt(rawMessage),
            floor = value.intValue("number", position).coerceAtLeast(position),
            isOriginalPost = value.intValue("first") != 0 || position == 1,
            blocks = bodyBlocks,
            signatureBlocks = embeddedSignature.ifEmpty { parsePostBlocks(separateSignature, textTransform) },
            attachments = parseAttachments(value["attachments"] ?: value["attachlist"], textTransform)
        )
    }

    private fun parsePostEditedAt(rawHtml: String?): String? {
        if (rawHtml.isNullOrBlank()) return null
        val statusText = Jsoup.parseBodyFragment(rawHtml, FORUM_ORIGIN)
            .select(".pstatus")
            .text()
        return postEditTimeRegex.find(statusText)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(Regex(" +"), " ")
    }

    private fun parseForumPostRatingSummary(
        rateLog: Element,
        textTransform: (String?) -> String = ::normalizedText
    ): ForumPostRatingSummary? {
        val allAnchors = rateLog.select("a[href*='action=viewratings'][href*='pid=']")
        val participantText = textTransform(allAnchors.firstOrNull()?.text())
        val viewAllAnchor = allAnchors.lastOrNull()
        var scoreText = rateLog.select(".ratl th")
            .getOrNull(1)
            ?.let { textTransform(it.text()) }
            .orEmpty()
        val ratings = mutableListOf<ForumPostRating>()
        val viewAllText = textTransform(viewAllAnchor?.text())
        val mobileRows = rateLog.select("li.flex-box.mli.p0")

        if (mobileRows.isNotEmpty()) {
            mobileRows.forEach { row ->
                val rowText = textTransform(row.text())
                val cells = row.select("div")
                if (rowText.contains("参与人数") && rowText.contains("积分")) {
                    if (cells.size > 1) scoreText = textTransform(cells[1].text())
                    return@forEach
                }
                if (viewAllText.isNotBlank() && rowText == viewAllText) return@forEach
                parseForumPostRatingRow(row, "div", textTransform)?.let(ratings::add)
            }
        } else {
            rateLog.select(".ratl_l tr[id^=rate_]").forEach { row ->
                parseForumPostRatingRow(row, "td", textTransform)?.let(ratings::add)
            }
        }

        if (participantText.isBlank() && scoreText.isBlank() && ratings.isEmpty()) return null
        return ForumPostRatingSummary(
            participantText = participantText,
            scoreText = scoreText,
            ratings = ratings,
            viewAllUrl = viewAllAnchor?.attr("href")
                ?.let { absoluteUrl(it) }
        )
    }

    private fun parseForumPostRatingRow(
        row: Element,
        cellSelector: String,
        textTransform: (String?) -> String = ::normalizedText
    ): ForumPostRating? {
        // 桌面版行内第一个 <a> 可能是头像链接（内部只有 <img>，没有文本），
        // 取第一个带文本的链接作为用户名。
        val userAnchor = row.select("a[href]")
            .firstOrNull { textTransform(it.text()).isNotBlank() }
            ?: return null
        val userName = textTransform(userAnchor.text())
        if (userName.isBlank()) return null
        val cells = row.select(cellSelector)
        val userCellIndex = cells.indexOfFirst { it.selectFirst("a[href]") != null }
            .takeIf { it >= 0 }
            ?: -1
        val scoreIndex = if (userCellIndex >= 0) userCellIndex + 1 else 0
        return ForumPostRating(
            userName = userName,
            score = cells.getOrNull(scoreIndex)?.let { textTransform(it.text()) }.orEmpty(),
            reason = cells.getOrNull(scoreIndex + 1)?.let { textTransform(it.text()) }.orEmpty(),
            createdAt = cells.getOrNull(scoreIndex + 2)
                ?.let { textTransform(it.text()) }
                ?.takeIf(String::isNotBlank),
            authorUid = userAnchor.attr("href").let(::extractUidFromSpaceUrl)
        )
    }

    private fun avatarUrl(userId: String?): String? =
        userId?.let { "$FORUM_ORIGIN/uc_server/avatar.php?uid=$it&size=small" }

    private fun extractThreadId(url: String): String? =
        Regex("(?:[?&]tid=|thread-)(\\d+)", RegexOption.IGNORE_CASE)
            .find(url)
            ?.groupValues
            ?.getOrNull(1)

    private fun parseAttachments(
        raw: Any?,
        textTransform: (String?) -> String = ::normalizedText
    ): List<ForumPostAttachment> =
        jsonObjects(raw).map { parseAttachment(it, textTransform) }

    private fun jsonObjects(raw: Any?): List<JSONObject> = when (raw) {
        is JSONArray -> raw.objects()
        is JSONObject -> raw.values.mapNotNull { it as? JSONObject }
        else -> emptyList()
    }

    private fun parseAttachment(
        value: JSONObject,
        textTransform: (String?) -> String = ::normalizedText
    ): ForumPostAttachment {
        val id = value.stringValue("aid") ?: throw IllegalStateException("附件数据缺少 ID")
        val attachment = value.getString("attachment").orEmpty().trim()
        val baseUrl = value.getString("url").orEmpty().trim()
        val path = when {
            attachment.startsWith("http") || attachment.startsWith("//") -> attachment
            baseUrl.isNotBlank() && attachment.isNotBlank() ->
                baseUrl.trimEnd('/') + "/" + attachment.trimStart('/')
            baseUrl.isNotBlank() -> baseUrl
            attachment.isNotBlank() -> "/data/attachment/forum/" + attachment.trimStart('/')
            else -> "/forum.php?mod=attachment&aid=$id"
        }
        val url = absoluteUrl(path) ?: throw IllegalStateException("附件地址无效")
        val filename = textTransform(value.getString("filename"))
            .ifBlank { attachment.substringAfterLast('/').ifBlank { "附件 $id" } }
        val extension = url.substringBefore('?').substringAfterLast('.', "").lowercase()
        val isImage = value.intValue("isimage") != 0 ||
            extension in setOf("avif", "bmp", "gif", "jpeg", "jpg", "png", "webp")
        return ForumPostAttachment(id, filename, url, isImage)
    }

    private const val postSignatureSelector = ".sign, .signature, [id^=signature_]"

    internal fun parsePostSections(
        message: Element,
        container: Element = message,
        textTransform: (String?) -> String = ::normalizedText
    ): Pair<List<ForumPostBlock>, List<ForumPostBlock>> {
        val candidates = container.select(postSignatureSelector)
            .filter { node -> node.parent()?.closest(postSignatureSelector) == null }
            .filterNot { node -> node.closest(".quote, blockquote, [hidden], [style*=display:none], [style*=display: none]") != null }
        if (candidates.isEmpty()) return parsePostBlocks(message, textTransform) to emptyList()

        val main = message.clone()
        main.select(postSignatureSelector)
            .filter { it.closest(".quote, blockquote") == null }
            .forEach { it.remove() }
        val signature = candidates.flatMap { parsePostBlocks(it, textTransform) }
        return parsePostBlocks(main, textTransform) to signature
    }

    private fun parsePostBlocks(
        rawHtml: String?,
        textTransform: (String?) -> String = ::normalizedText
    ): List<ForumPostBlock> {
        if (rawHtml.isNullOrBlank()) return emptyList()
        val document = Jsoup.parseBodyFragment(rawHtml, FORUM_ORIGIN)
        return parsePostBlocks(document.body(), textTransform)
    }

    internal fun parsePostBlocks(
        root: Element,
        textTransform: (String?) -> String = ::normalizedText
    ): List<ForumPostBlock> {
        val working = root.clone()
        working.select("script,style,.jammer,.pstatus,[style*=display:none],[style*=display: none]").remove()
        val blocks = mutableListOf<ForumPostBlock>()
        val textParts = mutableListOf<ForumPostTextPart>()

        fun appendPart(part: ForumPostTextPart) {
            if (part.text.isEmpty()) return
            val last = textParts.lastOrNull()
            if (last != null && part.smileyUrl == null && last.smileyUrl == null &&
                last.url == part.url && last.bold == part.bold &&
                last.italic == part.italic && last.strike == part.strike &&
                last.color == part.color
            ) {
                textParts[textParts.lastIndex] = last.copy(text = last.text + part.text)
            } else {
                textParts += part
            }
        }

        fun appendText(value: String, style: ForumPostTextPart) {
            // Ignore HTML source whitespace at the start of a rendered line.
            // In particular, indentation between <br> and a list is not another line.
            val lineText = if (textParts.lastOrNull()?.text?.endsWith('\n') == true) {
                value.trimStart { it in " \t\r\n\u000C" }
            } else value
            val normalized = lineText
                .replace(160.toChar(), ' ')
                .replace(Regex("[\\r\\n\\t]+"), " ")
                .replace(Regex(" {2,}"), " ")
            if (normalized.isEmpty()) return
            appendPart(style.copy(text = normalized))
        }

        fun newline(style: ForumPostTextPart = ForumPostTextPart("")) {
            val current = textParts.lastOrNull() ?: return
            if (!current.text.endsWith("\n")) {
                if (current.smileyUrl == null && current.url == null) {
                    textParts[textParts.lastIndex] = current.copy(text = current.text + "\n")
                } else {
                    textParts += style.copy(text = "\n", url = null, smileyUrl = null)
                }
            }
        }

        fun flushText() {
            if (textParts.isEmpty()) return
            val mutable = textParts.toMutableList()
            while (mutable.isNotEmpty() && mutable.first().smileyUrl == null && mutable.first().text.isBlank()) {
                mutable.removeAt(0)
            }
            while (mutable.isNotEmpty() && mutable.last().smileyUrl == null && mutable.last().text.isBlank()) {
                mutable.removeAt(mutable.lastIndex)
            }
            if (mutable.isEmpty()) {
                textParts.clear()
                return
            }
            if (mutable.first().smileyUrl == null) {
                mutable[0] = mutable.first().copy(text = mutable.first().text.trimStart())
            }
            if (mutable.last().smileyUrl == null) {
                mutable[mutable.lastIndex] = mutable.last().copy(text = mutable.last().text.trimEnd())
            }
            val cleaned = mutable.filter { it.text.isNotEmpty() || it.smileyUrl != null }
                .map {
                    if (it.smileyUrl == null) it.copy(text = it.text.replace(Regex("\n{3,}"), "\n\n"))
                    else it
                }
            if (cleaned.isNotEmpty()) blocks += ForumPostBlock.Text(cleaned)
            textParts.clear()
        }

        fun standalone(block: ForumPostBlock?) {
            flushText()
            if (block != null) blocks += block
        }

        fun walk(node: Node, style: ForumPostTextPart) {
            when (node) {
                is TextNode -> appendText(node.wholeText, style)
                is Element -> {
                    val tag = node.normalName()
                    val styleAttr = node.attr("style").replace(" ", "").lowercase()
                    if (tag in setOf("script", "style", "input", "button", "select") ||
                        node.hasClass("jammer") || node.hasClass("pstatus") ||
                        styleAttr.contains("display:none")
                    ) {
                        return
                    }
                    when {
                        node.hasClass("quote") || tag == "blockquote" -> {
                            val quoteText = extractLines(node)
                            standalone(ForumPostBlock.Quote(quoteText).takeIf { it.text.isNotBlank() })
                        }
                        node.hasClass("showcollapse_box") -> {
                            val title = textTransform(node.selectFirst(".showcollapse_title")?.text())
                                .ifBlank { "展开内容" }
                            val contentNode = node.selectFirst(".showcollapse_content")?.clone()
                                ?.apply { select(".showcollapse_gather").remove() }
                            val inner = contentNode?.let { parsePostBlocks(it, textTransform) }.orEmpty()
                            standalone(ForumPostBlock.Collapse(title, inner))
                        }
                        node.hasClass("blockcode") -> {
                            val codeText = node.select("li")
                                .joinToString("\n") { it.wholeText().trimEnd() }
                                .ifBlank { node.selectFirst("div")?.wholeText()?.trimEnd().orEmpty() }
                                .ifBlank { node.wholeText().trim() }
                            standalone(ForumPostBlock.Code(codeText).takeIf { it.text.isNotBlank() })
                        }
                        node.hasClass("locked") -> {
                            val lockedText = textTransform(node.text())
                            if (lockedText.isNotBlank()) {
                                val block = if (node.selectFirst("a[href*='action=reply']") != null ||
                                    lockedText.contains("回复") && lockedText.contains("查看")
                                ) {
                                    ForumPostBlock.Locked(lockedText)
                                } else {
                                    ForumPostBlock.Notice(lockedText)
                                }
                                standalone(block)
                            }
                        }
                        tag in setOf("iframe", "video", "audio", "embed") -> {
                            val mediaUrl = node.absUrl("src").ifBlank {
                                node.selectFirst("source")?.absUrl("src").orEmpty()
                            }.ifBlank {
                                absoluteUrl(node.attr("src")).orEmpty()
                            }
                            if (mediaUrl.startsWith("http", ignoreCase = true)) {
                                standalone(ForumPostBlock.Media(mediaUrl))
                            }
                        }
                        tag == "br" -> {
                            val current = textParts.lastOrNull()
                            if (current != null && current.smileyUrl == null && current.url == null) {
                                textParts[textParts.lastIndex] = current.copy(text = current.text + "\n")
                            } else if (textParts.isNotEmpty()) {
                                textParts += ForumPostTextPart("\n")
                            }
                        }
                        tag == "img" -> {
                            extractImageUrl(node)?.let { url ->
                                if ("/smiley/" in url) {
                                    appendPart(style.copy(text = "\uFFFC", smileyUrl = url))
                                } else {
                                    standalone(ForumPostBlock.Image(url, node.attr("alt").trim()))
                                }
                            }
                        }
                        tag == "a" -> {
                            val href = node.absUrl("href").ifBlank { absoluteUrl(node.attr("href")).orEmpty() }
                            val validLink = href.takeIf {
                                it.isNotBlank() &&
                                    !it.startsWith("javascript:", ignoreCase = true) &&
                                    "data/attachment" !in it
                            }
                            val next = if (validLink != null) style.copy(url = validLink) else style
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag in setOf("b", "strong") -> {
                            val next = style.copy(bold = true)
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag in setOf("i", "em") -> {
                            val next = style.copy(italic = true)
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag in setOf("s", "strike", "del") -> {
                            val next = style.copy(strike = true)
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag == "font" && node.hasAttr("color") -> {
                            val parsedColor = parseHtmlColor(node.attr("color")) ?: style.color
                            val next = style.copy(color = parsedColor)
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag == "span" && node.hasAttr("style") -> {
                            val inlineColor = Regex("""(?:^|;)\s*color\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
                                .find(node.attr("style"))
                                ?.groupValues?.getOrNull(1)
                                ?.let(::parseHtmlColor)
                            val next = if (inlineColor != null) style.copy(color = inlineColor) else style
                            node.childNodes().forEach { walk(it, next) }
                        }
                        tag == "td" -> {
                            node.childNodes().forEach { walk(it, style) }
                            appendText("  ", style)
                        }
                        else -> {
                            val isBlock = tag in setOf(
                                "div", "h1", "h2", "h3", "h4",
                                "h5", "h6", "li", "ol", "p", "pre", "table", "tr", "ul"
                            )
                            if (isBlock) newline(style)
                            node.childNodes().forEach { walk(it, style) }
                            if (isBlock) newline(style)
                        }
                    }
                }
                else -> node.childNodes().forEach { walk(it, style) }
            }
        }

        working.childNodes().forEach { walk(it, ForumPostTextPart("")) }
        flushText()
        return blocks
    }

    private fun extractLines(node: Element): String {
        val copy = node.clone()
        copy.select("br").forEach { it.replaceWith(TextNode("\u0001")) }
        return copy.text().split('\u0001')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun extractImageUrl(image: Element): String? {
        val url = listOf("zoomfile", "file", "data-src", "src")
            .firstNotNullOfOrNull { attr ->
                val raw = image.attr(attr).trim()
                if (raw.isBlank() || raw.startsWith("data:") || raw.startsWith("blob:")) return@firstNotNullOfOrNull null
                val resolved = image.absUrl(attr).ifBlank { absoluteUrl(raw).orEmpty() }
                resolved.takeIf { it.startsWith("http", ignoreCase = true) && "/none.gif" !in it }
            }
            ?.takeIf { "static/image/common/" !in it && "static/image/filetype/" !in it }
            ?: return null
        return url.replaceFirst(Regex("^http://(?=[^/]*yamibo\\.com)", RegexOption.IGNORE_CASE), "https://")
    }

    private val namedHtmlColors = mapOf(
        "red" to 0xFF0000, "green" to 0x008000, "blue" to 0x0000FF, "purple" to 0x800080,
        "orange" to 0xFFA500, "gray" to 0x808080, "grey" to 0x808080, "pink" to 0xFFC0CB,
        "magenta" to 0xFF00FF, "deeppink" to 0xFF1493, "hotpink" to 0xFF69B4,
        "darkorange" to 0xFF8C00, "royalblue" to 0x4169E1, "teal" to 0x008080,
        "navy" to 0x000080, "sienna" to 0xA0522D, "dimgray" to 0x696969, "lime" to 0x00FF00,
        "black" to 0x000000, "white" to 0xFFFFFF
    )

    private fun parseHtmlColor(value: String): Int? {
        val text = value.trim().lowercase()
        namedHtmlColors[text]?.let { return it }
        val hex = text.removePrefix("#")
        if (hex.length == 6) return hex.toIntOrNull(16)
        if (hex.length == 3) {
            val expanded = buildString { hex.forEach { append(it).append(it) } }
            return expanded.toIntOrNull(16)
        }
        val rgb = Regex("""rgb\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)\s*\)""").find(text)
        if (rgb != null) {
            val r = rgb.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val g = rgb.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
            val b = rgb.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
            return (r shl 16) or (g shl 8) or b
        }
        return null
    }
    private fun cleanText(value: String?): String = LanguageModeUtil.displayText(normalizedText(value))

    private fun normalizedText(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val trimmed = value.trim()
        // 绝大部分 JSON / 属性字段不含 HTML 标签或实体，跳过 Jsoup 碎片解析可省下数百次 DOM 构造。
        if ('<' !in trimmed && '&' !in trimmed) {
            return trimmed.replace(Regex("\\s+"), " ")
        }
        val decodedText = Jsoup.parseBodyFragment(trimmed).text().trim()
        return encodedHtmlTag.replace(decodedText) { match ->
            when (match.groupValues[1].lowercase()) {
                in inlineFormattingTags -> ""
                in blockFormattingTags -> " "
                else -> match.value
            }
        }.replace(Regex("\\s+"), " ").trim()
    }

    private fun absoluteUrl(value: String?): String? {
        val url = value?.trim()?.takeIf(String::isNotBlank) ?: return null
        return when {
            url.startsWith("https://") || url.startsWith("http://") -> url
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "$FORUM_ORIGIN$url"
            else -> "$FORUM_ORIGIN/$url"
        }
    }

    private fun JSONArray.objects(): List<JSONObject> =
        (0 until size).mapNotNull(::getJSONObject)

    private fun JSONObject.stringValue(key: String): String? =
        get(key)?.toString()?.trim()?.takeIf(String::isNotBlank)

    private fun JSONObject.intValue(key: String, fallback: Int = 0): Int =
        get(key)?.toString()?.toIntOrNull() ?: fallback

    /**
     * 解析评分表单弹窗（GET ...action=rate）。返回的 HTML 包含评分下拉、理由下拉与表单 hash。
     * CDATA 与 HTML、手机版（mobile=2 的 select#rate1 / select#reason / 通用 select）与电脑版（ul#scoreoption1 / #reasonselect / 区间提示）都兼容。
     */
    fun parseRatePopout(rawHtml: String): ForumRatePopout? {
        val body = if (rawHtml.contains("<![CDATA[")) {
            rawHtml.substringAfter("<![CDATA[").substringBeforeLast("]]>")
        } else rawHtml
        val document = Jsoup.parse(body, "$FORUM_ORIGIN/")

        fun parseScoreOption(rawText: String, rawValue: String = rawText): ForumRateOption? {
            val normalizedValue = rawValue.replace(Regex("\\s+"), "").trim()
            val score = normalizedValue.toIntOrNull() ?: return null
            if (score == 0) return null
            val label = if (score > 0) "+$score" else "$score"
            return ForumRateOption(score = score, label = label)
        }

        val mobileScores = document.select("select#rate1 option").mapNotNull { option ->
            val rawValue = option.attr("value").ifEmpty { option.text() }
            parseScoreOption(option.text(), rawValue)
        }
        val genericSelectOptions = if (mobileScores.isEmpty()) {
            document.select("select option").mapNotNull { option ->
                if (option.hasAttr("value") && option.attr("value").isBlank()) return@mapNotNull null
                option.attr("value").ifEmpty { option.text() }.trim().takeIf(String::isNotBlank)
            }
        } else emptyList()
        val integerRegex = Regex("^[+-]?\\d+$")
        val (genericScoreStrings, genericReasonStrings) = genericSelectOptions.partition {
            integerRegex.matches(it.replace(Regex("\\s+"), ""))
        }
        val genericScores = genericScoreStrings.mapNotNull { parseScoreOption(it) }

        val desktopScoreNodes = if (mobileScores.isEmpty() && genericScores.isEmpty()) {
            document.select("ul#scoreoption1 li").ifEmpty {
                document.select("ul[id^=scoreoption]").firstOrNull { it.select("li").isNotEmpty() }
                    ?.select("li")
                    .orEmpty()
            }
        } else emptyList()
        val desktopScores = desktopScoreNodes.mapNotNull { li ->
            parseScoreOption(li.text())
        }
        val rangeScores = if (mobileScores.isEmpty() && genericScores.isEmpty() && desktopScores.isEmpty()) {
            val scoreInput = document.selectFirst("input[name=score1], input#score1")
            val rangeText = scoreInput?.closest("tr")?.text() ?: scoreInput?.parent()?.parent()?.text().orEmpty()
            val match = Regex("(-?\\d+)\\s*~\\s*(-?\\d+)").find(rangeText)
            val min = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            val max = match?.groupValues?.getOrNull(2)?.toIntOrNull()
            if (min != null && max != null && min <= max) {
                (min.coerceAtLeast(-20)..max.coerceAtMost(20))
                    .filter { it != 0 }
                    .map { ForumRateOption(score = it, label = if (it > 0) "+$it" else "$it") }
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
        val availableScores = (mobileScores.ifEmpty { genericScores }.ifEmpty { desktopScores }.ifEmpty { rangeScores })
            .distinctBy(ForumRateOption::score)

        val desktopReasons = document.select("#reasonselect li").map { cleanText(it.text()) }
        val mobileReasons = document.select("select#reason option").mapNotNull { option ->
            if (option.hasAttr("value") && option.attr("value").isBlank()) return@mapNotNull null
            cleanText(option.attr("value").ifEmpty { option.text() }).takeIf(String::isNotBlank)
        }
        val defaultReasons = (desktopReasons + mobileReasons + genericReasonStrings.map(::cleanText))
            .filter(String::isNotBlank)
            .distinct()

        val formHash = document.selectFirst("input[name=formhash]")
            ?.attr("value")
            ?.trim()
            ?.takeIf(String::isNotBlank)

        val errorMessage = if (availableScores.isEmpty()) {
            document.selectFirst("#messagetext p, #messagetext, .alert_error, .showmessage")
                ?.clone()
                ?.apply { select("script").remove() }
                ?.let { cleanText(it.text()) }
                ?.takeIf(String::isNotBlank)
        } else {
            null
        }

        if (availableScores.isEmpty() && defaultReasons.isEmpty() && formHash == null && errorMessage == null) {
            return null
        }
        return ForumRatePopout(
            availableScores = availableScores,
            defaultReasons = defaultReasons,
            formHash = formHash,
            errorMessage = errorMessage
        )
    }

    /** 点评错误页也可能要求刷新，优先处理论坛拒绝、登录失效和验证提示。 */
    internal fun requireCommentSuccess(response: String) {
        val html = DiscuzFormClient.unwrapCdata(response)
        check(!looksLikeChallengePage(html)) { "论坛要求验证，请先核对点评结果" }
        check(!SpaceMobileParser.isLoginRequired(html)) { "登录已过期，请重新登录" }
        DiscuzFormClient.checkActionError(html)
        val doc = Jsoup.parse(html)
        val notice = doc.selectFirst("#messagetext, .alert_error, .showmessage, .jump_c, .nfl .f_c")
        val feedback = (notice ?: doc.body()).text().trim()
        val confirmed = "点评发表成功" in feedback || "點評發表成功" in feedback
        check("errorhandle" !in html && "parent.show_error(" !in html &&
            doc.selectFirst(".alert_error") == null && (notice == null || confirmed)) {
            feedback.take(120).ifBlank { "点评失败，请稍后重试" }
        }
        val callback = Regex("""succeedhandle_\w*\s*\(""").containsMatchIn(html)
        val reload = "reload=\"1\"" in response && feedback.isBlank()
        check(confirmed || callback || reload) {
            "论坛未确认点评结果，请先刷新帖子核对"
        }
    }

    /**
     * 解析 Discuz 操作反馈（POST 接口返回的 CDATA/XML）。成功时通常包含
     * `succeedhandle` 或 `reload="1"`，并把 `#messagetext p` 中的中文提示提取出来。
     */
    fun parsePostActionResponse(body: String): String? {
        val html = if (body.contains("<![CDATA[")) {
            body.substringAfter("<![CDATA[").substringBeforeLast("]]>")
        } else body
        val doc = Jsoup.parse(html, "$FORUM_ORIGIN/")
        val message = doc.selectFirst("#messagetext p")
            ?.let { element ->
                element.select("script").remove()
                element.text().trim()
            }
            ?: doc.selectFirst("#messagetext")
                ?.let { element ->
                    element.select("script").remove()
                    cleanText(element.text())
                }
        if (!message.isNullOrBlank()) return message
        return when {
            body.contains("succeedhandle") -> "操作成功"
            body.contains("errorhandle") -> "操作失败"
            body.contains("reload=\"1\"") -> "操作成功"
            else -> null
        }
    }

    /**
     * 解析移动 API `module=sendreply` 的 JSON 返回。
     * 区分「直接发布成功」「需要审核」「失败」三种结果。
     */
    fun parseSendReplyResponse(rawJson: String): ForumReplyResult {
        val root = runCatching { JSON.parseObject(rawJson) }
            .getOrElse { throw IllegalStateException("回复返回内容异常，请稍后重试", it) }
        val message = root.getJSONObject("Message")
        val messageVal = message?.getString("messageval").orEmpty()
        val messageStr = cleanText(message?.getString("messagestr"))
        val pid = root.getJSONObject("Variables")?.getString("pid")
        return when {
            messageVal == "post_reply_succeed" -> ForumReplyResult.Posted
            messageVal == "post_reply_mod_succeed" ->
                ForumReplyResult.PendingModeration(messageStr.ifBlank { "回复已提交，等待审核" })
            pid != null && pid != "0" && messageVal.isBlank() -> ForumReplyResult.Posted
            else -> ForumReplyResult.Failed(messageStr.takeIf { it.isNotBlank() } ?: "回复失败，请稍后重试")
        }
    }

    /**
     * 为引用回复构造 Discuz 标准引用 BBCode。移动 API `sendreply` 不支持
     * `repquote` 参数，引用楼层时需把引用块拼进正文提交。
     */
    fun buildReplyMessageWithQuote(quotePost: ForumPost, message: String): String {
        fun extractBlockText(blocks: List<ForumPostBlock>): List<String> = blocks.flatMap { block ->
            when (block) {
                is ForumPostBlock.Text -> listOf(
                    block.parts.filter { it.smileyUrl == null }.joinToString("") { it.text }
                )
                is ForumPostBlock.Quote -> listOf(block.text)
                is ForumPostBlock.Collapse -> extractBlockText(block.blocks)
                else -> emptyList()
            }
        }
        val quotedText = extractBlockText(quotePost.blocks)
            .filter(String::isNotBlank)
            .joinToString("\n")
            .trim()
        val truncated = if (quotedText.length > QUOTE_MAX_LENGTH) {
            quotedText.take(QUOTE_MAX_LENGTH) + "…"
        } else {
            quotedText
        }
        val header = "[quote][size=2][color=#999999]" +
            "[url=forum.php?mod=redirect&goto=findpost&pid=${quotePost.id}]" +
            "${quotePost.author.name} 发表于 ${quotePost.createdAt}[/url]" +
            "[/color][/size]\n"
        return buildString {
            append(header)
            append(truncated)
            append("\n[/quote]\n")
            append(message)
        }
    }

    private const val QUOTE_MAX_LENGTH = 300

    /**
     * 解析帖子下方的点评列表。HTML 中点评在 `#comment_<postId>` 容器下，
     * 同时兼容移动版 `commentdetail_` 与桌面版 `.pstl` 两种结构。
     */
    fun parseComments(rawHtml: String, postId: String): List<ForumComment> {
        return parseComments(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"), postId)
    }

    internal fun parseComments(document: org.jsoup.nodes.Document, postId: String): List<ForumComment> {
        val container = document.getElementById("comment_$postId") ?: return emptyList()
        return parseCommentContainer(container, postId)
    }

    /**
     * 解析整页 HTML 中全部楼层的点评，返回 postId -> 点评列表。
     */
    fun parseForumPostComments(rawHtml: String): Map<String, List<ForumComment>> =
        parseForumPostComments(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"))

    private fun parseForumPostComments(
        document: org.jsoup.nodes.Document,
        textTransform: (String?) -> String = ::normalizedText
    ): Map<String, List<ForumComment>> {
        return document.select("[id^=comment_]")
            .filter { element ->
                val suffix = element.id().removePrefix("comment_")
                suffix.isNotBlank() && suffix.all(Char::isDigit)
            }
            .mapNotNull { container ->
                val postId = container.id().removePrefix("comment_")
                val comments = parseCommentContainer(container, postId, textTransform)
                if (comments.isEmpty()) null else postId to comments
            }
            .toMap()
    }

    private fun extractPostEditedAt(
        messageEl: Element,
        textTransform: (String?) -> String = ::normalizedText
    ): String? {
        val statusText = textTransform(messageEl.selectFirst("i.pstatus")?.text())
        if (statusText.isNotBlank()) {
            return postEditTimeRegex.find(statusText)
                ?.groupValues
                ?.getOrNull(1)
                ?.replace(Regex(" +"), " ")
        }
        val fullText = messageEl.text()
        if (!fullText.contains("本帖最后由") && !fullText.contains("本帖最後由")) return null
        return Regex("""本帖最[后後]由.+?于\s*([0-9]{4}-[0-9]{1,2}-[0-9]{1,2}\s+[0-9]{1,2}:[0-9]{2})""")
            .find(textTransform(fullText))
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(Regex(" +"), " ")
    }

    private fun isImageTooltipAttachmentLink(
        link: Element,
        textTransform: (String?) -> String = ::normalizedText
    ): Boolean {
        if (link.closest(".aimg_tip, .tip_4, [id$=_menu], .savephotop") != null) return true
        val ignoreOp = link.closest("ignore_js_op") ?: return false
        return ignoreOp.selectFirst("img") != null && isImageTooltipActionLabel(textTransform(link.text()))
    }

    private fun isImageTooltipActionLabel(label: String): Boolean {
        val normalized = label.trim()
        return normalized in IMAGE_TOOLTIP_ACTION_LABELS
    }

    private val IMAGE_ATTACHMENT_EXTS = setOf("avif", "bmp", "gif", "jpeg", "jpg", "png", "webp")
    private val IMAGE_TOOLTIP_ACTION_LABELS = setOf("下载附件", "下載附件", "保存到相册", "保存到相冊")

    private fun extractDesktopPostCreatedAt(container: Element): String {
        val dateEl = container.selectFirst(".authi em[id^=authorposton]")
            ?: container.selectFirst("em[id^=authorposton]")
            ?: container.selectFirst(".authi .mtime")
            ?: container.select(".authi em").firstOrNull {
                !it.hasClass("authicn") &&
                    !it.id().startsWith("authicon") &&
                    normalizedText(it.text()).isNotBlank()
            }
            ?: container.selectFirst(".postdate")
            ?: return ""
        val rawDate = normalizedText(dateEl.text())
            .removePrefix("发表于")
            .removePrefix("發表於")
            .trim()
        postEditTimeRegex.find(rawDate)?.groupValues?.getOrNull(1)?.let { return it }
        if (rawDate.isNotBlank()) return rawDate
        val titleDate = dateEl.attr("title").ifBlank {
            dateEl.selectFirst("[title]")?.attr("title").orEmpty()
        }
        return postEditTimeRegex.find(titleDate)?.groupValues?.getOrNull(1).orEmpty()
    }

    /** 从网页主题页补充各楼层的最后编辑时间，兼容桌面/手机版 postmessage 容器。 */
    fun parseForumPostEditedTimes(rawHtml: String): Map<String, String> {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        return document.select("[id^=postmessage_]").mapNotNull { message ->
            val postId = message.id().removePrefix("postmessage_")
                .takeIf { it.isNotBlank() && it.all(Char::isDigit) }
                ?: return@mapNotNull null
            val status = message.selectFirst(".pstatus")?.text().orEmpty()
            val editedAt = postEditTimeRegex.find(cleanText(status))
                ?.groupValues
                ?.getOrNull(1)
                ?.replace(Regex(" +"), " ")
                ?: return@mapNotNull null
            postId to editedAt
        }.toMap()
    }

    private fun parseCommentContainer(
        container: Element,
        postId: String,
        textTransform: (String?) -> String = ::cleanText
    ): List<ForumComment> {
        fun parseMessage(content: Element): SpaceDesktopParser.ParsedForumText {
            if (content.selectFirst("img") == null) {
                return SpaceDesktopParser.ParsedForumText(textTransform(content.text()), emptyList())
            }
            return SpaceDesktopParser.parseSmileyText(content)
        }

        val mobileComments = container.select("[id^=commentdetail_]").mapNotNull { element ->
            val authorAnchor = element.selectFirst(".authi .z a")
            val authorName = textTransform(authorAnchor?.text())
            val message = parseMessage(element.selectFirst(".mtxt") ?: return@mapNotNull null)
            if (authorName.isBlank() || message.text.isBlank()) return@mapNotNull null
            val authorUid = authorAnchor?.attr("href")?.let(::extractUidFromSpaceUrl)
            val avatar = element.selectFirst(".avatar img, .user_avatar")
                ?.let { img -> img.absUrl("src").ifBlank { img.attr("src") } }
                ?.takeIf(String::isNotBlank)
            val createdAt = textTransform(element.selectFirst(".mtime")?.text())
            ForumComment(
                id = element.id().removePrefix("commentdetail_"),
                authorName = authorName,
                authorUid = authorUid,
                authorAvatarUrl = avatar,
                createdAt = createdAt,
                message = message.text,
                messageImages = message.images
            )
        }
        if (mobileComments.isNotEmpty()) return mobileComments
        // 桌面版结构：.pstl > .psta（头像 + 作者）与 .psti（正文 + 发表时间）
        return container.select(".pstl").mapIndexedNotNull { index, element ->
            val authorAnchor = element.selectFirst(".psta a.xw1")
                ?: element.selectFirst(".psta a[href*=space-uid]")
                ?: element.selectFirst(".psta a[href*=uid=]")
            val authorName = textTransform(authorAnchor?.text())
            val content = element.selectFirst(".psti") ?: return@mapIndexedNotNull null
            val createdAt = textTransform(content.selectFirst(".xg1")?.text())
                .removePrefix("发表于")
                .trim()
            val contentClone = content.clone()
            contentClone.select(".xg1").remove()
            val message = parseMessage(contentClone)
            if (authorName.isBlank() || message.text.isBlank()) return@mapIndexedNotNull null
            val authorUid = authorAnchor?.attr("href")?.let(::extractUidFromSpaceUrl)
            val avatar = element.selectFirst(".psta img")
                ?.let { img -> img.absUrl("src").ifBlank { img.attr("src") } }
                ?.takeIf(String::isNotBlank)
            ForumComment(
                id = "${postId}_$index",
                authorName = authorName,
                authorUid = authorUid,
                authorAvatarUrl = avatar,
                createdAt = createdAt,
                message = message.text,
                messageImages = message.images
            )
        }
    }

    /**
     * 在帖子 HTML 中解析评分/点评表单（用于后续原生提交）。每个表单
     * 包含 `action` URL 与 `formhash`。找不到则返回空表单。
     */
    fun parsePostActionForms(rawHtml: String, postId: String): Pair<ForumPostActionForm?, ForumPostActionForm?> {
        val document = Jsoup.parse(rawHtml, "$FORUM_ORIGIN/")
        val rateForm = document.selectFirst("form#rateform_$postId")
            ?: document.selectFirst("form[id^=rateform_]")
                ?.takeIf { form -> form.selectFirst("input[name=pid]")?.attr("value") == postId }
        val commentForm = document.selectFirst("form#commentform_$postId")
            ?: document.selectFirst("form[id^=commentform_]")
                ?.takeIf { form -> form.selectFirst("input[name=pid]")?.attr("value") == postId }
        return parseActionForm(rateForm) to parseActionForm(commentForm)
    }

    /**
     * 一次性解析整页 HTML 中全部评分/点评表单，返回 postId -> (评分表单, 点评表单)。
     * 供主链路合并时使用，避免对同一份 HTML 反复解析。
     */
    fun parseAllPostActionForms(rawHtml: String): Map<String, Pair<ForumPostActionForm?, ForumPostActionForm?>> =
        parseAllPostActionForms(Jsoup.parse(rawHtml, "$FORUM_ORIGIN/"))

    private fun parseAllPostActionForms(document: org.jsoup.nodes.Document): Map<String, Pair<ForumPostActionForm?, ForumPostActionForm?>> {
        val rateForms = mutableMapOf<String, ForumPostActionForm?>()
        val commentForms = mutableMapOf<String, ForumPostActionForm?>()
        document.select("form[id^=rateform_]").forEach { form ->
            val postId = form.selectFirst("input[name=pid]")?.attr("value")?.trim()
                ?.takeIf(String::isNotBlank)
                ?: form.id().removePrefix("rateform_").takeIf(String::isNotBlank)
                ?: return@forEach
            rateForms[postId] = parseActionForm(form)
        }
        document.select("form[id^=commentform_]").forEach { form ->
            val postId = form.selectFirst("input[name=pid]")?.attr("value")?.trim()
                ?.takeIf(String::isNotBlank)
                ?: form.id().removePrefix("commentform_").takeIf(String::isNotBlank)
                ?: return@forEach
            commentForms[postId] = parseActionForm(form)
        }
        return (rateForms.keys + commentForms.keys)
            .associateWith { postId -> rateForms[postId] to commentForms[postId] }
    }

    private fun parseActionForm(form: Element?): ForumPostActionForm? {
        if (form == null) return null
        val type = when {
            form.attr("id").startsWith("rateform_") -> ForumPostActionForm.Type.RATE
            form.attr("id").startsWith("commentform_") -> ForumPostActionForm.Type.COMMENT
            else -> return null
        }
        val actionUrl = form.absUrl("action").takeIf(String::isNotBlank)
            ?: form.attr("action").takeIf(String::isNotBlank)?.let { action ->
                runCatching {
                    Jsoup.parseBodyFragment("<a href=\"$action\">x</a>", "$FORUM_ORIGIN/")
                        .selectFirst("a")?.absUrl("href")
                }.getOrNull()
            }
        val formHash = form.selectFirst("input[name=formhash]")?.attr("value")
            ?.trim()
            ?.takeIf(String::isNotBlank)
        if (actionUrl.isNullOrBlank() && formHash == null) return null
        return ForumPostActionForm(type = type, actionUrl = actionUrl.orEmpty(), formHash = formHash)
    }

    private fun extractUidFromSpaceUrl(url: String): String? =
        Regex("(?:[?&]uid=|space-uid-|uid-)(\\d+)", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1)
}
