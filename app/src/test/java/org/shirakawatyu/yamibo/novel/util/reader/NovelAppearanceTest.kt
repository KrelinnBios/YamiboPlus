package org.shirakawatyu.yamibo.novel.util.reader

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboAppTheme
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemePalette
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelAppearanceTest {
    @Test fun unknownSelectionsRestoreDefaults() {
        assertEquals(NovelPaper.THEME, NovelPaper.fromId(null))
        assertEquals(NovelPaper.THEME, NovelPaper.fromId("unknown"))
        assertEquals(NovelBodyFont.SYSTEM, NovelBodyFont.fromId(-1))
    }

    @Test fun paperAndFontIdsRoundTrip() {
        NovelPaper.entries.forEach { assertEquals(it, NovelPaper.fromId(it.name)) }
        NovelBodyFont.entries.forEach { assertEquals(it, NovelBodyFont.fromId(it.id)) }
    }

    @Test fun fontsDisplaySystemFirstThenPinyinWithoutChangingSavedIds() {
        assertEquals(listOf(0, 9, 2, 8, 3, 10), NovelBodyFont.entries.map { it.id })
        assertEquals(NovelBodyFont.SYSTEM, NovelBodyFont.fromId(0))
        assertEquals(NovelBodyFont.SOURCE_HAN_SANS, NovelBodyFont.fromId(6))
        assertEquals(NovelBodyFont.SERIF, NovelBodyFont.fromId(7))
    }


    @Test fun fontDownloadsUsePinnedSourcesAndCompleteHashes() {
        assertEquals(null, NovelBodyFont.SYSTEM.download)
        NovelBodyFont.entries.filter { it != NovelBodyFont.SYSTEM }.forEach { option ->
            val source = requireNotNull(option.download)
            assertTrue(source.url.startsWith("https://"))
            assertTrue(source.sha256.matches(Regex("[a-f0-9]{64}")))
            assertTrue(source.size > 0)
            assertTrue(source.filename.endsWith(".ttf") || source.filename.endsWith(".otf"))
        }
    }

    @Test fun fontDownloadRejectsTruncationExtraBytesAndIncorrectHash() = kotlinx.coroutines.runBlocking {
        val bytes = "font".toByteArray()
        val expected = NovelFontDownload("test.ttf", "https://example.invalid/test.ttf", bytes.size.toLong(),
            java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) })
        val complete = java.io.ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        copyVerifiedFont(bytes.inputStream(), complete, expected) { progress.add(it) }
        assertTrue(bytes.contentEquals(complete.toByteArray()))
        assertEquals(100, progress.last())
        for (invalid in listOf("fon", "font-extra", "fOnt")) {
            val e = runCatching {
                copyVerifiedFont(invalid.toByteArray().inputStream(), java.io.ByteArrayOutputStream(), expected) {}
            }.exceptionOrNull()
            assertTrue(invalid, e is java.io.IOException)
        }
    }


    @Test fun fontArchiveAcceptsOnlyThePinnedEntryAndBytes() = kotlinx.coroutines.runBlocking {
        val bytes = "font".toByteArray()
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val source = NovelFontDownload("test.ttf", "https://example.invalid/test.zip",
            100, "a".repeat(64), "test.ttf", bytes.size.toLong(), digest)
        fun archive(entry: String, data: ByteArray, extra: Boolean = false): ByteArray {
            val buffer = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(buffer).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry(entry))
                zip.write(data)
                zip.closeEntry()
                if (extra) {
                    zip.putNextEntry(java.util.zip.ZipEntry("extra.ttf"))
                    zip.write(data)
                    zip.closeEntry()
                }
            }
            return buffer.toByteArray()
        }
        val output = java.io.ByteArrayOutputStream()
        extractVerifiedFont(archive("test.ttf", bytes).inputStream(), output, source)
        assertTrue(bytes.contentEquals(output.toByteArray()))
        for (invalid in listOf(archive("../test.ttf", bytes), archive("test.ttf", "fOnt".toByteArray()),
            archive("test.ttf", bytes, extra = true))) {
            assertTrue(runCatching {
                extractVerifiedFont(invalid.inputStream(), java.io.ByteArrayOutputStream(), source)
            }.exceptionOrNull() is java.io.IOException)
        }
    }

    @Test fun paperPresetsStayDistinctFromAppThemes() {
        val themeBackgrounds = YamiboAppTheme.entries.map { it.scheme.background.convert(ColorSpaces.Oklab) }
        val swatches = YamiboThemePalette.entries.flatMap { it.swatches }.toSet()
        NovelPaper.entries.filterNot { it == NovelPaper.THEME }.forEach { option ->
            assertTrue(option.name, option.paper !in swatches)
            val p = option.paper.convert(ColorSpaces.Oklab)
            val nearest = themeBackgrounds.minOf { background ->
                val l = p.red - background.red
                val a = p.green - background.green
                val b = p.blue - background.blue
                sqrt(l * l + a * a + b * b)
            }
            assertTrue("${option.name} is too close to a theme background: $nearest", nearest >= .030f)
        }
    }

    @Test fun paperPalettesKeepBodyTextReadable() {
        NovelPaper.entries.filterNot { it == NovelPaper.THEME }.forEach { option ->
            val light = maxOf(option.paper.luminance(), option.ink.luminance())
            val dark = minOf(option.paper.luminance(), option.ink.luminance())
            assertTrue(option.name, (light + .05f) / (dark + .05f) >= 7f)
        }
    }
}
