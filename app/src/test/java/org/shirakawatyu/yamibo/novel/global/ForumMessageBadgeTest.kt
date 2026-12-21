package org.shirakawatyu.yamibo.novel.global

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.YamiboSession

class ForumMessageBadgeTest {
    private val unread = """{"Variables":{"member_uid":"42","notice":{"newpm":"1","newprompt":"0"}}}"""
    private val post = "测试正文".repeat(1000)

    private fun response(
        json: String = unread,
        query: String = "module=forumindex&version=4",
        host: String = "bbs.yamibo.com",
        authenticated: Boolean = true,
        type: String = "application/json"
    ): Response {
        val request = Request.Builder().url("https://$host/api/mobile/index.php?$query")
        if (authenticated) request.header("Cookie", "${YamiboSession.AUTHENTICATION_COOKIE_NAME}=test")
        val network = Response.Builder().request(request.build()).protocol(Protocol.HTTP_1_1)
            .code(200).message("OK").build()
        return network.newBuilder().networkResponse(network)
            .body(json.toResponseBody(type.toMediaType())).build()
    }

    @Test
    fun onlyVerifiedForumVersionsUpdateBadge() {
        for (query in listOf("module=forumindex&version=4", "module=forumdisplay&version=4",
            "module=viewthread&version=1", "module=viewthread&version=4")) {
            response(query = query).use {
                assertEquals(true, it.forumMessageBadge("42"))
                assertEquals(unread, it.body!!.string())
            }
        }
        assertNull(response(query = "module=viewthread&version=2").forumMessageBadge("42"))
        assertNull(response(query = "module=myfavforum&version=3").forumMessageBadge("42"))
    }

    @Test
    fun readsLargeThreadWithoutConsumingBody() {
        val json = """{"Version":"4","Variables":{"notice":{"newpm":"0","newprompt":"2"},"member_uid":"42","postlist":["$post"]}}"""
        response(json).use {
            assertEquals(true, it.forumMessageBadge("42"))
            assertEquals(json, it.body!!.string())
        }
        val read = """{"Variables":{"member_uid":"42","notice":{"newpm":0,"newprompt":0},"postlist":["$post"]}}"""
        assertEquals(false, response(read).forumMessageBadge("42"))
        assertNull(response(read).forumMessageBadge("43"))
    }

    @Test
    fun ignoresIncompleteAndUnrelatedData() {
        assertNull(response("""{"Variables":{"member_uid":"42","notice":{"newpm":"0"}}}""").forumMessageBadge("42"))
        val error = unread.dropLast(1) + ""","Message":{"messageval":"error"}}"""
        assertNull(response(error).forumMessageBadge("42"))
        val nested = """{"Variables":{"member_uid":"42","postlist":[{"notice":{"newpm":1},"message":"$post"}]}}"""
        assertNull(response(nested).forumMessageBadge("42"))
        val late = """{"Variables":{"member_uid":"42","postlist":["$post"],"notice":{"newpm":1}}}"""
        assertNull(response(late).forumMessageBadge("42"))
    }

    @Test
    fun ignoresOtherAccountsAndNonForumResponses() {
        assertNull(response().forumMessageBadge("43"))
        assertNull(response().forumMessageBadge(""))
        assertNull(response(unread.replace("42", "0")).forumMessageBadge("0"))
        assertNull(response(authenticated = false).forumMessageBadge("42"))
        assertNull(response(host = "example.org").forumMessageBadge("42"))
        assertNull(response(type = "text/html").forumMessageBadge("42"))
    }

    @Test
    fun ignoresCacheRedirectAndFailedRequests() {
        val original = response()
        val network = original.networkResponse!!
        assertNull(original.newBuilder().networkResponse(null).cacheResponse(network).build().forumMessageBadge("42"))
        val unchanged = network.newBuilder().code(304).build()
        assertNull(original.newBuilder().networkResponse(unchanged).build().forumMessageBadge("42"))
        assertNull(original.newBuilder().priorResponse(network).build().forumMessageBadge("42"))
        assertNull(original.newBuilder().code(403).build().forumMessageBadge("42"))
    }
}
