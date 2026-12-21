package org.shirakawatyu.yamibo.novel.network

import okhttp3.ResponseBody
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers

interface ProfileApi {
    @GET("/api/mobile/index.php?module=profile&version=4")
    suspend fun getUserProfile(@Header("Cache-Control") cacheControl: String? = null): ResponseBody

    @Headers("Cache-Control: no-cache, no-store")
    @GET("/home.php?mod=space&do=profile&mycenter=1&mobile=2")
    suspend fun getUserProfileHtml(): ResponseBody
}
