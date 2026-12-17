package org.shirakawatyu.yamibo.novel.ui.vm

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.space.BlogEditorData
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.network.ProfileApi
import org.shirakawatyu.yamibo.novel.parser.ProfileApiParser
import org.shirakawatyu.yamibo.novel.util.CurrentUserUtil
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import org.shirakawatyu.yamibo.novel.repository.ForumRepository
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.util.forum.BlogText
import org.shirakawatyu.yamibo.novel.util.forum.DiscuzForm
import org.shirakawatyu.yamibo.novel.util.forum.EditorTarget
import org.shirakawatyu.yamibo.novel.util.forum.ForumImageUploader
import org.shirakawatyu.yamibo.novel.util.forum.UploadedImage

internal fun appendUploadedImageCode(body: String, code: String): String {
    val clean = code.trim()
    if (clean.isBlank()) return body
    if (body.contains(clean)) return body
    return if (body.isBlank()) clean else "${body.trimEnd()}\n$clean"
}

internal fun removeUploadedImageCode(body: String, code: String): String {
    val clean = code.trim()
    if (clean.isBlank() || !body.contains(clean)) return body
    return body.lines()
        .filterNot { it.trim() == clean }
        .joinToString("\n") { it.replace(clean, "").trimEnd() }
        .trimEnd('\n')
}

internal fun mergeAttachmentFormFields(images: List<UploadedImage>): Map<String, String> =
    buildMap {
        images.forEach { image ->
            putAll(image.formFields)
        }
    }

internal data class EditorDraft(
    val title: String, val body: String, val category: String, val visibility: String, val source: Boolean,
    val blogOptions: Set<String>
)

internal class NativeEditorVM : ViewModel() {
    private val account = SpaceAccountRepository()
    private val forum by lazy { ForumRepository() }
    private var blog: BlogEditorData? = null
    private var form: DiscuzForm? = null
    private var uid = ""
    private var session = -1L
    private var original: EditorDraft? = null
    private var pending by mutableStateOf<EditorDraft?>(null)
    private companion object {
        // 按顺序执行退出保存、重新进入时读取和成功后清理，避免旧写入覆盖新草稿。
        val storage = Dispatchers.IO.limitedParallelism(1)
        val writes = CoroutineScope(storage)
    }

    private fun draftFile(target: EditorTarget): AtomicFile {
        val dir = requireNotNull(GlobalData.applicationContext).noBackupFilesDir
        return AtomicFile(File(dir, "draft-" + target.draftKey(uid)))
    }

    var draft by mutableStateOf<EditorDraft?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saved by mutableStateOf<String?>(null)
        private set
    var attachments by mutableStateOf<List<UploadedImage>>(emptyList())
        private set
    var uploadingImage by mutableStateOf(false)
        private set
    var uploadError by mutableStateOf<String?>(null)
        private set
    val hasPending get() = pending != null
    val dirty get() = draft != null && original != draft
    val hasTitle get() = form?.get("subject") != null
    val canAttachImages get() = blog == null && form?.uploadTicket != null
    val categories get() = form?.choices?.get(if (blog != null) "classid" else "typeid")
        .orEmpty().filter { it.first != "addoption" }
    val visibilityOptions get() = form?.choices?.get("friend").orEmpty().filter { it.first in EditorTarget.blogVisibilities }
    val blogOptions get() = mapOf("makefeed" to "发布动态", "noreply" to "禁止评论")
        .filterKeys { form?.checkboxes?.containsKey(it) == true }

    fun load(target: EditorTarget, afterLogin: Boolean = false) {
        if (afterLogin) {
            draft = null
            pending = null
            original = null
            form = null
            blog = null
            attachments = emptyList()
            uploadingImage = false
            uploadError = null
        }
        if (busy || draft != null) return
        uid = GlobalData.currentUid
        session = GlobalData.sessionGeneration
        if (!YamiboSession.hasAuthenticationCookie(GlobalData.currentCookie)) {
            error = "请登录后再打开编辑器"
            return
        }
        busy = true
        error = null
        viewModelScope.launch {
            try {
                if (uid.isBlank()) {
                    val profile = withContext(Dispatchers.IO) {
                        val api = YamiboRetrofit.getInstance().create(ProfileApi::class.java)
                        ProfileApiParser.parseProfile(api.getUserProfile().string())
                    }
                    check(session == GlobalData.sessionGeneration) { "账号已变化，请重新打开编辑器" }
                    CurrentUserUtil.saveProfile(profile.uid, profile.username, profile.avatarUrl)
                    uid = GlobalData.currentUid
                }
                check(uid.matches(Regex("[1-9][0-9]*"))) { "未能确认当前账号，请重新登录" }
                val loaded = withContext(Dispatchers.IO) {
                    val data = if (target.blog) account.loadBlogEditor(target.blogId) else null
                    val fields = data?.form ?: if (target.editing) {
                        forum.loadEditPostForm(target.fid, target.tid, target.pid)
                    } else forum.loadNewThreadForm(target.fid)
                    target.validate(fields)
                    data to fields
                }
                check(uid == GlobalData.currentUid && session == GlobalData.sessionGeneration) { "账号已变化，请重新打开编辑器" }
                blog = loaded.first
                val fields = loaded.second
                form = fields
                val content = fields["message"].orEmpty()
                val text = if (target.blog) BlogText.read(content) else BlogText(content, false)
                val initial = EditorDraft(fields["subject"].orEmpty(), text.text,
                    fields[if (target.blog) "classid" else "typeid"].orEmpty(), fields["friend"].orEmpty(), text.source,
                    blogOptions.keys.filterTo(mutableSetOf()) { fields[it] != null })
                val local = withContext(storage) {
                    val file = draftFile(target)
                    try {
                        JSONObject(file.readFully().toString(Charsets.UTF_8))
                    } catch (_: java.io.FileNotFoundException) {
                        null
                    }
                }
                if (local != null) {
                    val category = local.optString("category")
                    pending = initial.copy(
                        visibility = EditorTarget.restoredVisibility(initial.visibility, local.optString("visibility")),
                        title = local.getString("title"),
                        body = local.getString("body"),
                        category = category.takeIf { value -> categories.any { it.first == value } } ?: initial.category,
                        source = local.optBoolean("source"),
                        blogOptions = blogOptions.keys.filterTo(mutableSetOf()) {
                            local.optBoolean(it, it in initial.blogOptions)
                        }
                    )
                }
                original = initial
                draft = initial
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "无法加载编辑器"
            } finally {
                busy = false
            }
        }
    }

