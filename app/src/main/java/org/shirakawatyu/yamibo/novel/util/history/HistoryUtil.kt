package org.shirakawatyu.yamibo.novel.util.history

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.shirakawatyu.yamibo.novel.bean.HistoryEntry
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.AppErrorLog
import org.shirakawatyu.yamibo.novel.util.favorite.FavoriteUtil
import java.io.IOException

object HistoryUtil {
    private const val MAX_HISTORY_COUNT = 1000
    private val validPostId = Regex("[1-9]\\d*")
    private val key = stringPreferencesKey("yamibo_history")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    private val writeMutex = Mutex()
    private var historyMap: LinkedHashMap<String, HistoryEntry>? = null

    private val _historyFlow = MutableStateFlow<List<HistoryEntry>>(emptyList())
    private var historyFlowInitialized = false

    fun getHistoryFlow(): Flow<List<HistoryEntry>> {
        if (!historyFlowInitialized) {
            historyFlowInitialized = true
            ioScope.launch {
                writeMutex.withLock {
                    if (getHistoryMapSuspend() == null) historyFlowInitialized = false
                    emitCurrentHistory()
                }
            }
        }
        return _historyFlow
    }

    private fun emitCurrentHistory() {
        historyMap?.let {
            _historyFlow.value = it.values.toList().sortedByDescending { it.timestamp }
        }
    }

    suspend fun addOrUpdateHistory(url: String, title: String, author: String, section: String) {
        if (!url.startsWith("http") || url == "about:blank" || url.contains("error", ignoreCase = true)) return
        val normalizedUrl = FavoriteUtil.normalizeUrl(url)
        writeMutex.withLock {
            val map = getHistoryMapSuspend() ?: return
            // 漫画、小说和网页也会刷新同一条历史，保留原生帖子的阅读位置。
            val previous = map.remove(normalizedUrl)
            map[normalizedUrl] = HistoryEntry(
                url = normalizedUrl,
                title = title,
                author = author,
                section = section,
                timestamp = System.currentTimeMillis(),
                lastPage = previous?.lastPage ?: 1,
                lastPostId = previous?.lastPostId.orEmpty()
            )

            while (map.size > MAX_HISTORY_COUNT) {
                val oldestKey = map.keys.first()
                map.remove(oldestKey)
            }

            emitCurrentHistory()
            scheduleSave()
        }
    }

    internal suspend fun getEntry(url: String): HistoryEntry? = writeMutex.withLock {
        getHistoryMapSuspend()?.get(FavoriteUtil.normalizeUrl(url))
    }

    internal suspend fun saveThreadPosition(url: String, page: Int, postId: String) {
        if (page < 1 || !validPostId.matches(postId)) return
        val key = FavoriteUtil.normalizeUrl(url)
        writeMutex.withLock {
            val map = getHistoryMapSuspend() ?: return
            // 异步保存不得重新创建已被用户删除的历史。
            val entry = map[key] ?: return
            if (entry.lastPage == page && entry.lastPostId == postId) return
            map[key] = entry.copy(lastPage = page, lastPostId = postId)
            emitCurrentHistory()
            scheduleSave()
        }
    }

    suspend fun clearHistory() {
        writeMutex.withLock {
            saveJob?.cancel()
            historyMap = LinkedHashMap()
            _historyFlow.value = emptyList()
            try {
                GlobalData.dataStore?.edit { it[key] = "{}" }
            } catch (e: IOException) {
                AppErrorLog.record("清空浏览历史失败：${e.message}")
                scheduleSave()
            }
        }
    }

    suspend fun deleteEntry(url: String) {
        val normalizedUrl = FavoriteUtil.normalizeUrl(url)
        writeMutex.withLock {
            val map = getHistoryMapSuspend() ?: return
            map.remove(normalizedUrl)
            emitCurrentHistory()
            scheduleSave()
        }
    }

    suspend fun batchDelete(urls: List<String>) {
        writeMutex.withLock {
            val map = getHistoryMapSuspend() ?: return
            urls.forEach { map.remove(FavoriteUtil.normalizeUrl(it)) }
            emitCurrentHistory()
            scheduleSave()
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(1500L)
            writeMutex.withLock {
                historyMap?.let {
                    val data = JSON.toJSONString(it)
                    try {
                        GlobalData.dataStore?.edit { preferences -> preferences[key] = data }
                    } catch (e: IOException) {
                        AppErrorLog.record("保存浏览历史失败：${e.message}")
                    }
                }
            }
        }
    }

    internal fun jsonToHashMap(text: String): LinkedHashMap<String, HistoryEntry> {
        val map = LinkedHashMap<String, HistoryEntry>()
        try {
            val jsonObject: JSONObject = JSON.parseObject(text)
            jsonObject.values.forEach {
                val obj = it as JSONObject
                val rawUrl = obj.getString("url") ?: ""
                val entry = HistoryEntry(
                    url = rawUrl,
                    title = obj.getString("title") ?: "",
                    author = obj.getString("author") ?: "",
                    section = obj.getString("section") ?: "",
                    timestamp = obj.getLongValue("timestamp"),
                    lastPage = obj.getString("lastPage")?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    lastPostId = obj.getString("lastPostId")?.takeIf(validPostId::matches).orEmpty()
                )
                map[entry.url] = entry
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map
    }

    // 仅在 writeMutex 内访问。连续滚动时复用内存中的历史，避免反复解析整份 JSON。
    private suspend fun getHistoryMapSuspend(): LinkedHashMap<String, HistoryEntry>? =
        historyMap ?: withContext(Dispatchers.IO) {
            val store = GlobalData.dataStore ?: return@withContext null
            try {
                val data = store.data.firstOrNull()?.get(key)
                data?.let(::jsonToHashMap) ?: LinkedHashMap()
            } catch (e: IOException) {
                // 读取失败不能挡住看帖，也不能把原始历史当作空数据覆盖。
                AppErrorLog.record("读取浏览历史失败：${e.message}")
                null
            }
        }.also { historyMap = it }

    fun isThreadUrl(url: String?): Boolean {
        if (url == null) return false
        return (url.contains("mod=viewthread") && url.contains("tid=")) ||
                Regex("thread-(\\d+)-").containsMatchIn(url)
    }
}
