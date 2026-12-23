package org.shirakawatyu.yamibo.novel.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.shirakawatyu.yamibo.novel.bean.space.BlogEditorData
import org.shirakawatyu.yamibo.novel.bean.space.CreditLogEntry
import org.shirakawatyu.yamibo.novel.bean.space.CreditLogPage
import org.shirakawatyu.yamibo.novel.bean.space.DistrictOption
import org.shirakawatyu.yamibo.novel.bean.space.ProfileFormChoice
import org.shirakawatyu.yamibo.novel.bean.space.ProfileFormItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceAlbum
import org.shirakawatyu.yamibo.novel.bean.space.SpaceAlbumPage
import org.shirakawatyu.yamibo.novel.bean.space.SpaceAlbumPicture
import org.shirakawatyu.yamibo.novel.bean.space.SpaceTabLink
import org.shirakawatyu.yamibo.novel.bean.space.ForumInlineImage
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallComment
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallPage
import org.shirakawatyu.yamibo.novel.bean.space.UserGroupInfo
import org.shirakawatyu.yamibo.novel.bean.space.ForumPermissionRow
import org.shirakawatyu.yamibo.novel.bean.space.UserSpaceProfile
import org.shirakawatyu.yamibo.novel.util.forum.BlogImagePublishing
import org.shirakawatyu.yamibo.novel.util.PrivateMessageLinks
import org.shirakawatyu.yamibo.novel.util.FriendActionLinks
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzFormClient

object SpaceAccountParser {
    private const val ORIGIN = "https://bbs.yamibo.com"

