package org.shirakawatyu.yamibo.novel.repository

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.parser.SignPageParser
import org.shirakawatyu.yamibo.novel.util.TodaySignStatus

class SignRepositoryTest {
    // 按 Kuri AccountFixtures.credits 的论坛流水结构构造，说明字段可能包含其他操作名。
    private fun row(name: String, date: String) = """
        <li class="cl"><p class="flex-box"><span>$name</span><span>对象 <span class="xi1">+2</span></span></p>
        <p class="flex-box"><span class="txt">天天打卡</span><span class="mtime">$date 08:30</span></p></li>
    """

    private fun page(number: Int, vararg entries: String) = """
        <ul>${entries.joinToString("")}</ul>
        <div class="pg"><strong>$number</strong><label><span title="共 7 页">/7 页</span></label></div>
    """

    private class Pages(vararg val pages: String) : SignPageApi {
        val urls = mutableListOf<String>()
        override suspend fun fetch(url: String, cacheControl: String): ResponseBody {
            urls += url
            return pages[urls.lastIndex].toResponseBody()
        }
    }

    @Test
    fun readsOnlyOperationNamesAndDeduplicatesDays() {
        val html = page(1, row("天天打卡", "2026-12-9"), row("签到", "2026-12-09"),
            row("附件下载", "2026-12-08"), row("簽到", "2026-12-07"))
        val result = SignPageParser.parseCredits(html, 1)
        assertEquals(setOf(20261209, 20261207), result.signedDates)
        assertEquals(20261207, result.oldestDate)
        assertTrue(result.hasMore)
    }

    @Test
    fun keepsPagingThroughFirstDayUntilAnOlderEntryAppears() = runBlocking {
        val api = Pages(
            page(1, row("天天打卡", "2026-01-13"), row("发表回复", "2026-01-01")),
            page(2, row("天天打卡", "2026-1-1"), row("附件下载", "2025-12-31"))
        )
        val result = SignRepository(api).signedDates(2026, 1).toList()
        assertEquals(listOf(setOf(20260113), setOf(20260101)), result)
        val url = "https://bbs.yamibo.com/home.php?mod=spacecp&ac=credit&op=log&mobile=2&page="
        assertEquals(listOf(url + 1, url + 2), api.urls)
    }

    @Test
    fun preservesFirstPageIfNextPageRequiresVerificationOrRepeats() = runBlocking {
        val first = page(1, row("天天打卡", "2026-12-10"))
        for (second in listOf("<html>请完成验证</html>", first)) {
            val api = Pages(first, second)
            val received = mutableListOf<Set<Int>>()
            val failure = runCatching { SignRepository(api).signedDates(2026, 12).toList(received) }
            assertTrue(failure.exceptionOrNull() is IllegalStateException)
            assertEquals(listOf(setOf(20261210)), received)
            assertEquals(2, api.urls.size)
        }
    }

    @Test
    fun invalidDateOrLoginPageCannotConfirmSignIn() {
        for (html in listOf(page(1, row("天天打卡", "2026-02-29")), "<html>请登录</html>")) {
            assertTrue(runCatching { SignPageParser.parseCredits(html, 1) }.isFailure)
        }
    }

    @Test
    fun singlePageHasNoMoreRequests() = runBlocking {
        val api = Pages("<ul>${row("天天打卡", "2024-2-29")}</ul>")
        assertEquals(listOf(setOf(20240229)), SignRepository(api).signedDates(2024, 2).toList())
    }
    @Test
    fun todayCreditLookupStopsAsSoonAsSignedTodayIsFound() = runBlocking {
        val api = Pages(page(1, row("天天打卡", "2026-12-24"), row("附件下载", "2026-12-23")))
        assertEquals(TodaySignStatus.SIGNED, SignRepository(api).getTodayStatusFromCredits(20261224))
        assertEquals(1, api.urls.size)
    }

    @Test
    fun todayCreditLookupChecksAllOfTodayBeforeConfirmingUnsigned() = runBlocking {
        val first = page(1, row("回复", "2026-12-24"))
        val older = page(2, row("天天打卡", "2026-12-23"))
        val api = Pages(first, older)
        assertEquals(TodaySignStatus.NOT_SIGNED, SignRepository(api).getTodayStatusFromCredits(20261224))
        assertEquals(2, api.urls.size)
        val signed = Pages(first, page(2, row("天天打卡", "2026-12-24")))
        assertEquals(TodaySignStatus.SIGNED, SignRepository(signed).getTodayStatusFromCredits(20261224))
        assertEquals(2, signed.urls.size)
    }

    @Test
    fun verificationMidwayCannotBeMistakenForAnUnsignedDay() = runBlocking {
        val api = Pages(page(1, row("回复", "2026-12-24")), "<html>请完成验证</html>")
        val status = org.shirakawatyu.yamibo.novel.util.resolveTodaySignStatus(TodaySignStatus.UNKNOWN) {
            SignRepository(api).getTodayStatusFromCredits(20261224)
        }
        assertEquals(TodaySignStatus.UNKNOWN, status)
    }

    @Test
    fun accountChangeDuringCreditLookupDoesNotPublishAnotherAccountStatus() = runBlocking {
        val api = Pages(page(1, row("天天打卡", "2026-12-24")))
        var checks = 0
        val status = SignRepository(api).getTodayStatusFromCredits(20261224) { ++checks == 1 }
        assertEquals(TodaySignStatus.UNKNOWN, status)
        assertEquals(1, api.urls.size)
    }

    @Test
    fun futureOnlyCreditRecordsDoNotProveUnsignedToday() = runBlocking {
        val api = Pages("<ul>${row("附件下载", "2026-12-25")}</ul>")
        assertEquals(TodaySignStatus.UNKNOWN, SignRepository(api).getTodayStatusFromCredits(20261224))
    }
    @Test
    fun emptyCreditNavigationDoesNotProveUnsigned() = runBlocking {
        val api = Pages("""<a href="home.php?mod=spacecp&ac=credit&op=log">积分流水</a>""")
        assertEquals(TodaySignStatus.UNKNOWN, SignRepository(api).getTodayStatusFromCredits(20261224))
    }
}
