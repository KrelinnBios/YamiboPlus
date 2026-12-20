package org.shirakawatyu.yamibo.novel.util.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingBrightnessTest {
    @Test
    fun onlyOrdinaryPagesUseInterfaceBrightness() {
        assertTrue(ReadingBrightness.showsInterfaceOverlay("NativeThemePage"))
        assertTrue(ReadingBrightness.showsInterfaceOverlay("NativeThreadPage/{tid}"))
        assertFalse(ReadingBrightness.showsInterfaceOverlay("ReaderPage/{passageUrl}"))
        assertFalse(ReadingBrightness.showsInterfaceOverlay("NativeMangaPage?url={url}"))
    }

    @Test
    fun brightnessIsClampedAndInvalidValuesUseDefault() {
        assertEquals(0.2f, ReadingBrightness.normalized(0f))
        assertEquals(0.6f, ReadingBrightness.normalized(0.6f))
        assertEquals(1f, ReadingBrightness.normalized(2f))
        assertEquals(1f, ReadingBrightness.normalized(Float.NaN))
    }
}