    fun parseUserSpaceProfile(html: String, fallbackUid: String = ""): UserSpaceProfile {
        if (SpaceDesktopParser.isPrivateSpace(html)) {
            throw IllegalStateException("对方的隐私设置不允许查看这里")
        }
        val doc = Jsoup.parse(html, "$ORIGIN/")

        val hasDesktop = doc.selectFirst("#uhd, #psts, #pbbs, .pbm.mbm.bbda") != null
        if (hasDesktop) {
            // 全站导航也有当前登录者的资料链接和头像，只从空间主人区域读取。
            val header = doc.selectFirst(".pbm.mbm.bbda h2.mbn, #uhd h2, #uhd .mt")
            val rawName = header?.ownText()?.trim()?.ifBlank { header.text().trim() }.orEmpty()
            val card = doc.selectFirst("#pcd .avtm")
            val cardUid = card?.attr("href")?.let(::extractUid)
            val pageUid = Regex("""UID[:：]?\s*(\d+)""", RegexOption.IGNORE_CASE)
                .find(header?.text().orEmpty())?.groupValues?.get(1)
                ?: cardUid
                ?: doc.selectFirst("#uhd a[href*='space-uid-'], #uhd a[href*='mod=space'][href*='uid=']")
                    ?.attr("href")?.let(::extractUid)
            if (fallbackUid.isNotBlank() && pageUid != null && pageUid != fallbackUid) {
                throw IllegalStateException("个人主页与所选用户不一致，请刷新重试")
            }
            val uid = pageUid ?: fallbackUid
            val ownerImage = card?.takeIf { cardUid == null || cardUid == uid }?.selectFirst("img")
            val avatar = (ownerImage ?: doc.selectFirst("#uhd .icn img, #uhd .avt img"))
                ?.let(::imageSrc)
                ?.takeUnless { url -> queryParam(url, "uid")?.let { it != uid } == true }
                ?: uid.takeIf(String::isNotBlank)?.let { "$ORIGIN/uc_server/avatar.php?uid=$it&size=middle" }
            val stats = doc.select("#psts li").mapNotNull { li ->
                val label = li.selectFirst("em")?.text()?.trim().orEmpty()
                val clone = li.clone().apply { select("em").remove() }
                val value = clone.text().trim()
                if (label.isNotBlank() && value.isNotBlank()) label to value else null
            }

            val details = mutableListOf<Pair<String, String>>()
            var groupTitle = doc.selectFirst("#pbbs a[href*='usergroup'], #uhd a[href*='usergroup']")
                ?.text()?.trim().orEmpty()
            var signature = ""
            doc.select(".pf_l li, #pbbs li").forEach { li ->
                val label = li.selectFirst("em")?.text()?.trim().orEmpty()
                val clone = li.clone().apply { select("em").remove() }
                val value = clone.text().trim()
                if (label.isBlank() || value.isBlank() || value == "-") return@forEach
                when {
                    label.contains("用户组") || label.contains("用戶組") -> {
                        if (groupTitle.isBlank()) groupTitle = value
                    }
                    label.contains("个人签名") || label.contains("最新记录") -> {
                        if (signature.isBlank()) signature = value
                    }
                    label != "UID" -> details += label to value
                }
            }

            val befriendUrl = profileFriendAction(doc, uid, "add")
            val removeFriendUrl = profileFriendAction(doc, uid, "ignore")
            val pmUrl = doc.select("a[href*='ac=pm'], a[href*='do=pm']").firstNotNullOfOrNull {
                PrivateMessageLinks.normalize(it.absUrl("href"), uid)?.toString()
            }
            if (rawName.isNotBlank() || uid.isNotBlank() || stats.isNotEmpty() || details.isNotEmpty()) {
                return UserSpaceProfile(
                    uid = uid,
                    username = rawName.ifBlank { "用户 $uid" },
                    avatarUrl = avatar,
                    groupTitle = groupTitle,
                    stats = stats,
                    details = details.distinct(),
                    signature = signature,
                    befriendUrl = befriendUrl,
                    removeFriendUrl = removeFriendUrl,
                    pmUrl = pmUrl
                )
            }
        }

        val info = doc.selectFirst(".userinfo")
        if (info != null) {
            val rows = info.select(".myinfo_list li")
                .filter { it.selectFirst("b") == null }
                .map { it.ownText().trim() to it.selectFirst("span")?.text().orEmpty().trim() }
            fun value(key: String) = rows.firstOrNull { it.first == key }?.second.orEmpty()
            val uid = value("UID").ifBlank { fallbackUid }
            require(fallbackUid.isBlank() || uid == fallbackUid) { "个人主页用户不一致，请刷新后重试" }
            return UserSpaceProfile(
                uid = uid,
                username = info.selectFirst(".name")?.text()?.trim().orEmpty(),
                avatarUrl = info.selectFirst(".avatar_m img")?.absUrl("src")?.takeIf(String::isNotBlank),
                groupTitle = value("用户组"),
                stats = info.select(".user_box li").map {
                    it.ownText().trim() to it.selectFirst("span")?.text().orEmpty().trim()
                },
                details = rows.filter {
                    it.first !in listOf("用户组", "最新记录", "UID") &&
                        it.second.isNotBlank() && it.second != "-"
                },
                signature = value("最新记录"),
                befriendUrl = profileFriendAction(info, uid, "add"),
                removeFriendUrl = profileFriendAction(info, uid, "ignore"),
                pmUrl = info.select("a[href*='ac=pm'], a[href*='do=pm']").firstNotNullOfOrNull {
                    PrivateMessageLinks.normalize(it.absUrl("href"), uid)?.toString()
                }
            )
        }

        val error = doc.selectFirst("#messagetext, .showmessage, .alert_error, .jump_c")
            ?.text()?.trim()?.takeIf(String::isNotBlank)
        throw IllegalStateException(error ?: "这个空间暂时无法查看")
    }

    private fun profileFriendAction(root: Element, uid: String, operation: String): String? =
        root.select("a[href*='ac=friend']").firstNotNullOfOrNull { link ->
            FriendActionLinks.peer(link.absUrl("href"), operation, uid)
                ?.let { FriendActionLinks.formUrl(it, operation) }
        }

