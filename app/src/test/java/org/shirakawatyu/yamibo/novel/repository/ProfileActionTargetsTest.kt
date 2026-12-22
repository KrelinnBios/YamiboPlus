package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListRequest
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser
import org.shirakawatyu.yamibo.novel.util.FriendActionLinks
import retrofit2.Retrofit

class ProfileActionTargetsTest {
    private val uid = "509957"
    private val origin = "https://bbs.yamibo.com/"

    @Test fun otherUsersThreadsRepliesBlogsAndRecordsRetainUid() = runBlocking {
        val seen = mutableListOf<okhttp3.HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            seen += request.url
            val fixture = when(request.url.queryParameter("do")) {
                "thread" -> """<div class="tl"><table><tbody><tr><th><a href="thread-1-1-1.html">Thread</a></th></tr></tbody></table></div>"""
                "blog" -> """<div class="xld"><dl class="bbda"><dt><a href="blog-$uid-1.html">Blog</a></dt><dd><a href="space-uid-$uid.html">Peer</a></dd></dl></div>"""
                "doing" -> """<div class="xld xlda"><dl id="dl1"><dd class="ptm xs2"><a href="space-uid-$uid.html">Peer</a><span>Doing</span></dd></dl></div>"""
                else -> error("Unexpected page")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(fixture.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl(origin).client(client).build().create(SpaceApi::class.java)
        val repo = SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "fixture" })
        repo.getList(SpaceListRequest(SpacePageKind.USER_THREAD, uid = uid), 1)
        repo.getList(SpaceListRequest(SpacePageKind.USER_THREAD, uid = uid, type = "reply"), 1)
        repo.getList(SpaceListRequest(SpacePageKind.BLOG, uid = uid, view = "me"), 1)
        repo.getList(SpaceListRequest(SpacePageKind.DOING, uid = uid, view = "me"), 1)
        assertEquals(listOf("thread","thread","blog","doing"), seen.map { it.queryParameter("do") })
        assertEquals(listOf(null,"reply",null,null), seen.map { it.queryParameter("type")?.takeIf(String::isNotBlank) })
        assertTrue(seen.all { it.queryParameter("uid") == uid && it.queryParameter("view") == "me" })
    }

    @Test fun mobileProfileOnlyAcceptsCorrectFriendTarget() {
        val html = """
            <div class="userinfo"><div class="name">Peer</div>
            <ul class="myinfo_list"><li>UID<span>$uid</span></li></ul>
            <a href="https://evil.example/home.php?mod=spacecp&ac=friend&op=add&uid=$uid">Bad</a>
            <a href="home.php?mod=spacecp&ac=friend&op=add&uid=999">Other</a>
            <a href="home.php?mod=spacecp&ac=friend&op=add&uid=$uid">Add</a>
            <a href="home.php?mod=spacecp&ac=friend&op=ignore&uid=$uid">Remove</a>
            </div>
        """.trimIndent()
        val profile = SpaceAccountParser.parseUserSpaceProfile(html, uid)
        assertEquals(FriendActionLinks.formUrl(uid,"add"),profile.befriendUrl)
        assertEquals(FriendActionLinks.formUrl(uid,"ignore"),profile.removeFriendUrl)
        assertNull(FriendActionLinks.peer(origin+"home.php?mod=spacecp&ac=friend&op=add&uid=$uid&uid=999","add"))
    }

    @Test fun addAndRemoveUseActualServerFormForSelectedUser() = runBlocking {
        val posts = mutableListOf<Pair<String,List<Pair<String,String>>>>()
        val repo = SpaceAccountRepository(
            fetchHtml = { url, _ ->
                assertEquals(uid, url.toHttpUrl().queryParameter("uid"))
                val action = url.toHttpUrl().queryParameter("op").orEmpty()
                """
                    <form action="home.php?mod=spacecp&ac=friend&op=$action&uid=$uid" method="post">
                      <input name="formhash" value="fixture_token">
                    </form>
                """.trimIndent() to url
            },
            submitForm = { action, fields, _ ->
                posts += action to fields
                """<root reload="1"/>""" to action
            }
        )
        repo.addFriend(FriendActionLinks.formUrl(uid,"add"))
        repo.removeFriend(uid)
        assertEquals(listOf("add","ignore"), posts.map { it.first.toHttpUrl().queryParameter("op") })
        assertTrue(posts.all { it.first.toHttpUrl().queryParameter("uid") == uid })
        assertEquals("true",posts[0].second.toMap()["addsubmit"])
        assertEquals("true",posts[1].second.toMap()["friendsubmit"])
        assertTrue(posts.all { it.second.toMap()["formhash"] == "fixture_token" })
    }

    @Test fun rejectsMismatchedOrInvalidFriendFormBeforeSubmitting() = runBlocking {
        var submitted = false
        val repo = SpaceAccountRepository(
            fetchHtml = { url, _ ->
                """<form method="post" action="home.php?mod=spacecp&ac=friend&op=add&uid=999">
                   <input name="formhash" value="fixture"></form>""" to url
            },
            submitForm = { action, _, _ -> submitted = true; """<root reload="1"/>""" to action }
        )
        assertTrue(runCatching { repo.addFriend(FriendActionLinks.formUrl(uid,"add")) }.isFailure)
        assertFalse(submitted)
    }
}
