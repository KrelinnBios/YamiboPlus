package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.suspendCancellableCoroutine
import org.jsoup.Jsoup
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.shirakawatyu.yamibo.novel.bean.space.BlogEditorData
import org.shirakawatyu.yamibo.novel.bean.space.CreditLogPage
import org.shirakawatyu.yamibo.novel.bean.space.DistrictOption
import org.shirakawatyu.yamibo.novel.bean.space.ProfileFormItem
import org.shirakawatyu.yamibo.novel.bean.space.SpaceAlbumPage
import org.shirakawatyu.yamibo.novel.bean.space.SpaceWallPage
import org.shirakawatyu.yamibo.novel.bean.space.UserGroupInfo
import org.shirakawatyu.yamibo.novel.bean.space.UserSpaceProfile
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser
import org.shirakawatyu.yamibo.novel.parser.SpaceMobileParser
import org.shirakawatyu.yamibo.novel.util.CookieUtil
import org.shirakawatyu.yamibo.novel.util.CurrentUserUtil
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import org.shirakawatyu.yamibo.novel.util.FriendActionLinks
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzFormClient
import org.shirakawatyu.yamibo.novel.util.forum.confirmPublication
import org.shirakawatyu.yamibo.novel.util.forum.ForumImageUploader
import org.shirakawatyu.yamibo.novel.util.forum.UploadTicket
import org.shirakawatyu.yamibo.novel.util.forum.PreparedImage

