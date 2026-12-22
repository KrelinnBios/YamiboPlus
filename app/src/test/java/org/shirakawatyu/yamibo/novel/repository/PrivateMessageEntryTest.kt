package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.bean.space.SpacePageKind
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.parser.SpaceAccountParser
import org.shirakawatyu.yamibo.novel.parser.SpaceDesktopParser
import org.shirakawatyu.yamibo.novel.util.PrivateMessageLinks
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import retrofit2.Retrofit

class PrivateMessageEntryTest {
    private val root = "https://bbs.yamibo.com/home.php?"
    private val popup = root + "mod=spacecp&ac=pm&touid=88"
    private val direct = root + "mod=space&do=pm&subop=view&touid=88&mobile=no"

    private fun repository(response: (String) -> String): SpaceRepository {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(response(request.url.toString()).toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build()
            .create(SpaceApi::class.java)
        return SpaceRepository(api, listCache = SpaceListPageCache(), accountKeyProvider = { "test" })
    }

    private fun profile(link: String) = """
        <div id="uhd"><h2 class="mt">Peer<span>(UID: 88)</span></h2>
        <a href="$link">Private message</a></div>
    """.trimIndent()

    private fun history(uid: String = "88") = """
        <div class="tbmu"><div class="xw1"><a href="space-uid-$uid.html">Peer</a></div></div>
        <div id="pm_ul">
          <dl id="pmlist_46"><dd class="ptm"><a class="xw1" href="space-uid-$uid.html">Peer</a><br>
          Existing conversation<br><span class="xg1">2026-12-20 10:00</span></dd></dl>
        </div>
        <form id="pmform" action="home.php?mod=spacecp&ac=pm&op=send&pmid=9">
          <input name="topmuid" value="$uid"><input name="formhash" value="test">
        </form>
    """.trimIndent()

    @Test fun profileAndExistingMessageListOpenIdenticalLatestConversation() = runBlocking {
        val profile = SpaceAccountParser.parseUserSpaceProfile(profile(popup), "88")
        val list = """
          <div class="pml"><dl id="pmlist_9"><dd class="pm_c">
            <a href="space-uid-88.html">Peer</a><br>Existing conversation<br>
            <a href="home.php?mod=space&do=pm&subop=view&touid=88#last">Reply</a>
          </dd></dl></div>
        """
        val row = SpaceDesktopParser.parseListPage(SpacePageKind.PRIVATE_MESSAGE, list)
            .items.single() as SpaceListItem.PrivateMessage
        assertEquals(direct, profile.pmUrl)
        assertEquals(direct, row.url)
        val seen = mutableListOf<String>()
        val repo = repository { seen += it; history() }
        val fromProfile = repo.getPrivateMessageConversation(requireNotNull(profile.pmUrl))
        val fromList = repo.getPrivateMessageConversation(row.url)
        val fromLegacyProfile = repo.getPrivateMessageConversation(popup)
        assertEquals(fromList, fromProfile)
        assertEquals(fromList, fromLegacyProfile)
        assertEquals("Peer", fromProfile.title)
        assertEquals("Existing conversation", fromProfile.messages.single().content)
        assertEquals(listOf(direct, direct, direct), seen)
        assertEquals(YamiboPostLinkUtil.nativeSpaceRoute(direct), YamiboPostLinkUtil.nativeSpaceRoute(popup))
    }

    @Test fun genuinelyNewConversationUsesActualForumProvidedMobileForm() = runBlocking {
        val seen = mutableListOf<String>()
        val repo = repository { url ->
            seen += url
            if (url.endsWith("mobile=no")) """
                <div class="tbmu"><div class="xw1"><a href="space-uid-88.html">Peer</a></div></div>
            """ else """
                <div class="header"><h2>Peer</h2></div><div class="msgbox"></div>
                <form id="pmform" action="home.php?mod=spacecp&ac=pm&op=send&pmid=0">
                    <input name="touid" value="88"><input name="formhash" value="verified">
                </form>
            """
        }
        val conversation = repo.getPrivateMessageConversation(popup)
        assertEquals("88", conversation.touid)
        assertEquals("Peer", conversation.title)
        assertEquals("verified", conversation.formHash)
        assertTrue(conversation.messages.isEmpty())
        assertEquals(listOf(direct, direct.replace("mobile=no","mobile=2")), seen)
    }

    @Test fun unrelatedPopupAndMismatchedPeerCannotBecomeAnEmptyChat() = runBlocking {
        val popupResponse = repository { """<form id="pmform_88"><input name="touid" value="88"></form>""" }
        assertTrue(runCatching { popupResponse.getPrivateMessageConversation(popup) }.isFailure)
        val otherPeer = repository { history("99") }
        assertTrue(runCatching { otherPeer.getPrivateMessageConversation(direct) }.isFailure)
        val wrongOrigin = repository { error("Should not request an external URL") }
        assertTrue(runCatching { wrongOrigin.getPrivateMessageConversation("https://example.org/home.php?mod=space&do=pm&subop=view&touid=88") }.isFailure)
    }

    @Test fun normalizationPreservesActualPageAndRejectsWrongPeerOrWriteAction() {
        assertEquals(direct.replace("&mobile=no","&page=2&mobile=no"),
            PrivateMessageLinks.normalize(direct + "&page=2", "88").toString())
        assertNull(PrivateMessageLinks.normalize(popup, "99"))
        assertNull(PrivateMessageLinks.normalize(popup + "&op=delete"))
        assertNull(PrivateMessageLinks.normalize(popup + "&touid=99"))
        assertNull(SpaceAccountParser.parseUserSpaceProfile(profile(popup.replace("88","99")),"88").pmUrl)
    }
}