    fun parseCreditLogPage(html: String, currentUrl: String): CreditLogPage {
        val doc = Jsoup.parse(html, "$ORIGIN/")
        val tabs = doc.select("a[href*='ac=credit'][href*='op=log']")
            .map { link ->
                SpaceTabLink(
                    name = link.text().trim(),
                    url = link.absUrl("href"),
                    active = link.hasClass("a") || link.hasClass("mon") ||
                        link.parent()?.hasClass("a") == true || link.parent()?.hasClass("mon") == true
                )
            }
            .filter { it.name in listOf("全部", "收入", "支出") }
            .distinctBy(SpaceTabLink::name)

        val desktopEntries = doc.select("table.dt tr").mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 4) return@mapNotNull null
            CreditLogEntry(
                name = cells[0].text().trim(),
                change = cells[1].text().trim(),
                detail = cells[2].text().trim(),
                time = cells[3].text().trim()
            )
        }

        val entries = desktopEntries.ifEmpty {
            doc.select("li:has(.mtime):has(.xi1), li:has(.mtime):has(.txt)").distinct().map { row ->
                val top = row.selectFirst("p")
                CreditLogEntry(
                    name = top?.selectFirst("span")?.text().orEmpty().trim(),
                    detail = row.selectFirst(".txt")?.text().orEmpty().trim(),
                    change = top?.select("> span")?.getOrNull(1)?.text().orEmpty().trim(),
                    time = row.selectFirst(".mtime")?.text().orEmpty().trim()
                )
            }
        }

        val paging = parsePaging(doc, currentUrl)
        return CreditLogPage(
            tabs = tabs,
            entries = entries,
            page = paging.page,
            totalPages = paging.totalPages,
            nextUrl = paging.nextUrl,
            previousUrl = paging.previousUrl
        )
    }

    fun parseAlbumPage(html: String, currentUrl: String): SpaceAlbumPage {
        if (SpaceDesktopParser.isPrivateSpace(html)) {
            throw IllegalStateException("对方的隐私设置不允许查看这里")
        }
        val doc = Jsoup.parse(html, "$ORIGIN/")
        val tabs = doc.select(".tb li a[href], .dhnv a[href]").map { link ->
            SpaceTabLink(
                name = link.text().trim(),
                url = link.absUrl("href"),
                active = link.hasClass("mon") || link.parent()?.hasClass("a") == true
            )
        }.filter { it.name.isNotBlank() }

        val desktopAlbums = doc.select(".ml.mla li").mapNotNull { row ->
            val link = row.selectFirst("p a[href*='id='], .c a[href*='id=']") ?: return@mapNotNull null
            val href = link.attr("href")
            val id = queryParam(href, "id") ?: return@mapNotNull null
            val uid = queryParam(href, "uid") ?: extractUid(href).orEmpty()
            val name = row.selectFirst("p a[href*='id=']")?.text()?.trim()
                ?.ifBlank { link.text().trim() }
                .orEmpty()
            val cover = normalizeAlbumCoverUrl(row.selectFirst("img")?.let(::imageSrc).orEmpty())
            val count = Regex("""(\d+)""").find(row.selectFirst(".xg1, span")?.text().orEmpty())
                ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
            SpaceAlbum(uid = uid, id = id, name = name, coverUrl = cover, picCount = count)
        }

        val desktopPictures = doc.select(".ml.mlp li a[href*='picid='] img")
            .mapNotNull(::imageSrc)
            .filter(String::isNotBlank)
            .map { raw -> SpaceAlbumPicture(thumbUrl = raw, originalUrl = albumOriginalUrl(raw)) }
            .distinctBy(SpaceAlbumPicture::originalUrl)

        val mobileLinks = doc.select(".album_pic a[href]")
        val albums = desktopAlbums.ifEmpty {
            mobileLinks.filter { "picid=" !in it.attr("href") }.mapNotNull { link ->
                val href = link.attr("href")
                val id = queryParam(href, "id") ?: return@mapNotNull null
                val uid = queryParam(href, "uid") ?: extractUid(href).orEmpty()
                SpaceAlbum(
                    uid = uid,
                    id = id,
                    name = link.text().trim(),
                    coverUrl = normalizeAlbumCoverUrl(link.selectFirst("img")?.let(::imageSrc).orEmpty())
                )
            }
        }
        val pictureItems = desktopPictures.ifEmpty {
            mobileLinks.filter { "picid=" in it.attr("href") }
                .mapNotNull { it.selectFirst("img")?.let(::imageSrc) }
                .filter(String::isNotBlank)
                .map { raw -> SpaceAlbumPicture(thumbUrl = raw, originalUrl = albumOriginalUrl(raw)) }
                .distinctBy(SpaceAlbumPicture::originalUrl)
        }

        val title = doc.selectFirst(".bm_h h1, .albumname, .tbmu strong, .mt")?.text()?.trim().orEmpty()
        val paging = parsePaging(doc, currentUrl)
        return SpaceAlbumPage(
            name = title,
            tabs = tabs,
            albums = albums,
            pictures = pictureItems.map(SpaceAlbumPicture::originalUrl),
            pictureItems = pictureItems,
            page = paging.page,
            totalPages = paging.totalPages,
            nextUrl = paging.nextUrl,
            previousUrl = paging.previousUrl
        )
    }

    fun parseWallPage(html: String, currentUrl: String): SpaceWallPage {
        if (SpaceDesktopParser.isPrivateSpace(html)) {
            throw IllegalStateException("对方的隐私设置不允许查看这里")
        }
        val doc = Jsoup.parse(html, "$ORIGIN/")
        val comments = doc.select("#comment_ul dl").mapNotNull { item ->
            val id = Regex("""comment_(\d+)_li""").find(item.id())?.groupValues?.getOrNull(1)
                ?: item.id().ifBlank { return@mapNotNull null }
            val authorLink = item.selectFirst("dt a[id^=author_], dt a[href*='space-uid-'], dt a[href*='uid=']")
            val authorName = authorLink?.text()?.trim().orEmpty()
            val authorUid = extractUid(authorLink?.attr("href").orEmpty()).orEmpty()
            val contentEl = item.children().firstOrNull { it.tagName() == "dd" && it.id().startsWith("comment_") }
                ?: item.selectFirst("dd.mtxt, dd")
            val originalText = contentEl?.let(SpaceDesktopParser::parseSmileyText)
            var content = originalText?.text.orEmpty()
            var contentImages = originalText?.images.orEmpty()
            var quoteText = ""
            var quoteImages = emptyList<ForumInlineImage>()
            if (contentEl != null) {
                val cloned = contentEl.clone()
                // Only take top-level quote wrappers to avoid rendering nested quotes twice.
                val quoteCandidates = cloned.select(".quote, blockquote").toList()
                val quoteEls = quoteCandidates.filter { quote ->
                    quote.parents().none { parent -> parent in quoteCandidates }
                }
                if (quoteEls.isNotEmpty()) {
                    val images = mutableListOf<ForumInlineImage>()
                    val text = buildString {
                        quoteEls.forEach { element ->
                            val quote = SpaceDesktopParser.parseSmileyText(element)
                            if (quote.text.isNotBlank()) {
                                if (isNotEmpty()) append('\n')
                                val start = length
                                append(quote.text)
                                images += quote.images.map { it.copy(offset = it.offset + start) }
                            }
                        }
                    }
                    quoteEls.forEach { it.remove() }
                    val body = SpaceDesktopParser.parseSmileyText(cloned)
                    if (body.text.isNotEmpty() && text.isNotEmpty()) {
                        quoteText = text
                        quoteImages = images
                        content = body.text
                        contentImages = body.images
                    }
                }
            }
            if (authorName.isBlank() && content.isBlank()) return@mapNotNull null
            val actions = item.select("dt span.y a")
            SpaceWallComment(
                id = id,
                authorUid = authorUid,
                authorName = authorName,
                avatarUrl = item.selectFirst("dd.avt img")?.let(::imageSrc),
                time = item.selectFirst("dt span.xg1")?.text()?.trim().orEmpty(),
                content = content,
                replyUrl = actions.firstOrNull {
                    it.text().trim() in setOf("回复", "回覆") || "op=reply" in it.attr("href")
                }?.absUrl("href").orEmpty(),
                deleteUrl = actions.firstOrNull {
                    it.text().trim() in setOf("删除", "刪除") || "op=delete" in it.attr("href")
                }?.absUrl("href").orEmpty(),
                quoteText = quoteText,
                contentImages = contentImages,
                quoteImages = quoteImages
            )
        }
        val canPost = doc.selectFirst("form[id^=quickcommentform], form textarea[name=message]") != null
        val paging = parsePaging(doc, currentUrl)
        return SpaceWallPage(
            comments = comments,
            canPost = canPost,
            page = paging.page,
            totalPages = paging.totalPages,
            nextUrl = paging.nextUrl,
            previousUrl = paging.previousUrl
        )
    }

    fun parseProfileFormItems(html: String): List<ProfileFormItem> {
        val doc = Jsoup.parse(html, "$ORIGIN/")
        return doc.select("tr[id^=tr_]").mapNotNull { row ->
            val cell = row.selectFirst("td[id^=td_]") ?: return@mapNotNull null
            val label = row.selectFirst("th")?.text()?.trim().orEmpty()
            val privacySelect = row.selectFirst("select[name^=privacy]")
            val privacyField = privacySelect?.attr("name")?.takeIf(String::isNotBlank)
            val privacyOptions = privacySelect?.select("option")?.map {
                ProfileFormChoice(it.attr("value"), it.text().trim())
            }.orEmpty()
            val privacyValue = privacySelect?.selectFirst("option[selected]")?.attr("value")
                ?: privacyOptions.firstOrNull()?.value

            cell.selectFirst("[id$=districtbox]")?.let { box ->
                val prefix = box.id().removeSuffix("districtbox")
                return@mapNotNull ProfileFormItem(
                    name = "${prefix}country",
                    label = label,
                    hint = cell.ownText().replace(Regex("[()（）\\u00A0]"), " ").trim(),
                    privacyField = privacyField,
                    privacyValue = privacyValue,
                    privacyOptions = privacyOptions,
                    regionPrefix = prefix
                )
            }

            val input = cell.select("input[type=text], textarea, select")
                .firstOrNull { !it.attr("name").startsWith("privacy") }
                ?: return@mapNotNull null
            val options = input.select("option").map {
                ProfileFormChoice(it.attr("value"), it.text().trim())
            }
            val currentValue = when (input.normalName()) {
                "select" -> input.selectFirst("option[selected]")?.attr("value") ?: options.firstOrNull()?.value.orEmpty()
                "textarea" -> input.wholeText()
                else -> input.attr("value")
            }
            ProfileFormItem(
                name = input.attr("name"),
                label = label,
                hint = cell.selectFirst("p.d")?.text()?.trim().orEmpty(),
                value = currentValue,
                options = options,
                privacyField = privacyField,
                privacyValue = privacyValue,
                privacyOptions = privacyOptions,
                isLongText = input.normalName() == "textarea"
            )
        }
    }

    fun parseDistrictOptions(xml: String, level: Int): List<DistrictOption> {
        val html = DiscuzFormClient.unwrapCdata(xml)
        return Jsoup.parse(html)
            .select("select")
            .getOrNull(level)
            ?.select("option[did]")
            .orEmpty()
            .map { DistrictOption(id = it.attr("did").trim(), name = it.attr("value").trim()) }
            .filter { it.name.isNotBlank() }
    }

    fun parseAvatarUploadTarget(html: String): String =
        Regex("""stl_src\s*,\s*(https?://[^,"'\s]+)""")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?: throw IllegalStateException("论坛未返回头像上传入口")

    fun parseBlogEditorData(html: String, baseUrl: String, blogId: String?): BlogEditorData {
        val form = DiscuzFormClient.parseForm(html, baseUrl, "input[name=subject], textarea[name=message]")
            .copy(uploadTicket = BlogImagePublishing.ticket(html, baseUrl))
        val categories = form.choices["classid"].orEmpty().map { ProfileFormChoice(it.first, it.second) }
        val visibilities = form.choices["friend"].orEmpty().map { ProfileFormChoice(it.first, it.second) }
        return BlogEditorData(
            blogId = blogId,
            subject = form["subject"].orEmpty(),
            messageHtml = form["message"].orEmpty(),
            classId = form["classid"].orEmpty(),
            visibility = form["friend"].orEmpty(),
            categories = categories,
            visibilities = visibilities,
            form = form
        )
    }

    fun parseUserGroupPage(html: String, currentUrl: String = "$ORIGIN/"): UserGroupInfo {
        val doc = Jsoup.parse(html, "$ORIGIN/")
        val tabs = doc.select("a[href*='ac=usergroup']")
            .mapNotNull { link ->
                val name = link.text().trim()
                val href = link.absUrl("href")
                if (name.isBlank() || href.isBlank()) return@mapNotNull null
                SpaceTabLink(
                    name = name,
                    url = href,
                    active = link.hasClass("a") || link.hasClass("mon") ||
                        link.parent()?.hasClass("a") == true || link.parent()?.hasClass("mon") == true
                )
            }
            .distinctBy(SpaceTabLink::url)

        val currentGroupTitle = doc.selectFirst(".tdats .c0 h4, h2.xs2 a, .t_l strong, .tbmu strong")
            ?.text()?.trim().orEmpty()
            .ifBlank { "当前用户组" }

        val summaryLines = doc.select(".tbmu p, .tbmu span, .notice, #messagetext p")
            .map { it.text().trim() }
            .filter { it.isNotBlank() && it != currentGroupTitle }
            .distinct()

        val isForumPermissions = queryParam(currentUrl, "do") == "forum" ||
            tabs.any { it.active && queryParam(it.url, "do") == "forum" }

        fun formatPermissionCell(cell: Element?, includeCondition: Boolean = false): String {
            if (cell == null) return ""
            val img = cell.selectFirst("img")
            val marker = (img?.attr("src").orEmpty() + " " + img?.attr("alt").orEmpty()).lowercase()
            val text = cell.text().trim()
            val allowed = marker.contains("data_valid") || cell.selectFirst(".fico-valid") != null
            val denied = marker.contains("data_invalid") || cell.selectFirst(".fico-invalid") != null
            val status = when {
                allowed || text == "✓" || text == "是" -> "支持"
                denied || text == "✗" || text == "✘" || text == "否" -> "不支持"
                else -> return text
            }
            return if (includeCondition && (allowed || denied) && text.isNotBlank()) "$status · $text" else status
        }

        val permissions = mutableListOf<Pair<String, String>>()
        doc.select("table.tdats tr, table.dt tr").forEach { row ->
            val labelEl = row.selectFirst("th")
            val cells = row.select("td")
            val label: String
            val valueEl: Element?
            if (labelEl != null && cells.isNotEmpty()) {
                label = labelEl.text().trim()
                valueEl = row.selectFirst("td.c0") ?: cells.firstOrNull()
            } else if (cells.size >= 2) {
                label = cells[0].text().trim()
                valueEl = row.selectFirst("td.c0") ?: cells.getOrNull(1)
            } else {
                return@forEach
            }
            val value = formatPermissionCell(valueEl)
            if (label.isNotBlank() && value.isNotBlank() &&
                label !in listOf("项目", "項目", "当前用户组", "當前用戶組", currentGroupTitle)
            ) {
                permissions += label to value
            }
        }

        // The forum tab has one row per board and one column per permission, not the group key/value table.
        val boardPermissions = if (isForumPermissions) doc.select("table.tdat").flatMap { table ->
            val rows = table.select("tr")
            fun cells(row: Element) = row.children().filter { it.normalName() in setOf("td", "th") }
            val headers = rows.firstOrNull()?.let(::cells).orEmpty().drop(1).map { it.text().trim() }
            if (headers.isEmpty() || headers.any(String::isBlank)) emptyList() else rows.drop(1).mapNotNull { row ->
                val columns = cells(row)
                if (columns.size != headers.size + 1) return@mapNotNull null
                val boardName = columns.first().selectFirst("a[href*=forumdisplay], a[href*=forum-]")
                    ?.text()?.trim()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val values = headers.zip(columns.drop(1)).mapNotNull { (label, cell) ->
                    formatPermissionCell(cell, includeCondition = true).takeIf(String::isNotBlank)?.let { label to it }
                }
                if (values.isEmpty()) null else ForumPermissionRow(boardName, values)
            }
        } else emptyList()

        return UserGroupInfo(
            currentGroupTitle = currentGroupTitle,
            summaryLines = summaryLines,
            permissions = permissions.distinctBy { it.first },
            tabs = tabs,
            isForumPermissions = isForumPermissions,
            boardPermissions = boardPermissions
        )
    }

    private data class PagingInfo(
        val page: Int,
        val totalPages: Int,
        val nextUrl: String?,
        val previousUrl: String?
    )

    private fun parsePaging(doc: Document, currentUrl: String): PagingInfo {
        val current = doc.selectFirst(".pg strong, .page span")?.text()?.trim()?.toIntOrNull()
            ?: queryParam(currentUrl, "page")?.toIntOrNull()
            ?: 1
        val total = buildList {
            add(current)
            doc.select(".pg a[href], .pg label span").forEach { el ->
                queryParam(el.attr("href"), "page")?.toIntOrNull()?.let(::add)
                Regex("""(?:共|/)?\s*(\d+)\s*页""").find(el.attr("title") + " " + el.text())
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()?.let(::add)
            }
        }.maxOrNull()?.coerceAtLeast(current) ?: current
        val nextUrl = doc.selectFirst(".pg a.nxt[href], a.nxt[href], a[rel=next][href]")
            ?.absUrl("href")?.takeIf { it.startsWith("http") }
        val prevUrl = doc.selectFirst(".pg a.prev[href], a.prev[href], a[rel=prev][href]")
            ?.absUrl("href")?.takeIf { it.startsWith("http") }
        return PagingInfo(current, total, nextUrl, prevUrl)
    }

    private fun queryParam(url: String, key: String): String? =
        Regex("""[?&;]$key=([^&#]+)""").find(url)?.groupValues?.getOrNull(1)

    private fun extractUid(href: String): String? =
        Regex("""space-uid-(\d+)""").find(href)?.groupValues?.getOrNull(1)
            ?: queryParam(href, "uid")

    private val thumbSuffixRegex = Regex("""\.thumb\.(?:jpg|jpeg|png|webp)$""", RegexOption.IGNORE_CASE)
    private val albumPlaceholderCoverRegex = Regex("""(?:^|/)(?:nopublish|nophoto|none)\.(?:gif|png|jpg)$""", RegexOption.IGNORE_CASE)

    internal fun albumOriginalUrl(url: String): String =
        url.replace(thumbSuffixRegex, "")

    private fun normalizeAlbumCoverUrl(url: String): String =
        url.trim().takeUnless { albumPlaceholderCoverRegex.containsMatchIn(it.substringBefore('?')) }.orEmpty()

    private fun resolveImgAttrUrl(img: Element, attr: String): String? {
        val raw = img.attr(attr).trim()
        if (raw.isBlank()) return null
        if (raw.contains("none.gif", ignoreCase = true) || raw.startsWith("data:", ignoreCase = true)) return null
        return img.absUrl(attr).takeIf(String::isNotBlank) ?: when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http", ignoreCase = true) -> raw
            else -> "$ORIGIN/${raw.trimStart('/')}"
        }
    }

    private fun imageSrc(img: Element): String? =
        listOf("zsrc", "file", "data-src", "src").firstNotNullOfOrNull { attr ->
            resolveImgAttrUrl(img, attr)
        }
}
