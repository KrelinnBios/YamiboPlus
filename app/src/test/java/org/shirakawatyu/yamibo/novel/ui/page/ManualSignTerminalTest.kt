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
            "<form id='challenge-form'></form>$duplicate",
            "<form><input type='password'></form>$duplicate",
            "<div class='signbtn'><button>我要打卡</button></div>$duplicate",
            "<div id='messagetext'>上次打卡成功</div>"
        ).forEach { assertNull(it, manualSignTerminal(official, it)) }
    }
}
