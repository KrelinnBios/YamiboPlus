package org.shirakawatyu.yamibo.novel.repository

import org.junit.Assert.*
import org.junit.Test

class LoginFormTest {
    private val repository = SpaceAccountRepository()
    private val url = SpaceAccountRepository.LOGIN_URL
    private val html = """
        <form action="search.php"><input name="srchtxt"></form>
        <form method="post" action="member.php?mod=logging&amp;action=login">
            <input type="hidden" name="formhash" value="test-token">
            <input name="username">
            <input name="password" type="password">
            <select name="questionid"><option value="0">无</option><option value="2">问题二</option></select>
            <input name="answer">
        </form>
    """

    @Test fun loadsOnlyForumLoginAndReadsActualQuestionChoices() {
        val form = repository.parseLoginForm(html, url)
        assertEquals(url, form.action)
        assertEquals("test-token", form["formhash"])
        assertEquals(listOf("0" to "无", "2" to "问题二"), form.choices["questionid"])
    }

    @Test fun rejectsChallengesMissingInputsAndUnexpectedDestinations() {
        listOf(
            html.replace("password", "other"),
            html.replace("member.php", "https://example.org/member.php"),
            html.replace("member.php", "http://bbs.yamibo.com/member.php"),
            html.replace("action=login", "action=logout"),
            html.replace("answer", "seccodeverify"),
            "<div id='messagetext'>请稍后再试</div>"
        ).forEach { sample ->
            assertTrue(runCatching { repository.parseLoginForm(sample, url) }.isFailure)
        }
    }
}
