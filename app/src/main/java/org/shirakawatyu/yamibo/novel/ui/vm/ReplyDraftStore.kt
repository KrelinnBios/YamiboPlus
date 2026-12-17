package org.shirakawatyu.yamibo.novel.ui.vm

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONArray
import com.alibaba.fastjson2.JSONObject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.global.GlobalData
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicLong

internal fun defaultDraftAccountKey(): String {
    val uid = GlobalData.currentUid.trim()
    return if (uid.matches(Regex("[1-9]\\d*"))) "uid:$uid" else "guest"
}

/**
 * 论坛回复草稿存储（内存 + 应用私有文件异步持久化）。
 *
 * 按账号、主题与引用楼层三维隔离；仅在确认发送成功（且未被新编辑覆盖）或用户主动丢弃时清空。
 * 不打印日志，不保存任何登录凭证。
 */
class ReplyDraftStore(
    private val accountKeyProvider: () -> String = ::defaultDraftAccountKey,
    private val storageFileProvider: () -> File? = {
        GlobalData.applicationContext?.let { File(it.filesDir, DEFAULT_FILE_NAME) }
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val saveDebounceMs: Long = DEFAULT_SAVE_DEBOUNCE_MS
) {
    private data class ReplyDraftKey(
        val accountKey: String,
        val threadId: String,
        val quotePostId: String
    )

    private data class DraftRecord(
        val text: String,
        val updatedAt: Long,
        val revision: Long
    )

    private data class DiskEntry(
        val key: ReplyDraftKey,
        val text: String,
        val updatedAt: Long
    )

    private val lock = Any()
    private val loadLock = Any()
    private val writeMutex = Mutex()
    private val drafts = LinkedHashMap<ReplyDraftKey, DraftRecord>()
    private val dirtyKeys = HashSet<ReplyDraftKey>()
    private val revisionCounter = AtomicLong(0L)
    @Volatile
    private var loadedFromDisk = false

    private val ioScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val saveSignals = Channel<Unit>(Channel.CONFLATED)

    init {
        ioScope.launch {
            for (signal in saveSignals) {
                if (saveDebounceMs > 0L) {
                    delay(saveDebounceMs)
                    while (saveSignals.tryReceive().isSuccess) {
                        // 合并连续输入期间的落盘信号。
                    }
                }
                writeSnapshotToDisk()
            }
        }
    }

    /** 后台预加载已有草稿，避免首次打开编辑器时在主线程读文件。 */
    fun preload() {
        ioScope.launch {
            ensureLoaded()
        }
    }

    fun get(threadId: String, quotePostId: String?): String {
        ensureLoaded()
        val key = keyOf(threadId, quotePostId)
        return synchronized(lock) { drafts[key]?.text.orEmpty() }
    }

    fun revision(threadId: String, quotePostId: String?): Long {
        ensureLoaded()
        val key = keyOf(threadId, quotePostId)
        return synchronized(lock) { drafts[key]?.revision ?: 0L }
    }

    fun update(threadId: String, quotePostId: String?, text: String): Long {
        val key = keyOf(threadId, quotePostId)
        val rev = synchronized(lock) {
            dirtyKeys.add(key)
            val nextRev = revisionCounter.incrementAndGet()
            if (text.isEmpty()) {
                drafts.remove(key)
            } else {
                drafts[key] = DraftRecord(
                    text = text,
                    updatedAt = System.currentTimeMillis(),
                    revision = nextRev
                )
            }
            nextRev
        }
        saveSignals.trySend(Unit)
        return rev
    }

    fun clear(threadId: String, quotePostId: String?) {
        val key = keyOf(threadId, quotePostId)
        val removed = synchronized(lock) {
            dirtyKeys.add(key)
            revisionCounter.incrementAndGet()
            drafts.remove(key) != null
        }
        if (removed || loadedFromDisk) {
            saveSignals.trySend(Unit)
        }
    }

    /**
     * 仅当发送完成时草稿版本未发生变化才清空，避免较晚返回的旧请求回调误删或覆盖新编辑内容。
     */
    fun clearIfRevisionMatches(
        threadId: String,
        quotePostId: String?,
        expectedRevision: Long
    ): Boolean {
        val key = keyOf(threadId, quotePostId)
        val cleared = synchronized(lock) {
            val current = drafts[key] ?: return@synchronized true
            if (current.revision != expectedRevision) {
                return@synchronized false
            }
            dirtyKeys.add(key)
            revisionCounter.incrementAndGet()
            drafts.remove(key)
            true
        }
        if (cleared) {
            saveSignals.trySend(Unit)
        }
        return cleared
    }

    /** 立即等待已加载状态与当前快照写盘完成（供单元测试或同步边界使用）。 */
    suspend fun flush() {
        withContext(ioDispatcher) {
            ensureLoaded()
            while (saveSignals.tryReceive().isSuccess) {
                // 清空待处理 debounce 信号。
            }
            writeSnapshotToDisk()
        }
    }

    private fun keyOf(threadId: String, quotePostId: String?): ReplyDraftKey {
        val account = accountKeyProvider().trim().ifEmpty { "guest" }
        return ReplyDraftKey(
            accountKey = account,
            threadId = threadId.trim(),
            quotePostId = quotePostId?.trim().orEmpty()
        )
    }

    private fun ensureLoaded() {
        if (loadedFromDisk) return
        synchronized(loadLock) {
            if (loadedFromDisk) return
            val entries = readDiskEntries()
            synchronized(lock) {
                for (entry in entries) {
                    if (entry.key in dirtyKeys) continue
                    if (entry.text.isEmpty()) continue
                    val nextRev = revisionCounter.incrementAndGet()
                    drafts[entry.key] = DraftRecord(
                        text = entry.text,
                        updatedAt = entry.updatedAt,
                        revision = nextRev
                    )
                }
            }
            loadedFromDisk = true
        }
    }

    private fun readDiskEntries(): List<DiskEntry> {
        val file = storageFileProvider() ?: return emptyList()
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@runCatching emptyList()
            val array = JSON.parseArray(raw) ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until array.size) {
                    val obj = array.getJSONObject(i) ?: continue
                    val account = obj.getString(KEY_ACCOUNT).orEmpty()
                    val threadId = obj.getString(KEY_THREAD_ID).orEmpty()
                    val quotePostId = obj.getString(KEY_QUOTE_POST_ID).orEmpty()
                    val text = obj.getString(KEY_TEXT).orEmpty()
                    val updatedAt = obj.getLongValue(KEY_UPDATED_AT)
                    if (account.isNotBlank() && threadId.isNotBlank() && text.isNotEmpty()) {
                        add(
                            DiskEntry(
                                key = ReplyDraftKey(account, threadId, quotePostId),
                                text = text,
                                updatedAt = updatedAt
                            )
                        )
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    private suspend fun writeSnapshotToDisk() {
        val file = storageFileProvider() ?: return
        writeMutex.withLock {
            ensureLoaded()
            val snapshot = synchronized(lock) {
                drafts.entries
                    .map { (key, record) ->
                        DiskEntry(key = key, text = record.text, updatedAt = record.updatedAt)
                    }
                    .sortedByDescending { it.updatedAt }
                    .take(MAX_PERSISTED_DRAFTS)
            }
            val jsonArray = JSONArray().apply {
                for (entry in snapshot) {
                    add(
                        JSONObject().apply {
                            put(KEY_ACCOUNT, entry.key.accountKey)
                            put(KEY_THREAD_ID, entry.key.threadId)
                            put(KEY_QUOTE_POST_ID, entry.key.quotePostId)
                            put(KEY_TEXT, entry.text)
                            put(KEY_UPDATED_AT, entry.updatedAt)
                        }
                    )
                }
            }
            runCatching {
                file.parentFile?.mkdirs()
                val tmpFile = File(file.parentFile, "${file.name}.tmp")
                tmpFile.writeText(jsonArray.toJSONString(), Charsets.UTF_8)
                runCatching {
                    Files.move(
                        tmpFile.toPath(),
                        file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                }.recoverCatching {
                    if (!tmpFile.renameTo(file)) {
                        file.writeText(jsonArray.toJSONString(), Charsets.UTF_8)
                        tmpFile.delete()
                    }
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_FILE_NAME = "reply_drafts.json"
        private const val DEFAULT_SAVE_DEBOUNCE_MS = 250L
        private const val MAX_PERSISTED_DRAFTS = 100
        private const val KEY_ACCOUNT = "a"
        private const val KEY_THREAD_ID = "t"
        private const val KEY_QUOTE_POST_ID = "q"
        private const val KEY_TEXT = "c"
        private const val KEY_UPDATED_AT = "u"

        val shared: ReplyDraftStore by lazy { ReplyDraftStore() }
    }
}
