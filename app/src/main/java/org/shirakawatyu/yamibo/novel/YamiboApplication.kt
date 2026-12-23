package org.shirakawatyu.yamibo.novel

import android.app.Application
import android.content.Context
import android.os.Looper
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.brotli.BrotliInterceptor
import org.shirakawatyu.yamibo.novel.constant.RequestConfig
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.ui.vm.ReplyDraftStore
import org.shirakawatyu.yamibo.novel.util.network.ForumImageSessionPolicy
import org.shirakawatyu.yamibo.novel.util.network.ForumAvatarStaticUrlMapper
import org.shirakawatyu.yamibo.novel.util.network.ForumProtectedImageCacheScopeInterceptor
import org.shirakawatyu.yamibo.novel.util.network.NetworkPreWarmer
import org.shirakawatyu.yamibo.novel.util.PageJsScripts
import org.shirakawatyu.yamibo.novel.util.CacheMaintenance
import org.shirakawatyu.yamibo.novel.util.CrashHandler
import org.shirakawatyu.yamibo.novel.util.SettingsUtil
import org.shirakawatyu.yamibo.novel.util.WebViewPool
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager
import java.io.File

class YamiboApplication : Application(), ImageLoaderFactory {

    companion object {
        lateinit var application: Application
            private set
        lateinit var globalCacheDir: File
            private set
        var systemUserAgent: String = ""

        private const val UA_PREFS = "yamibo_ua_cache"
        private const val UA_KEY = "webview_ua"

        fun updateWebViewUserAgent(context: Context, userAgent: String?) {
            val cleaned = userAgent?.trim().orEmpty()
            if (cleaned.isBlank() || cleaned.contains("Dalvik", ignoreCase = true)) return
            if (systemUserAgent == cleaned) return
            systemUserAgent = cleaned
            context.applicationContext
                .getSharedPreferences(UA_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(UA_KEY, cleaned)
                .apply()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun onCreate() {
        super.onCreate()
        CrashHandler.install(this)
        application = this
        globalCacheDir = applicationContext.cacheDir

        GlobalData.applicationContext = applicationContext
        GlobalData.dataStore = applicationContext.dataStore
        ReplyDraftStore.shared.preload()
        ForumBlocklistManager.initialize()

        try {
            PageJsScripts.copyLinkIconSvg = applicationContext.assets
                .open("icons/link-45deg.svg")
                .bufferedReader()
                .use { it.readText() }
        } catch (_: Exception) {
        }

        SettingsUtil.getAutoClearCacheMode { isEnabled ->
            GlobalData.isAutoClearCacheEnabled.value = isEnabled
            if (isEnabled) {
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { CacheMaintenance.runIfDue(this@YamiboApplication) }
                }
            }
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                globalCacheDir.listFiles { _, name -> name.startsWith("coil_trash_") }?.forEach {
                    it.deleteRecursively()
                }
                org.shirakawatyu.yamibo.novel.util.AppUpdateManager.clearCompletedUpdateCache(this@YamiboApplication)
            } catch (_: Exception) {
                // 忽略极端情况下的文件占用异常
            }
        }

        WebViewPool.init(this)

        // 绝不使用 Dalvik JVM UA，避免 Cloudflare WAF 403/405 拦截移动端接口。
        val cachedUa = getSharedPreferences(UA_PREFS, Context.MODE_PRIVATE)
            .getString(UA_KEY, null)
            ?.takeIf { it.isNotBlank() && !it.contains("Dalvik", ignoreCase = true) }
        systemUserAgent = cachedUa ?: RequestConfig.UA
        Looper.myQueue().addIdleHandler {
            CoroutineScope(Dispatchers.IO).launch {
                NetworkPreWarmer.warmUp()
            }
            false
        }
    }

    override fun newImageLoader(): ImageLoader {
        val coilDefaultClient by lazy {
            YamiboRetrofit.configureCoilClient(
                base = YamiboRetrofit.okHttpClient,
                maxRequestsPerHost = 20,
                extraInterceptors = listOf(BrotliInterceptor)
            )
        }

        // Keep small public-avatar requests from queueing behind large reader images,
        // while limiting the burst against the forum's avatar endpoint.
        val coilAvatarClient by lazy {
            YamiboRetrofit.configureCoilClient(
                base = YamiboRetrofit.okHttpClient,
                maxRequestsPerHost = 6,
                extraInterceptors = listOf(BrotliInterceptor)
            )
        }

        val coilThreadClient by lazy {
            YamiboRetrofit.configureCoilClient(
                base = YamiboRetrofit.threadOkHttpClient,
                maxRequestsPerHost = 8,
                extraInterceptors = listOf(BrotliInterceptor)
            )
        }

        return ImageLoader.Builder(this)
            .components {
                add(ForumAvatarStaticUrlMapper())
                add(ForumProtectedImageCacheScopeInterceptor())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(File(globalCacheDir, "coil_image_cache"))
                    .maxSizeBytes(512L * 1024 * 1024)
                    .build()
            }
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .callFactory { request ->
                val url = request.url.toString()
                when {
                    ForumImageSessionPolicy.isForumAvatarUrl(request.url) -> coilAvatarClient.newCall(request)
                    url.contains("attachment/forum", ignoreCase = true) -> coilThreadClient.newCall(request)
                    else -> coilDefaultClient.newCall(request)
                }
            }
            .crossfade(false)
            .build()
    }
}
