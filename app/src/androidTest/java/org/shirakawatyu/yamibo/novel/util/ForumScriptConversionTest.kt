package org.shirakawatyu.yamibo.novel.util

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.shirakawatyu.yamibo.novel.util.reader.ChineseConvertUtil

@RunWith(AndroidJUnit4::class)
class ForumScriptConversionTest {
    @Test
    fun simplifiedPreservesAuthorVocabulary() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val simplified = "浏览相册、界面文字"
        val traditional = "瀏覽相冊、界面文字"
        val converted = ChineseConvertUtil.convertForumScriptBatch(
            listOf(simplified, traditional), traditional = false, context = context
        )
        assertEquals(simplified, converted[simplified])
        assertEquals(simplified, converted[traditional])
    }

    @Test
    fun traditionalChangesScriptWithoutReplacingAuthorVocabulary() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = "浏览相册、界面文字"
        val converted = ChineseConvertUtil.convertForumScriptBatch(listOf(source), true, context)
        assertEquals("瀏覽相冊、界面文字", converted[source])
    }
}