class SpaceAccountRepository(
    private val fetchHtml: suspend (url: String, referer: String) -> Pair<String, String> = { url, referer ->
        fetchDesktopHtmlCancellable(url, referer)
    },
    private val submitForm: suspend (
        action: String,
        fields: List<Pair<String, String>>,
        referer: String
    ) -> Pair<String, String> = { action, fields, referer ->
        DiscuzFormClient.submitDesktopForm(action, fields, referer)
    }
) {
    companion object {
        private const val ORIGIN = "https://bbs.yamibo.com"
        const val LOGIN_URL = "$ORIGIN/member.php?mod=logging&action=login&mobile=no"
        private const val PAGE_SIZE = 20
        private val DISTRICT_LEVELS = listOf("country", "province", "city", "dist", "community")

        private suspend fun fetchDesktopHtmlCancellable(
            target: String,
            referer: String = "$ORIGIN/"
        ): Pair<String, String> =
            suspendCancellableCoroutine { continuation ->
                continuation.resumeWith(runCatching {
                    DiscuzFormClient.fetchDesktopHtml(target, referer) { call ->
                        continuation.invokeOnCancellation { call.cancel() }
                    }
                })
            }
    }

    private suspend fun fetchPage(target: String): Pair<String, String> =
        fetchHtml(target, "$ORIGIN/")

    suspend fun getUserSpaceProfile(uid: String?): UserSpaceProfile {
        val url = buildString {
            append("$ORIGIN/home.php?mod=space")
            uid?.takeIf(String::isNotBlank)?.let { append("&uid=").append(it) }
            append("&do=profile&mobile=no")
        }
        val (html, _) = fetchPage(url)
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseUserSpaceProfile(html, fallbackUid = uid.orEmpty())
    }

    suspend fun addFriend(befriendUrl: String, note: String = "") {
        val uid = FriendActionLinks.peer(befriendUrl, "add")
            ?: throw IllegalArgumentException("好友链接无效")
        submitFriendAction(uid, "add", mapOf("note" to note.trim(), "addsubmit" to "true", "gid" to "1"))
    }

    suspend fun removeFriend(uid: String) {
        submitFriendAction(uid, "ignore", mapOf("friendsubmit" to "true"))
    }

    private suspend fun submitFriendAction(uid: String, operation: String, fields: Map<String, String>) {
        val url = FriendActionLinks.formUrl(uid, operation)
        val (html, loadedUrl) = fetchHtml(url, "$ORIGIN/")
        requireLoggedInIfNeeded(html)
        val original = DiscuzFormClient.parseForm(html, loadedUrl, "form[action*='ac=friend']")
        // The forum issues the real action and formhash; never submit another user's form.
        require(FriendActionLinks.peer(original.action, operation, uid) == uid &&
            (original["uid"] == null || original["uid"] == uid) && !original["formhash"].isNullOrBlank()) {
            "好友操作对象不一致或表单已失效，请刷新重试"
        }
        val form = original.with(fields)
        val (response, finalUrl) = submitForm(form.action, form.fields, loadedUrl)
        DiscuzFormClient.requireActionSuccess(response, form.action, finalUrl, isAjax = "inajax=1" in form.action)
    }

    suspend fun getCreditLog(url: String? = null, page: Int = 1): CreditLogPage {
        val target = url?.takeIf(String::isNotBlank)
            ?: "$ORIGIN/home.php?mod=spacecp&ac=credit&op=log&page=${page.coerceAtLeast(1)}&perpage=$PAGE_SIZE&mobile=no"
        val (html, finalUrl) = fetchPage(target)
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseCreditLogPage(html, finalUrl)
    }

    suspend fun getUserGroupInfo(url: String? = null): UserGroupInfo {
        val target = url?.takeIf(String::isNotBlank)
            ?: "$ORIGIN/home.php?mod=spacecp&ac=usergroup&mobile=no"
        val (html, finalUrl) = DiscuzFormClient.fetchDesktopHtml(target)
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseUserGroupPage(html, finalUrl)
    }

    suspend fun getAlbums(
        uid: String?,
        page: Int = 1,
        pageUrl: String? = null,
        view: String? = "me"
    ): SpaceAlbumPage {
        val target = pageUrl?.takeIf(String::isNotBlank) ?: run {
            val normalizedView = view?.takeIf(String::isNotBlank) ?: "me"
            val pageNum = page.coerceAtLeast(1)
            if (normalizedView == "we" || normalizedView == "all") {
                "$ORIGIN/home.php?mod=space&do=album&view=$normalizedView&page=$pageNum&perpage=$PAGE_SIZE&mobile=no"
            } else {
                val cleanUid = uid?.trim().orEmpty()
                if (cleanUid.isBlank()) throw IllegalStateException("需要登录后才能查看此页面")
                "$ORIGIN/home.php?mod=space&uid=$cleanUid&do=album&view=me&from=space&page=$pageNum&perpage=$PAGE_SIZE&mobile=no"
            }
        }
        val (html, finalUrl) = fetchHtml(target, "$ORIGIN/")
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseAlbumPage(html, finalUrl)
    }

    suspend fun getAlbumPictures(
        uid: String,
        albumId: String,
        page: Int = 1,
        pageUrl: String? = null
    ): SpaceAlbumPage {
        val target = pageUrl?.takeIf(String::isNotBlank) ?: run {
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) throw IllegalStateException("需要登录后才能查看此页面")
            "$ORIGIN/home.php?mod=space&uid=$cleanUid&do=album&id=$albumId&page=${page.coerceAtLeast(1)}&perpage=$PAGE_SIZE&mobile=no"
        }
        val (html, finalUrl) = fetchHtml(target, "$ORIGIN/")
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseAlbumPage(html, finalUrl)
    }

    suspend fun uploadToAlbum(
        images: List<PreparedImage>,
        albumId: String?,
        newAlbumName: String? = null,
        visibility: String = "0"
    ) {
        if (images.isEmpty()) throw IllegalArgumentException("请先选择要上传的图片")
        val uploadPageUrl = "$ORIGIN/home.php?mod=spacecp&ac=upload&mobile=no"
        val (formHtml, loadedUrl) = DiscuzFormClient.fetchDesktopHtml(uploadPageUrl)
        requireLoggedInIfNeeded(formHtml)
        val ticket = ForumImageUploader.parseUploadTicket(formHtml)
        val uploaded = images.map { ForumImageUploader.uploadAlbumPicture(ticket, it) }

        val form = DiscuzFormClient.parseForm(formHtml, loadedUrl, "form[action*='ac=upload']")
        val values = linkedMapOf<String, String?>(
            "albumsubmit" to "true",
            "friend" to visibility
        )
        if (!albumId.isNullOrBlank()) {
            values["albumop"] = "selectalbum"
            values["albumid"] = albumId
        } else {
            val albumName = newAlbumName?.trim().orEmpty()
            if (albumName.isBlank()) throw IllegalArgumentException("请输入新相册名称")
            values["albumop"] = "creatalbum"
            values["albumname"] = albumName
        }
        uploaded.forEach { item ->
            item.formFields.forEach { (k, v) -> values[k] = v }
            values["title[${item.id}]"] = ""
        }
        val filled = form.with(values)
        val (resp, finalUrl) = DiscuzFormClient.submitDesktopForm(filled.action, filled.fields, loadedUrl)
        DiscuzFormClient.requireActionSuccess(resp, filled.action, finalUrl, isAjax = false)
    }

    suspend fun getWall(
        uid: String,
        page: Int = 1,
        pageUrl: String? = null
    ): SpaceWallPage {
        val target = pageUrl?.takeIf(String::isNotBlank) ?: run {
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) throw IllegalStateException("需要登录后才能查看此页面")
            "$ORIGIN/home.php?mod=space&uid=$cleanUid&do=wall&page=${page.coerceAtLeast(1)}&perpage=$PAGE_SIZE&mobile=no"
        }
        val (html, finalUrl) = fetchHtml(target, "$ORIGIN/")
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseWallPage(html, finalUrl)
    }

    suspend fun postWallComment(uid: String, message: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) throw IllegalStateException("需要登录后才能发表留言")
        val text = message.trim()
        if (text.isBlank()) throw IllegalArgumentException("请输入留言内容")
        val wallUrl = "$ORIGIN/home.php?mod=space&uid=$cleanUid&do=wall&mobile=no"
        val (html, loadedUrl) = fetchHtml(wallUrl, "$ORIGIN/")
        requireLoggedInIfNeeded(html)
        val form = DiscuzFormClient.parseForm(html, loadedUrl, "textarea[name=message]")
            .with(
                mapOf(
                    "message" to text,
                    "commentsubmit" to "true",
                    "quickcomment" to "true"
                )
            )
        val (resp, finalUrl) = submitForm(form.action, form.fields, loadedUrl)
        DiscuzFormClient.requireActionSuccess(resp, form.action, finalUrl, isAjax = "inajax=1" in form.action)
    }

    suspend fun submitWallCommentAction(
        actionUrl: String,
        referer: String,
        message: String? = null
    ) {
        if (actionUrl.isBlank()) throw IllegalStateException("留言操作入口不可用")
        val (html, loadedUrl) = fetchHtml(actionUrl, referer)
        requireLoggedInIfNeeded(html)
        val form = DiscuzFormClient.parseForm(html, loadedUrl)
        val values = linkedMapOf<String, String?>()
        if (message != null) {
            val trimmed = message.trim()
            if (trimmed.isBlank()) throw IllegalArgumentException("请输入留言内容")
            values["message"] = trimmed
        }
        val lower = actionUrl.lowercase()
        when {
            "op=delete" in lower -> values["deletesubmit"] = "true"
            "op=reply" in lower -> values["commentsubmit"] = "true"
        }
        val filled = form.with(values)
        val (resp, finalUrl) = submitForm(filled.action, filled.fields, referer)
        DiscuzFormClient.requireActionSuccess(resp, filled.action, finalUrl, isAjax = "inajax=1" in filled.action)
    }

    suspend fun loadProfileEditForm(): Pair<DiscuzForm, List<ProfileFormItem>> {
        val url = "$ORIGIN/home.php?mod=spacecp&ac=profile&op=base&mobile=no"
        val (html, loadedUrl) = DiscuzFormClient.fetchDesktopHtml(url)
        requireLoggedInIfNeeded(html)
        val form = DiscuzFormClient.parseForm(html, loadedUrl, "input[name=profilesubmit], tr[id^=tr_]")
        val items = SpaceAccountParser.parseProfileFormItems(html)
        return form to items
    }

    suspend fun saveProfile(form: DiscuzForm, updates: Map<String, String?>) {
        val values = updates.toMutableMap()
        values["profilesubmit"] = "true"
        val filled = form.with(values)
        val referer = "$ORIGIN/home.php?mod=spacecp&ac=profile&op=base&mobile=no"
        val (resp, finalUrl) = DiscuzFormClient.submitDesktopForm(filled.action, filled.fields, referer)
        DiscuzFormClient.requireActionSuccess(resp, filled.action, finalUrl, isAjax = false)
    }

    suspend fun getDistricts(pathIds: List<String>): List<DistrictOption> {
        val ids = listOf("countryid", "pid", "cid", "did", "coid")
            .mapIndexed { index, name -> "&$name=${pathIds.getOrElse(index) { "0" }}" }
            .joinToString("")
        val names = listOf("country", "province", "city", "district", "community")
            .zip(DISTRICT_LEVELS) { name, field -> "&$name=birth$field" }
            .joinToString("")
        val url = "$ORIGIN/home.php?mod=misc&ac=ajax&op=district" +
            "&container=birthdistrictbox&containertype=birth$names$ids" +
            "&level=${pathIds.size}&showlevel=1&inajax=1&mobile=no"
        val (xml, _) = DiscuzFormClient.fetchDesktopHtml(url)
        return SpaceAccountParser.parseDistrictOptions(xml, pathIds.size)
    }

    suspend fun changeAvatar(encodedSizes: List<String>) {
        if (encodedSizes.isEmpty()) throw IllegalArgumentException("头像数据为空")
        val avatarPageUrl = "$ORIGIN/home.php?mod=spacecp&ac=avatar&mobile=no"
        val (html, _) = DiscuzFormClient.fetchDesktopHtml(avatarPageUrl)
        requireLoggedInIfNeeded(html)
        val target = SpaceAccountParser.parseAvatarUploadTarget(html)
        val fields = encodedSizes.mapIndexed { index, data -> "avatar${index + 1}" to data }
        val (resp, _) = DiscuzFormClient.submitDesktopForm(target, fields, avatarPageUrl)
        if ("success" !in resp || "failure" in resp || "success=\"0\"" in resp) {
            throw IllegalStateException("论坛未能保存该头像，请换一张再试")
        }
    }

    fun loadBlogAlbumTicket(uid: String): UploadTicket {
        val url = "$ORIGIN/home.php?mod=spacecp&ac=upload&mobile=no"
        val (html, loadedUrl) = DiscuzFormClient.fetchDesktopHtml(url)
        requireLoggedInIfNeeded(html)
        val loaded = loadedUrl.toHttpUrlOrNull()
        check(loaded?.scheme == "https" && loaded.host == "bbs.yamibo.com" && loaded.port == 443 &&
            loaded.encodedPath == "/home.php" && loaded.queryParameter("mod") == "spacecp" &&
            loaded.queryParameter("ac") == "upload") { "论坛未返回相册上传页" }
        val form = DiscuzFormClient.parseForm(html, loadedUrl, "[name=albumid], [name=albumop], [name=albumsubmit]")
        val action = form.action.toHttpUrlOrNull()
        check(action?.scheme == "https" && action.host == "bbs.yamibo.com" && action.port == 443 &&
            action.encodedPath == "/home.php" && action.queryParameter("mod") == "spacecp" &&
            action.queryParameter("ac") == "upload" && !form["formhash"].isNullOrBlank()) {
            "论坛未提供有效的相册上传表单"
        }
        return form.uploadTicket?.takeIf { it.uid == uid } ?: error("当前账号没有相册图片上传权限")
    }

    suspend fun loadBlogEditor(blogId: String?): BlogEditorData {
        val url = buildString {
            append("$ORIGIN/home.php?mod=spacecp&ac=blog")
            blogId?.takeIf(String::isNotBlank)?.let { append("&blogid=").append(it).append("&op=edit") }
            append("&mobile=no")
        }
        val (html, loadedUrl) = DiscuzFormClient.fetchDesktopHtml(url)
        requireLoggedInIfNeeded(html)
        return SpaceAccountParser.parseBlogEditorData(html, loadedUrl, blogId)
    }

    suspend fun saveBlog(
        editor: BlogEditorData,
        subject: String,
        htmlBody: String,
        classId: String? = null,
        visibility: String? = null,
        picFields: Map<String, String> = emptyMap(),
        blogOptions: Set<String>? = null
    ) {
        val cleanSubject = subject.trim()
        if (cleanSubject.isBlank()) throw IllegalArgumentException("请输入日志标题")
        require(htmlBody.isNotBlank()) { "请输入日志正文" }
        val values = linkedMapOf<String, String?>(
            "subject" to cleanSubject,
            "message" to htmlBody,
            "blogsubmit" to "true"
        )
        classId?.takeIf(String::isNotBlank)?.let { values["classid"] = it }
        visibility?.takeIf(String::isNotBlank)?.let { values["friend"] = it }
        picFields.forEach { (k, v) -> values[k] = v }
        if (blogOptions != null) {
            editor.form.checkboxes.forEach { (key, value) ->
                if (key == "makefeed" || key == "noreply") values[key] = value.takeIf { key in blogOptions }
            }
        }
        val filled = editor.form.with(values)
        val referer = "$ORIGIN/home.php?mod=spacecp&ac=blog&mobile=no"
        val (resp, finalUrl) = DiscuzFormClient.submitDesktopForm(filled.action, filled.fields, referer)
        confirmPublication(resp, filled.action, finalUrl, blog = true)
    }

    suspend fun loadLoginForm(): DiscuzForm {
        val (html, url) = DiscuzFormClient.fetchDesktopHtml(LOGIN_URL)
        return parseLoginForm(html, url)
    }

    internal fun parseLoginForm(html: String, url: String): DiscuzForm {
        if ("seccodeverify" in html || "seccodehash" in html ||
            org.shirakawatyu.yamibo.novel.util.looksLikeChallengePage(html)) {
            error("论坛要求人机验证，请在浏览器完成验证后返回重试")
        }
        val form = DiscuzFormClient.parseForm(html, url, "input[name=username]")
        val action = form.action.toHttpUrlOrNull()
        check(action != null && action.isHttps && action.host == "bbs.yamibo.com" && action.port == 443 &&
            action.encodedPath == "/member.php" && action.queryParameter("mod") == "logging" &&
            action.queryParameter("action") == "login" && form["password"] != null) {
            "无法确认论坛登录表单，请刷新后重试"
        }
        return form
    }

    suspend fun signInWithPassword(
        username: String,
        password: String,
        questionId: Int = 0,
        answer: String = ""
    ) {
        val cleanUser = username.trim()
        if (cleanUser.isBlank()) throw IllegalArgumentException("请输入用户名")
        if (password.isBlank()) throw IllegalArgumentException("请输入密码")

        val previous = YamiboSession.authenticationCookieValue(YamiboSession.cookieFor("$ORIGIN/"))
        val form = loadLoginForm()
            .with(
                mapOf(
                    "username" to cleanUser,
                    "password" to password,
                    "questionid" to questionId.toString(),
                    "answer" to if (questionId > 0) answer else "",
                    "loginsubmit" to "true"
                )
            )
        val (respHtml, _) = DiscuzFormClient.submitDesktopForm(form.action, form.fields, LOGIN_URL)
        val latestCookie = YamiboSession.cookieFor("$ORIGIN/")
        if (YamiboSession.hasAuthenticationCookie(latestCookie) &&
            YamiboSession.authenticationCookieValue(latestCookie) != previous) {
            GlobalData.currentCookie = latestCookie
            CookieUtil.saveCookie(latestCookie)
            CurrentUserUtil.clear()
            GlobalData.currentFormHash = ""
            GlobalData.sessionGeneration++
            return
        }
        val doc = Jsoup.parse(DiscuzFormClient.unwrapCdata(respHtml), "$ORIGIN/")
        val notice = doc.selectFirst("#messagetext, .showmessage, .alert_error, .jump_c")
            ?.let { it.selectFirst("p")?.text()?.takeIf(String::isNotBlank) ?: it.text() }
            ?.trim()
            ?.takeIf(String::isNotBlank)
        throw IllegalStateException(notice ?: "登录未成功，请检查账号密码和论坛验证要求")
    }

    private fun requireLoggedInIfNeeded(html: String) {
        if (SpaceMobileParser.isLoginRequired(html)) {
            throw IllegalStateException("需要登录后才能查看此页面")
        }
    }
}
