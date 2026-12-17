package org.shirakawatyu.yamibo.novel.util.forum

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import com.alibaba.fastjson2.JSON
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class UploadTicket(
    val uid: String,
    val hash: String
)

data class PreparedImage(
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String
)

data class UploadedImage(
    val id: String,
    val code: String,
    val formFields: Map<String, String>,
    val url: String = ""
)

object ForumImageUploader {
    private const val ORIGIN = "https://bbs.yamibo.com"
    private const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    private const val MAX_LONGEST_SIDE = 4096

    private val ticketRegex = Regex(
        """uid["']?\s*:\s*["']?(\d+)["']?\s*,\s*["']?hash["']?\s*:\s*["']([0-9a-zA-Z]+)["']"""
    )
    private val uploadErrorReasons = mapOf(
        1 to "不支持这种图片格式",
        2 to "图片太大，论坛不接受",
        3 to "图片超过了当前用户组的限制",
        4 to "不支持这种图片格式",
        5 to "图片太大，论坛不接受",
        6 to "今日可上传附件数量已达上限",
        7 to "只能上传图片文件",
        8 to "论坛未能保存该图片",
        9 to "论坛未收到图片数据",
        10 to "论坛拒绝了这次上传",
        11 to "今日可上传附件大小已达上限",
        12 to "文件名包含敏感词",
        13 to "图片分辨率过高"
    )

    fun parseUploadTicket(html: String): UploadTicket =
        ticketRegex.find(html)?.let { match ->
            UploadTicket(uid = match.groupValues[1], hash = match.groupValues[2])
        } ?: throw IllegalStateException("当前账号或版块暂不支持上传图片")

    fun parseAttachmentUploadResponse(raw: String): UploadedImage {
        val parts = Jsoup.parse(raw).text().substringAfter("DISCUZUPLOAD", "").split('|')
        val status = parts.getOrNull(2)?.toIntOrNull() ?: throw IllegalStateException("图片上传失败")
        val aid = parts.getOrNull(3).orEmpty().trim()
        if (status != 0 || (aid.toLongOrNull() ?: 0L) <= 0L) {
            throw IllegalStateException(uploadErrorReasons[status] ?: "图片上传失败")
        }
        return UploadedImage(
            id = aid,
            code = "[attachimg]$aid[/attachimg]",
            formFields = mapOf("attachnew[$aid][description]" to "")
        )
    }

