package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

internal data class NovelFontDownload(val filename: String, val url: String, val size: Long, val sha256: String)

internal enum class NovelBodyFont(val id: Int, val label: String, val download: NovelFontDownload? = null) {
    // System first, then display name. Persisted IDs are independent from the display order.
    SYSTEM(0, "系统默认"),
    ROUNDED(8, "975 圆体", NovelFontDownload("LXGW975YuanSC-400W.ttf",
        "https://github.com/lxgw/975Yuan/releases/download/26.07.26/LXGW975YuanSC-400W.ttf",
        14525950, "d14f5a453a221525f0db4887412712cbc03a84d0dc44ce2d22d51d1c136ed9a1")),
    SOURCE_HAN_SANS(9, "思源黑体", NovelFontDownload("SourceHanSansCN-Regular.otf",
        "https://raw.githubusercontent.com/adobe-fonts/source-han-sans/2.005R/SubsetOTF/CN/SourceHanSansCN-Regular.otf",
        8429224, "e2bc8a2e7f37474b774fff8db758681ece40bb6947a90d571bce9dd60671a8e4")),
    SERIF(2, "思源宋体", NovelFontDownload("SourceHanSerifCN-Regular.otf",
        "https://raw.githubusercontent.com/adobe-fonts/source-han-serif/2.003R/SubsetOTF/CN/SourceHanSerifCN-Regular.otf",
        11626108, "3754ea669c530e2473354f8f6d9f79680a44d7e26ec7d00eeabee4a7e0753c5d")),
    WENKAI(3, "霞鹜文楷", NovelFontDownload("LXGWWenKaiGBScreen.ttf",
        "https://github.com/lxgw/LxgwWenKai-Screen/releases/download/v1.530/LXGWWenKaiGBScreen.ttf",
        26456786, "0df4009ac9dce6eb3b8cb4c4e90de67bb9745e8992a255c03a58dd5fe3f1e503"));

    @Volatile private var cachedTypeface: Typeface? = null

    private fun localFile(context: Context): File? = download?.let {
        File(File(context.filesDir, "novel-fonts"), "${it.sha256.take(12)}-${it.filename}")
    }

    fun isAvailable(context: Context): Boolean = this == SYSTEM ||
        localFile(context)?.let { it.isFile && it.length() == download?.size } == true

    fun typeface(context: Context): Typeface {
        if (this == SYSTEM) return Typeface.DEFAULT
        if (!isAvailable(context)) return Typeface.DEFAULT
        return cachedTypeface ?: synchronized(this) {
            cachedTypeface ?: runCatching { createTypeface(requireNotNull(localFile(context))) }
                .getOrNull()?.also { cachedTypeface = it } ?: Typeface.DEFAULT
        }
    }

    private fun createTypeface(file: File): Typeface {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Typeface.Builder(file).setFallback(if (this == SERIF) "serif" else "sans-serif").build()?.let { return it }
        }
        return Typeface.createFromFile(file)
    }

    // Downloads are initiated only by an explicit selection. Use a private persistent directory,
    // not cacheDir, so automatic cache cleaning never removes downloaded reading fonts.
    suspend fun ensureDownloaded(context: Context, onProgress: suspend (Int) -> Unit) =
        withContext(Dispatchers.IO) {
            val source = download ?: return@withContext
            downloadLock.withLock {
                if (isAvailable(context)) return@withLock
                val destination = requireNotNull(localFile(context))
                val dir = requireNotNull(destination.parentFile)
                if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create font directory")
                val temporary = File.createTempFile("font-", ".part", dir)
                try {
                    val request = Request.Builder().url(source.url).header("Accept-Encoding", "identity").build()
                    client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful || !response.request.url.isHttps) throw IOException("Font download failed")
                        val body = response.body ?: throw IOException("Empty font response")
                        temporary.outputStream().buffered().use { output ->
                            copyVerifiedFont(body.byteStream(), output, source, onProgress)
                        }
                    }
                    coroutineContext.ensureActive()
                    val loaded = createTypeface(temporary)
                    if (!temporary.renameTo(destination)) throw IOException("Cannot save font")
                    cachedTypeface = loaded
                } finally {
                    temporary.delete()
                }
            }
        }

    companion object {
        private val downloadLock = Mutex()
        private val client by lazy {
            OkHttpClient.Builder()
                .followSslRedirects(false)
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.MINUTES)
                .build()
        }
        fun fromId(id: Int) = when (id) {
            6 -> SOURCE_HAN_SANS
            7 -> SERIF
            else -> entries.firstOrNull { it.id == id } ?: SYSTEM
        }
    }
}

// Stream and verify the exact pinned release bytes before permitting a font to become selectable.
internal suspend fun copyVerifiedFont(
    input: InputStream, output: OutputStream, source: NovelFontDownload, onProgress: suspend (Int) -> Unit
) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    var lastProgress = -1
    while (true) {
        coroutineContext.ensureActive()
        val read = input.read(buffer)
        if (read < 0) break
        if (read == 0) continue
        total += read
        if (total > source.size) throw IOException("Font exceeds expected size")
        digest.update(buffer, 0, read)
        output.write(buffer, 0, read)
        val progress = (total * 100 / source.size).toInt().coerceAtMost(99)
        if (progress != lastProgress) {
            lastProgress = progress
            onProgress(progress)
        }
    }
    val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    if (total != source.size || actual != source.sha256) throw IOException("Font integrity check failed")
    onProgress(100)
}