    fun change(value: EditorDraft) {
        if (busy || saved != null || hasPending) return
        draft = value
        error = null
    }

    fun resolveDraft(target: EditorTarget, restore: Boolean) {
        if (restore) draft = pending ?: return
        else draft = original
        pending = null
        persist(target)
    }

    // 仅保存用户输入，不保存论坛令牌、密码、Cookie 或整份提交表单。
    fun persist(target: EditorTarget) {
        val data = draft ?: return
        if (hasPending || uid.isBlank()) return
        val file = draftFile(target)
        val remove = !dirty || saved != null
        writes.launch {
            try {
                if (remove) {
                    file.delete()
                    return@launch
                }
                val bytes = JSONObject().put("title", data.title).put("body", data.body)
                    .put("makefeed", "makefeed" in data.blogOptions).put("noreply", "noreply" in data.blogOptions)
                    .put("visibility", data.visibility).put("category", data.category)
                    .put("source", data.source).toString().toByteArray()
                val output = file.startWrite()
                try {
                    output.write(bytes)
                    file.finishWrite(output)
                } catch (e: java.io.IOException) {
                    file.failWrite(output)
                    throw e
                }
            } catch (_: java.io.IOException) {
                withContext(Dispatchers.Main) { error = "草稿保存失败，请检查本机剩余空间" }
            }
        }
    }

    fun attachImage(context: Context, uri: Uri) {
        val ticket = form?.uploadTicket
        val value = draft
        if (!canAttachImages || ticket == null || value == null ||
            busy || uploadingImage || hasPending || saved != null
        ) return
        uploadingImage = true
        uploadError = null
        val appContext = context.applicationContext
        val expectedUid = uid
        val expectedSession = session
        viewModelScope.launch {
            try {
                val uploaded = withContext(Dispatchers.IO) {
                    val prepared = ForumImageUploader.prepareImage(appContext, uri)
                    ForumImageUploader.uploadThreadAttachment(ticket, prepared)
                }
                check(expectedUid == GlobalData.currentUid && expectedSession == GlobalData.sessionGeneration) {
                    "账号已变化，请重新打开编辑器"
                }
                attachments = (attachments + uploaded).distinctBy { it.id }
                val latest = draft ?: value
                draft = latest.copy(body = appendUploadedImageCode(latest.body, uploaded.code))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                uploadError = e.message ?: "图片上传失败，请重试"
            } finally {
                uploadingImage = false
            }
        }
    }

    fun insertAttachmentCode(image: UploadedImage) {
        val latest = draft ?: return
        if (busy || uploadingImage || hasPending || saved != null) return
        draft = latest.copy(body = appendUploadedImageCode(latest.body, image.code))
        uploadError = null
    }

    fun removeAttachment(image: UploadedImage) {
        val latest = draft ?: return
        if (busy || uploadingImage || hasPending || saved != null) return
        attachments = attachments.filterNot { it.id == image.id }
        draft = latest.copy(body = removeUploadedImageCode(latest.body, image.code))
    }

    fun submit(target: EditorTarget) {
        val value = draft ?: return
        val fields = form ?: return
        if (busy || uploadingImage || hasPending || saved != null) return
        error = when {
            uid != GlobalData.currentUid || session != GlobalData.sessionGeneration -> "账号已变化，请重新打开编辑器"
            hasTitle && value.title.isBlank() -> "请输入标题"
            value.body.isBlank() -> "请输入正文"
            else -> null
        }
        if (error != null) return
        val attachmentFields = mergeAttachmentFormFields(attachments)
        persist(target)
        busy = true
        viewModelScope.launch {
            try {
                saved = withContext(Dispatchers.IO) {
                    target.validate(fields)
                    when {
                        target.blog -> {
                            check(visibilityOptions.any { it.first == value.visibility }) { "请选择可见范围" }
                            account.saveBlog(requireNotNull(blog), value.title, BlogText(value.body, value.source).html(),
                                value.category, value.visibility, blogOptions = value.blogOptions)
                            if (target.editing) "日志修改已提交" else "日志已提交"
                        }
                        target.editing -> forum.editPost(
                            target.fid,
                            target.tid,
                            target.pid,
                            value.title.takeIf { hasTitle },
                            value.body,
                            attachmentFields = attachmentFields,
                            loadedForm = fields
                        )
                        else -> forum.createThread(
                            target.fid,
                            value.title,
                            value.body,
                            value.category,
                            attachmentFields = attachmentFields,
                            loadedForm = fields
                        )
                    }
                }
                attachments = emptyList()
                persist(target)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (e is java.io.IOException) "提交结果未确认，请先核对论坛记录，避免重复提交" else e.message ?: "提交失败"
            } finally {
                busy = false
            }
        }
    }
}