    fun parseAlbumUploadResponse(raw: String): UploadedImage {
        val jsonStart = raw.indexOf('{')
        if (jsonStart < 0) throw IllegalStateException("相册图片上传失败")
        val obj = runCatching { JSON.parseObject(raw.substring(jsonStart)) }
            .getOrElse { throw IllegalStateException("相册图片上传失败", it) }
        val picId = obj.getString("picid").orEmpty().trim()
        if ((picId.toLongOrNull() ?: 0L) <= 0L) {
            throw IllegalStateException("论坛未能保存这张图片")
        }
        val rawUrl = obj.getString("bigimg").orEmpty().ifBlank { obj.getString("url").orEmpty() }.trim()
        val url = when {
            rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true) -> rawUrl
            rawUrl.isNotBlank() -> "$ORIGIN/${rawUrl.removePrefix("./").removePrefix("/")}"
            else -> ""
        }
        val escapedUrl = url.replace("&", "&amp;").replace("\"", "")
        return UploadedImage(
            id = picId,
            code = "<img src=\"$escapedUrl\">",
            formFields = mapOf("picids[$picId]" to picId),
            url = url
        )
    }

    /** 兼容 minSdk 24 的图片压缩与 EXIF 剥离；GIF 原样保留并校验大小。 */
    fun prepareImage(context: Context, uri: Uri): PreparedImage {
        val resolver = context.contentResolver
        if (resolver.getType(uri) == "image/gif") {
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IOException("无法读取图片文件")
            if (bytes.size > MAX_IMAGE_BYTES) {
                throw IOException("动图大小不能超过 5 MB")
            }
            return PreparedImage(bytes = bytes, fileName = "image.gif", mimeType = "image/gif")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri)
            ?: throw IOException("无法读取图片信息")
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        val rawLongest = maxOf(bounds.outWidth, bounds.outHeight)
        if (rawLongest <= 0) throw IOException("无法识别图片尺寸")

        var inSampleSize = 1
        while (rawLongest / inSampleSize > MAX_LONGEST_SIDE) {
            inSampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: throw IOException("图片解码失败")

        val scaled = scaleDownIfNeeded(decoded)
        if (scaled !== decoded) decoded.recycle()

        return try {
            var quality = 92
            var bytes = encodeJpeg(scaled, quality)
            while (bytes.size > MAX_IMAGE_BYTES && quality > 40) {
                quality -= 12
                bytes = encodeJpeg(scaled, quality)
            }
            if (bytes.size > MAX_IMAGE_BYTES) {
                throw IOException("图片压缩后仍超过 5 MB，论坛不接受")
            }
            PreparedImage(bytes = bytes, fileName = "image.jpg", mimeType = "image/jpeg")
        } finally {
            scaled.recycle()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= MAX_LONGEST_SIDE) return bitmap
        val ratio = MAX_LONGEST_SIDE.toFloat() / longest
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun encodeJpeg(source: Bitmap, quality: Int): ByteArray {
        val output = ByteArrayOutputStream()
        if (!source.hasAlpha()) {
            source.compress(Bitmap.CompressFormat.JPEG, quality, output)
            return output.toByteArray()
        }
        val flattened = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(flattened)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(source, 0f, 0f, null)
            flattened.compress(Bitmap.CompressFormat.JPEG, quality, output)
            return output.toByteArray()
        } finally {
            flattened.recycle()
        }
    }

    fun fetchTicket(formPageUrl: String): UploadTicket {
        val (html, _) = DiscuzFormClient.fetchDesktopHtml(formPageUrl)
        return parseUploadTicket(html)
    }

    fun uploadThreadAttachment(ticket: UploadTicket, image: PreparedImage): UploadedImage {
        val url = "$ORIGIN/misc.php?mod=swfupload&operation=upload&type=image&inajax=yes&infloat=yes&simple=2"
        val raw = uploadMultipart(url, ticket, image)
        return parseAttachmentUploadResponse(raw)
    }

    fun uploadAlbumPicture(ticket: UploadTicket, image: PreparedImage): UploadedImage {
        val url = "$ORIGIN/misc.php?mod=swfupload&action=swfupload&operation=album"
        val raw = uploadMultipart(url, ticket, image)
        return parseAlbumUploadResponse(raw)
    }

    private fun uploadMultipart(
        url: String,
        ticket: UploadTicket,
        image: PreparedImage
    ): String {
        val cookie = YamiboSession.desktopCookie(YamiboSession.cookieFor(url))
        check(ticket.uid == GlobalData.currentUid && YamiboSession.hasAuthenticationCookie(cookie)) {
            "论坛登录已变化，请重新打开编辑器"
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("uid", ticket.uid)
            .addFormDataPart("hash", ticket.hash)
            .addFormDataPart(
                "Filedata",
                image.fileName,
                image.bytes.toRequestBody(image.mimeType.toMediaType())
            )
            .build()
        val request = Request.Builder()
            .url(url)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", DiscuzFormClient.DESKTOP_UA)
            .header("Referer", "$ORIGIN/")
            .apply { if (cookie.isNotBlank()) header("Cookie", cookie) }
            .post(body)
            .build()
        val uploadClient = YamiboRetrofit.okHttpClient.newBuilder()
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        return uploadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("图片上传请求失败：HTTP ${response.code}")
            }
            DiscuzFormClient.storeDesktopSafeCookies(response.request.url.toString(), response.headers("Set-Cookie"))
            response.body?.string().orEmpty()
        }
    }
}
