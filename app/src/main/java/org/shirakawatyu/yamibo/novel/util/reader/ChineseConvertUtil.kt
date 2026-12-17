package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import android.util.LruCache
import com.zqc.opencc.android.lib.ChineseConverter
import com.zqc.opencc.android.lib.ConversionType

/**
 * 中文简繁转换工具。
 *
 * 简体模式仍然保持原来的语义：先 S2TWP，再 TW2SP。
 * 新增转换结果缓存，避免同一页在简体 / 繁体之间来回切换时反复跑 OpenCC。
 */
object ChineseConvertUtil {

    private const val MODE_SIMPLIFIED = 1
    private const val MODE_TRADITIONAL = 2

    // 单次 OpenCC 调用上限。超过此长度分块转换，避免超大拼接文本导致 native 库内部失败。
    private const val CHUNK_CHAR_LIMIT = 80_000

    private data class ConvertKey(
        val mode: Int,
        val text: String
    )

    private val convertCache = LruCache<ConvertKey, String>(4096)

    private fun needsConversion(text: String): Boolean =
        text.isNotBlank() && text.any { it.code > 0x7F }

    private fun convert(text: String, mode: Int, context: Context): String {
        if (!needsConversion(text)) return text

        val key = ConvertKey(mode = mode, text = text)
        convertCache.get(key)?.let { return it }

        val result = if (text.length <= CHUNK_CHAR_LIMIT) {
            convertOnce(text, mode, context)
        } else {
            convertChunked(text, mode, context)
        }

        convertCache.put(key, result)
        return result
    }

    /**
     * 批量简繁转换：对缓存未命中的单行条目按行合并后只调用一次 OpenCC native，
     * 并将每条转换结果写入 LruCache，避免反复创建/销毁 C++ 词典实例造成卡顿。
     */
    fun convertBatch(texts: Collection<String>, mode: Int, context: Context): Map<String, String> {
        if (texts.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>(texts.size)
        val pendingSingleLine = ArrayList<String>()
        val pendingMultiLine = ArrayList<String>()

        for (raw in texts) {
            if (result.containsKey(raw)) continue
            if (!needsConversion(raw)) {
                result[raw] = raw
                continue
            }
            val key = ConvertKey(mode = mode, text = raw)
            val cached = convertCache.get(key)
            if (cached != null) {
                result[raw] = cached
            } else if ('\n' in raw) {
                pendingMultiLine += raw
            } else {
                pendingSingleLine += raw
            }
        }

        if (pendingSingleLine.isNotEmpty()) {
            var start = 0
            while (start < pendingSingleLine.size) {
                var end = start
                var charCount = 0
                while (end < pendingSingleLine.size) {
                    val itemLen = pendingSingleLine[end].length + 1
                    if (end > start && charCount + itemLen > CHUNK_CHAR_LIMIT) break
                    charCount += itemLen
                    end++
                }
                val chunk = pendingSingleLine.subList(start, end)
                val joined = chunk.joinToString("\n")
                val converted = if (joined.length <= CHUNK_CHAR_LIMIT) {
                    convertOnce(joined, mode, context)
                } else {
                    convert(joined, mode, context)
                }
                val lines = converted.split('\n')
                if (lines.size == chunk.size) {
                    for (i in chunk.indices) {
                        val raw = chunk[i]
                        val mapped = lines[i]
                        convertCache.put(ConvertKey(mode = mode, text = raw), mapped)
                        result[raw] = mapped
                    }
                } else {
                    for (raw in chunk) {
                        result[raw] = convert(raw, mode, context)
                    }
                }
                start = end
            }
        }

        for (raw in pendingMultiLine) {
            result[raw] = convert(raw, mode, context)
        }
        return result
    }

    fun toTraditionalBatch(texts: Collection<String>, context: Context): Map<String, String> =
        convertBatch(texts, MODE_TRADITIONAL, context)

    fun toSimplifiedBatch(texts: Collection<String>, context: Context): Map<String, String> =
        convertBatch(texts, MODE_SIMPLIFIED, context)

    private fun convertOnce(text: String, mode: Int, context: Context): String {
        return try {
            when (mode) {
                MODE_SIMPLIFIED -> {
                    val tempTrad = ChineseConverter.convert(text, ConversionType.S2TWP, context)
                    ChineseConverter.convert(tempTrad, ConversionType.TW2SP, context)
                }
                MODE_TRADITIONAL -> {
                    ChineseConverter.convert(text, ConversionType.S2TWP, context)
                }
                else -> text
            }
        } catch (_: Exception) {
            text
        }
    }

    private fun convertChunked(text: String, mode: Int, context: Context): String {
        val sb = StringBuilder(text.length)
        var offset = 0
        while (offset < text.length) {
            val end = minOf(offset + CHUNK_CHAR_LIMIT, text.length)
            sb.append(convert(text.substring(offset, end), mode, context))
            offset = end
        }
        return sb.toString()
    }

    /**
     * 简体转繁体
     */
    fun toTraditional(text: String, context: Context): String {
        return convert(text, MODE_TRADITIONAL, context)
    }

    /**
     * 繁体转简体。
     * 注意：为了保持原逻辑，仍然执行 S2TWP -> TW2SP。
     */
    fun toSimplified(text: String, context: Context): String {
        return convert(text, MODE_SIMPLIFIED, context)
    }

    fun clearCache() {
        convertCache.evictAll()
    }
}
