package org.shirakawatyu.yamibo.novel.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualSignWebViewSessionTest {
    private val url = "https://bbs.yamibo.com/plugin.php?id=zqlj_sign&mobile=2"
    private val auth = YamiboSession.AUTHENTICATION_COOKIE_NAME
    private val salt = auth.removeSuffix("_auth") + "_saltkey"

    @Test
    fun firstPartyCookiesAreWrittenSeparately() {
        assertEquals(
            listOf("$salt=fakeSalt; Path=/; Secure; HttpOnly", "$auth=fakeAuth; Path=/; Secure; HttpOnly"),
            YamiboSession.manualSignWebViewCookies(url, "", "unrelated=foo; $auth=fakeAuth; $salt=fakeSalt")
        )
    }

    @Test
    fun preservesExistingSessionAndRejectsUnrelatedDestinations() {
        assertTrue(YamiboSession.manualSignWebViewCookies(url, "$auth=existing", "$auth=fakeAuth").isEmpty())
        assertTrue(YamiboSession.manualSignWebViewCookies(url, "", "$auth=deleted").isEmpty())
        assertTrue(YamiboSession.manualSignWebViewCookies(url, "", "$auth=fake,header").isEmpty())
        listOf(
            "http://bbs.yamibo.com/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com:8443/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com/member.php?mod=logging",
            "https://example.org/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com/plugin.php?id=zqlj_sign&id=other"
        ).forEach {
            assertTrue(YamiboSession.manualSignWebViewCookies(it, "", "$auth=fakeAuth").isEmpty())
        }
    }
}
