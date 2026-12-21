package org.shirakawatyu.yamibo.novel.util.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadPageExtractorTest {
    @Test
    fun extractorSupportsObservedMobileThreadStructure() {
        val script = ThreadPageExtractor.SCRIPT

        assertTrue(script.contains(".plc[id^=\"pid\"]"))
        assertTrue(script.contains(".view_tit"))
        assertTrue(script.contains(".authi .mtit .y"))
        assertTrue(script.contains(".authi .mtime"))
        val authorpostonIndex = script.indexOf("""'em[id^="authorposton"]'""")
        val fallbackIndex = script.indexOf("""'.authi em:not(.authicn):not([id^="authicon"])'""")
        assertTrue(authorpostonIndex >= 0 && fallbackIndex > authorpostonIndex)
        assertTrue(script.contains(".txtlist .mtit em"))
        assertTrue(script.contains(".page option"))
        assertTrue(script.contains("[id^=\"ratelog_\"], form#poll"))
        assertTrue(script.contains("breadcrumbForumLinks"))
        assertTrue(script.contains("(?:typeid|filter)"))
        assertTrue(script.contains("forum-(\\d+)"))
        assertFalse(script.contains("document.documentElement.outerHTML"))
    }

    @Test
    fun browserEngineOnlyAllowsHttpsYamiboHosts() {
        assertTrue(
            YamiboBrowserEngine.isAllowedForumUrl(
                "https://bbs.yamibo.com/forum.php?mod=viewthread&tid=1"
            )
        )
        assertTrue(YamiboBrowserEngine.isAllowedForumUrl("https://m.yamibo.com/thread-1-1-1.html"))
        assertFalse(YamiboBrowserEngine.isAllowedForumUrl("http://bbs.yamibo.com/"))
        assertFalse(YamiboBrowserEngine.isAllowedForumUrl("https://yamibo.com.example.com/"))
        assertFalse(YamiboBrowserEngine.isAllowedForumUrl("https://example.com/"))
    }
}
