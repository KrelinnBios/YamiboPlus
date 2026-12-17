package org.shirakawatyu.yamibo.novel.ui.page

import org.junit.Assert.assertEquals
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import org.shirakawatyu.yamibo.novel.util.reader.ReaderReturnBridge
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.repository.SignRepository
import org.shirakawatyu.yamibo.novel.util.favorite.FavoriteUtil

class ForumActionUrlsTest {
    @Test fun userFacingActionsDefaultToMobileWithoutChangingNativeFormRequests() {
        val desktop = SpaceAccountRepository.LOGIN_URL
        assertEquals(true, desktop.endsWith("mobile=no"))
        assertEquals(true, ForumActionUrls.desktopThread("21").endsWith("mobile=no"))
        listOf(
            ForumActionUrls.thread("21"), ForumActionUrls.topicAdmin("30", "21"),
            SignRepository.MANUAL_SIGN_URL, ReaderReturnBridge.forceMobileTemplate(desktop),
            ReaderReturnBridge.forceMobileTemplate(ForumActionUrls.newThread("30")),
            ReaderReturnBridge.forceMobileTemplate(ForumActionUrls.edit("21", "30", "7")),
            ReaderReturnBridge.forceMobileTemplate("https://bbs.yamibo.com/home.php?mod=spacecp&ac=blog&mobile=no")
        ).forEach { assertEquals(it, true, it.endsWith("mobile=2")) }
    }

    @Test fun externalClicksDoNotResolveEmbeddedForumUrlsOrModifySignedUrls() {
        listOf(
            "https://notyamibo.com/thread-31-1-1.html?mobile=no&x=a%2Bb#post",
            "https://example.org/?do=blog&return=https://bbs.yamibo.com/home.php?mod=space&do=pm&touid=6",
            "https://bbs.yamibo.com.example.org/?mobile=no#anchor",
            "https://example.org/?next=https://bbs.yamibo.com/thread-55-1-1.html&sig=1+2%2F%3D#x",
            "https://bbs.yamibo.com@example.org/?mobile=no",
            "//example.org/path?x=%252F&mobile=no#title"
        ).forEach { url ->
            assertEquals(url, true, YamiboPostLinkUtil.isExternalLink(url))
            assertEquals(url, null, YamiboPostLinkUtil.extractThreadId(url))
            assertEquals(url, null, YamiboPostLinkUtil.nativeSpaceRoute(url))
            assertEquals(url, ReaderReturnBridge.forceMobileTemplate(url))
        }
        assertEquals(false, YamiboPostLinkUtil.isExternalLink("forum.php?mod=viewthread&tid=21"))
        assertEquals(false, YamiboPostLinkUtil.isExternalLink(ForumActionUrls.thread("21")))
    }

    @Test fun verificationOnlyConvertsTheOriginalAppRequest() {
        val url = "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=21&page=2&ppp=20&mobile=no#pid7"
        assertEquals(url.replace("mobile=no", "mobile=2"), ReaderReturnBridge.verificationLink(url, url))
        listOf(
            url.replace("page=2", "page=3"),
            "https://bbs.yamibo.com/member.php?mod=logging&action=login&mobile=no&token=a+b%23#end",
            "https://bbs.yamibo.com/verify?mobile=no&signature=a%2Bb%2F#anchor"
        ).forEach { assertEquals(it, ReaderReturnBridge.verificationLink(url, it)) }
        listOf("sig=abc", "mobile=2", "key=a%2Fb", "token=a+b", "challenge=xyz").forEach { param ->
            val signed = url.replace("#pid7", "&$param#pid7")
            assertEquals(signed, ReaderReturnBridge.forceMobileTemplate(signed))
        }
    }

    @Test
    fun nativeThreadCanBeReopenedFromItsStoredHistoryKey() {
        val url = ForumActionUrls.thread("572320")
        val key = FavoriteUtil.normalizeUrl(url)
        assertEquals("forum.php?mod=viewthread&tid=572320", key)
        assertEquals("572320", YamiboPostLinkUtil.extractThreadId(key))
    }

    @Test
    fun buildsAuthenticatedForumActionUrls() {
        assertEquals(
            "https://bbs.yamibo.com/forum.php?mod=post&action=reply&fid=30&tid=572320&repquote=41559541&page=2&mobile=no",
            ForumActionUrls.reply("572320", "30", "41559541", 2)
        )
        assertEquals(
            "https://bbs.yamibo.com/forum.php?mod=misc&action=postreview&tid=572320&pid=41559541&mobile=no",
            ForumActionUrls.comment("572320", "41559541")
        )
        assertEquals(
            "https://bbs.yamibo.com/forum.php?mod=misc&action=rate&tid=572320&pid=41559541&mobile=no",
            ForumActionUrls.rate("572320", "41559541")
        )
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=space&uid=10086&do=blog&view=me&mobile=no",
            ForumActionUrls.userSpace("10086", "blog")
        )
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=space&uid=10086&do=doing&view=me&mobile=no",
            ForumActionUrls.userSpace("10086", "doing")
        )
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=spacecp&ac=credit&op=log&mobile=no",
            ForumActionUrls.creditLog
        )
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=space&do=pm&page=1&mobile=no",
            ForumActionUrls.messages
        )
        assertEquals(
            "https://bbs.yamibo.com/home.php?mod=space&do=notice&mobile=no",
            ForumActionUrls.reminders
        )
        assertEquals(ForumActionUrls.messages, ForumActionUrls.messageCenter(hasNewPrompt = false))
        assertEquals(ForumActionUrls.reminders, ForumActionUrls.messageCenter(hasNewPrompt = true))
    }
}
