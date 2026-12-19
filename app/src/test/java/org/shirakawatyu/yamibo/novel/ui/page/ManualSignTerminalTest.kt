package org.shirakawatyu.yamibo.novel.ui.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManualSignTerminalTest {
    private val official = "https://bbs.yamibo.com/plugin.php?id=zqlj_sign&mobile=2"
    private val duplicate = """
        <div class="jump_c">
          <p>您今天已经打过卡了，请勿重复操作！</p>
          <p><a href="javascript:history.back()">[ 点击这里返回上一页 ]</a></p>
        </div>
    """.trimIndent()

    @Test
    fun officialTerminalResultsReturn() {
        assertEquals(ManualSignTerminal.ALREADY_SIGNED, manualSignTerminal(official, duplicate))
        assertEquals(
            ManualSignTerminal.SIGNED,
            manualSignTerminal(official + "&sign=123", "<div id='messagetext'><p>打卡成功！</p></div>")
        )
        assertEquals(
            ManualSignTerminal.ALREADY_SIGNED,
            manualSignTerminal(official, "<div class='signbtn'><button>今日已打卡</button></div>")
        )
    }

    @Test
    fun successNoticeCanIncludeFormattingRewardsAndReturnLink() {
        val returnLink = """<a href="javascript:history.back()">[ 点击这里返回上一页 ]</a>"""
        for (message in listOf(
            "<strong>打卡成功！</strong>获得积分 +2",
            "恭喜您，签到成功。<br>获得积分 +2",
            "您已成功打卡！",
            "簽到成功，獲得積分 +2"
        )) {
            val html = """<div class="jump_c"><p>$message</p><p>$returnLink</p></div>"""
            assertEquals(message, ManualSignTerminal.SIGNED, manualSignTerminal(official, html))
        }
        assertEquals(
            ManualSignTerminal.SIGNED,
            manualSignTerminal(official, """<div class="jump_c"><b>打卡成功</b><br>$returnLink</div>""")
        )
    }

    @Test
    fun bareSuccessWithReturnLinkRequiresCreditConfirmation() {
        val html = duplicate.replace("您今天已经打过卡了，请勿重复操作！", "成功！")
        assertEquals(ManualSignTerminal.CHECK_CREDITS, manualSignTerminal(official, html))
        assertNull(manualSignTerminal(official, "<div class='jump_c'>成功</div>"))
        assertNull(manualSignTerminal(official, "<form id='challenge-form'></form>$html"))
    }

    @Test
    fun unrelatedAndAmbiguousRoutesDoNotReturn() {
        listOf(
            "http://bbs.yamibo.com/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com.evil.test/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com:444/plugin.php?id=zqlj_sign",
            "https://stranger@bbs.yamibo.com/plugin.php?id=zqlj_sign",
            "https://bbs.yamibo.com/member.php?mod=logging&id=zqlj_sign",
            "$official&id=other_plugin",
            "https://bbs.yamibo.com/plugin.php?other=zqlj_sign"
        ).forEach { assertNull(it, manualSignTerminal(it, duplicate)) }
    }

    @Test
    fun irrelevantTextAndVerificationDoNotReturn() {
        listOf(
            "<p>您今天已经打过卡了，请勿重复操作！</p>",
            "<div id='tblist'>$duplicate</div>",
            "<div hidden>$duplicate</div>",
            "<div id='messagetext'><p>请先登录。</p></div>",
            "<div class='showmessage'>人机验证成功</div>",
            "<div class='jump_c'><p>验证成功！</p><a>点击返回</a></div>",
            "<div class='jump_c'><p>打卡成功后可领取积分</p></div>",
            "<div class='jump_c'><p>上次打卡成功！</p><a>点击返回</a></div>",
            "<div class='jump_c'><p>打卡失败</p><a>打卡成功</a></div>",
            "<form id='challenge-form'></form>$duplicate",
            "<form><input type='password'></form>$duplicate",
            "<div class='signbtn'><button>我要打卡</button></div>$duplicate",
            "<div id='messagetext'>上次打卡成功</div>"
        ).forEach { assertNull(it, manualSignTerminal(official, it)) }
    }
}
