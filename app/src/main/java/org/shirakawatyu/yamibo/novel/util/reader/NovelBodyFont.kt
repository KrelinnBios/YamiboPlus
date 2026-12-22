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
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

internal data class NovelFontDownload(
    val filename: String, val url: String, val size: Long, val sha256: String,
    val archiveEntry: String? = null, val fontSize: Long = size, val fontSha256: String = sha256
)

internal enum class NovelBodyFont(val id: Int, val label: String, val download: NovelFontDownload? = null) {
    // System first, then display name. Persisted IDs are independent from the display order.
    SYSTEM(0, "系统默认"),
    SOURCE_HAN_SANS(9, "思源黑体", NovelFontDownload("SourceHanSansCN-Regular.otf",
        "https://raw.githubusercontent.com/adobe-fonts/source-han-sans/2.005R/SubsetOTF/CN/SourceHanSansCN-Regular.otf",
        8429224, "e2bc8a2e7f37474b774fff8db758681ece40bb6947a90d571bce9dd60671a8e4")),
    SERIF(2, "思源宋体", NovelFontDownload("SourceHanSerifCN-Regular.otf",
        "https://raw.githubusercontent.com/adobe-fonts/source-han-serif/2.003R/SubsetOTF/CN/SourceHanSerifCN-Regular.otf",
        11626108, "3754ea669c530e2473354f8f6d9f79680a44d7e26ec7d00eeabee4a7e0753c5d")),
    ROUNDED(8, "文渊圆体", NovelFontDownload("WenYuanRoundedSC-Regular.otf",
        "https://raw.githubusercontent.com/takushun-wu/WenYuanFonts/v1.110/otf/WenYuanRoundedSC-Regular.otf",
        12781460, "ab4084c54b524a4b06120a95eb0a2d623f82ea7b3f5a9206c689ab8393c2a13b")),
    WENKAI(3, "霞鹜文楷", NovelFontDownload("LXGWWenKaiGBScreen.ttf",
        "https://github.com/lxgw/LxgwWenKai-Screen/releases/download/v1.530/LXGWWenKaiGBScreen.ttf",
        26456786, "0df4009ac9dce6eb3b8cb4c4e90de67bb9745e8992a255c03a58dd5fe3f1e503")),
    FANGSONG(10, "朱雀仿宋", NovelFontDownload("ZhuqueFangsong-Regular.ttf",
        "https://github.com/TrionesType/zhuque/releases/download/v0.212/ZhuqueFangsong-v0.212.zip",
        5743932, "bb8b661a7643d2296a72d9d10530a00949419c4e527fb61783f73c2ba1a8c062",
        archiveEntry = "ZhuqueFangsong-Regular.ttf", fontSize = 8824084,
        fontSha256 = "558c62730844fe54ba220146ed62f859d4e2880188d92d985f8921c6e3743bc4"));

    @Volatile private var cachedTypeface: Typeface? = null

    private fun localFile(context: Context): File? = download?.let {
        File(File(context.filesDir, "novel-fonts"), "${it.sha256.take(12)}-${it.filename}")
    }

    fun isAvailable(context: Context): Boolean = this == SYSTEM ||
        localFile(context)?.let { it.isFile && it.length() == download?.fontSize } == true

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
            Typeface.Builder(file).setFallback(if (this == SERIF || this == FANGSONG) "serif" else "sans-serif").build()?.let { return it }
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
                    if (source.archiveEntry == null) {
                        val loaded = createTypeface(temporary)
                        if (!temporary.renameTo(destination)) throw IOException("Cannot save font")
                        cachedTypeface = loaded
                    } else {
                        val extracted = File.createTempFile("font-", ".part", dir)
                        try {
                            temporary.inputStream().buffered().use { input ->
                                extracted.outputStream().buffered().use { output ->
                                    extractVerifiedFont(input, output, source)
                                }
                            }
                            coroutineContext.ensureActive()
                            val loaded = createTypeface(extracted)
                            if (!extracted.renameTo(destination)) throw IOException("Cannot save font")
                            cachedTypeface = loaded
                        } finally {
                            extracted.delete()
                        }
                    }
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

// The only supported archive layout is the exact pinned, single-file manufacturer release.
// Never extract archive paths to disk: write only the verified font to the caller's private file.
internal suspend fun extractVerifiedFont(input: InputStream, output: OutputStream, source: NovelFontDownload) {
    ZipInputStream(input).use { zip ->
        val entry = zip.nextEntry ?: throw IOException("Empty font archive")
        if (entry.isDirectory || entry.name != source.archiveEntry) throw IOException("Unexpected font archive entry")
        copyVerifiedFont(zip, output, source.copy(size = source.fontSize, sha256 = source.fontSha256)) {}
        if (zip.nextEntry != null) throw IOException("Unexpected extra font archive entry")
    }
}
