package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import com.zqc.opencc.android.lib.ChineseConverter
import com.zqc.opencc.android.lib.ConversionType
import java.util.Collections

/**
 * 中文简繁转换工具。
 *
 * 简体模式仍然保持原来的语义：先 S2TWP，再 TW2SP。
 * 新增转换结果缓存，避免同一页在简体 / 繁体之间来回切换时反复跑 OpenCC。
 */
object ChineseConvertUtil {

    private const val MODE_SIMPLIFIED = 1
    private const val MODE_TRADITIONAL = 2
    private const val MODE_SIMPLIFIED_SCRIPT_ONLY = 3
    private const val MODE_TRADITIONAL_SCRIPT_ONLY = 4

    // 单次 OpenCC 调用上限。超过此长度分块转换，避免超大拼接文本导致 native 库内部失败。
    private const val CHUNK_CHAR_LIMIT = 80_000
    // 记录分隔符几乎不会出现在网页/帖子正文中，可把多行文本也合并进同一批 OpenCC 调用。
    private const val BATCH_DELIMITER = '\u001E'

    private data class ConvertKey(
        val mode: Int,
        val text: String
    )

    private const val MAX_CACHE_ENTRIES = 4096
    private val convertCache: MutableMap<ConvertKey, String> = Collections.synchronizedMap(
        object : LinkedHashMap<ConvertKey, String>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ConvertKey, String>): Boolean =
                size > MAX_CACHE_ENTRIES
        }
    )

    private fun needsConversion(text: String): Boolean =
        text.isNotBlank() && text.any { it.code > 0x7F }

    private fun convert(text: String, mode: Int, context: Context): String {
        if (!needsConversion(text)) return text

        val key = ConvertKey(mode = mode, text = text)
        convertCache[key]?.let { return it }

        val result = if (text.length <= CHUNK_CHAR_LIMIT) {
            convertOnce(text, mode, context)
        } else {
            convertChunked(text, mode, context)
        }

        convertCache[key] = result
        return result
    }

    /**
     * 批量简繁转换：对缓存未命中、且不含分隔符的文本（含多行正文）合并分块后一次调用 OpenCC，
     * 并将每条结果写入 LRU 缓存，避免单页反复加载/销毁 C++ 词典实例造成数秒卡顿。
     */
    fun convertBatch(
        texts: Collection<String>,
        mode: Int,
        context: Context,
        converter: (String, Int, Context) -> String = ::convertOnce
    ): Map<String, String> = convertBatchPure(texts, mode) { joined, m ->
        converter(joined, m, context)
    }

    internal fun convertBatchPure(
        texts: Collection<String>,
        mode: Int,
        converter: (String, Int) -> String
    ): Map<String, String> {
        if (texts.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>(texts.size)
        val pendingBatch = ArrayList<String>()
        val pendingIndividual = ArrayList<String>()

        for (raw in texts) {
            if (result.containsKey(raw)) continue
            if (!needsConversion(raw)) {
                result[raw] = raw
                continue
            }
            val key = ConvertKey(mode = mode, text = raw)
            val cached = convertCache[key]
            if (cached != null) {
                result[raw] = cached
            } else if (BATCH_DELIMITER in raw || raw.length > CHUNK_CHAR_LIMIT) {
                pendingIndividual += raw
            } else {
                pendingBatch += raw
            }
        }

        if (pendingBatch.isNotEmpty()) {
            var start = 0
            while (start < pendingBatch.size) {
                var end = start
                var charCount = 0
                while (end < pendingBatch.size) {
                    val itemLen = pendingBatch[end].length + 1
                    if (end > start && charCount + itemLen > CHUNK_CHAR_LIMIT) break
                    charCount += itemLen
                    end++
                }
                val chunk = pendingBatch.subList(start, end)
                val joined = chunk.joinToString(BATCH_DELIMITER.toString())
                val converted = converter(joined, mode)
                val lines = converted.split(BATCH_DELIMITER)
                if (lines.size == chunk.size) {
                    for (i in chunk.indices) {
                        val raw = chunk[i]
                        val mapped = lines[i]
                        convertCache[ConvertKey(mode = mode, text = raw)] = mapped
                        result[raw] = mapped
                    }
                } else {
                    for (raw in chunk) {
                        val mapped = converter(raw, mode)
                        convertCache[ConvertKey(mode = mode, text = raw)] = mapped
                        result[raw] = mapped
                    }
                }
                start = end
            }
        }

        for (raw in pendingIndividual) {
            val mapped = if (raw.length <= CHUNK_CHAR_LIMIT) {
                converter(raw, mode).also {
                    convertCache[ConvertKey(mode = mode, text = raw)] = it
                }
            } else {
                val sb = StringBuilder(raw.length)
                var offset = 0
                while (offset < raw.length) {
                    val end = minOf(offset + CHUNK_CHAR_LIMIT, raw.length)
                    sb.append(converter(raw.substring(offset, end), mode))
                    offset = end
                }
                sb.toString().also {
                    convertCache[ConvertKey(mode = mode, text = raw)] = it
                }
            }
            result[raw] = mapped
        }
        return result
    }

    fun toTraditionalBatch(texts: Collection<String>, context: Context): Map<String, String> =
        convertBatch(texts, MODE_TRADITIONAL, context)

    fun toSimplifiedBatch(texts: Collection<String>, context: Context): Map<String, String> =
        convertBatch(texts, MODE_SIMPLIFIED, context)

    /**
     * Forum posts retain the author's vocabulary. The reader's regional phrase conversion
     * is intentionally not used for forum detail.
     */
    fun convertForumScriptBatch(
        texts: Collection<String>,
        traditional: Boolean,
        context: Context
    ): Map<String, String> = convertBatch(
        texts,
        if (traditional) MODE_TRADITIONAL_SCRIPT_ONLY else MODE_SIMPLIFIED_SCRIPT_ONLY,
        context
    )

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
                MODE_SIMPLIFIED_SCRIPT_ONLY -> ChineseConverter.convert(text, ConversionType.T2S, context)
                MODE_TRADITIONAL_SCRIPT_ONLY -> ChineseConverter.convert(text, ConversionType.S2T, context)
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
        convertCache.clear()
    }
}
