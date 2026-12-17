package org.shirakawatyu.yamibo.novel.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.reader.ChineseConvertUtil

class LanguageModeUtilTest {
    @Test
    fun normalizesKnownLanguageModes() {
        assertEquals(LanguageModeUtil.SIMPLIFIED, LanguageModeUtil.normalize("zh-hans"))
        assertEquals(LanguageModeUtil.SIMPLIFIED, LanguageModeUtil.normalize("zh-Hans"))
        assertEquals(LanguageModeUtil.TRADITIONAL, LanguageModeUtil.normalize("zh-Hant"))
        assertEquals(LanguageModeUtil.TRADITIONAL, LanguageModeUtil.normalize("zh-tw"))
        assertEquals(LanguageModeUtil.TRADITIONAL, LanguageModeUtil.normalize("繁體中文"))
        assertEquals(LanguageModeUtil.SIMPLIFIED, LanguageModeUtil.normalize("unknown"))
    }

    @Test
    fun buildsAcceptLanguageFromMode() {
        assertTrue(LanguageModeUtil.acceptLanguageHeader(LanguageModeUtil.SIMPLIFIED).startsWith("zh-Hans,zh-CN;q=0.9,"))
        assertTrue(LanguageModeUtil.acceptLanguageHeader(LanguageModeUtil.TRADITIONAL).startsWith("zh-Hant,zh-TW;q=0.9,"))
    }

    @Test
    fun mapsReaderTranslationModeFromGlobalLanguage() {
        assertEquals(1, LanguageModeUtil.readerTranslationMode(LanguageModeUtil.SIMPLIFIED))
        assertEquals(2, LanguageModeUtil.readerTranslationMode(LanguageModeUtil.TRADITIONAL))
    }

    @Test
    fun languageJsCanForceForumSwitchWithoutDroppingHash() {
        val js = PageJsScripts.getLanguageSetJs(LanguageModeUtil.SIMPLIFIED, forceForumSwitch = true)

        assertTrue(js.contains("var forceForumSwitch = true;"))
        assertTrue(js.contains("baseUrl + oldHash"))
        assertTrue(js.contains("history.replaceState(null, document.title, restoreUrl);"))
    }

    @Test
    fun languageJsControlsDesktopOpenCcPluginState() {
        val simplifiedJs = PageJsScripts.getLanguageSetJs(LanguageModeUtil.SIMPLIFIED, forceForumSwitch = true)
        val traditionalJs = PageJsScripts.getLanguageSetJs(LanguageModeUtil.TRADITIONAL, forceForumSwitch = true)

        assertTrue(simplifiedJs.contains("var desktopPluginLang = mode === 'zh-hant' ? '3' : '0';"))
        assertTrue(simplifiedJs.contains("safeSetStorage(localStorage, 'yami_opencc_lang', desktopPluginLang);"))
        assertTrue(simplifiedJs.contains("window.yamiOpenCCConvert();"))
        assertTrue(traditionalJs.contains("var desktopPluginLang = mode === 'zh-hant' ? '3' : '0';"))
    }

    @Test
    fun convertBatchPureMergesMultilineEntriesAndFallsBackOnDelimiter() {
        var calls = 0
        val sampleA = "多行批处理测试A1\n多行批处理测试A2"
        val sampleB = "多行批处理测试B1\n多行批处理测试B2"
        val sampleWithDelimiter = "含分隔符样本1\u001E含分隔符样本2"
        val out = ChineseConvertUtil.convertBatchPure(
            texts = listOf(sampleA, sampleB, sampleWithDelimiter, "plain-ascii"),
            mode = 2
        ) { input, _ ->
            calls++
            input.replace("测试", "測試").replace("样本", "樣本")
        }
        assertEquals(2, calls)
        assertEquals("多行批处理測試A1\n多行批处理測試A2", out[sampleA])
        assertEquals("多行批处理測試B1\n多行批处理測試B2", out[sampleB])
        assertEquals("含分隔符樣本1\u001E含分隔符樣本2", out[sampleWithDelimiter])
        assertEquals("plain-ascii", out["plain-ascii"])

        val cached = ChineseConvertUtil.convertBatchPure(
            texts = listOf(sampleA, sampleB),
            mode = 2
        ) { _, _ ->
            calls++
            error("命中 LRU 缓存后不应再调用转换器")
        }
        assertEquals(2, calls)
        assertEquals("多行批处理測試A1\n多行批处理測試A2", cached[sampleA])
    }
}
