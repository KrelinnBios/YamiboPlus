package org.shirakawatyu.yamibo.novel.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class InterfaceFontSizeTest {
    @Test
    fun settingDefaultsSafelyAndPreservesSystemFontScale() {
        assertEquals(InterfaceFontSize.DEFAULT, InterfaceFontSize.parse(null))
        assertEquals(InterfaceFontSize.DEFAULT, InterfaceFontSize.parse("obsolete"))
        assertEquals(InterfaceFontSize.SMALL, InterfaceFontSize.parse("SMALL"))
        assertEquals(1.3f, InterfaceFontSize.DEFAULT.applyTo(1.3f), 0.001f)
        assertEquals(1.105f, InterfaceFontSize.SMALL.applyTo(1.3f), 0.001f)
        assertEquals(1.495f, InterfaceFontSize.LARGE.applyTo(1.3f), 0.001f)
    }
}
