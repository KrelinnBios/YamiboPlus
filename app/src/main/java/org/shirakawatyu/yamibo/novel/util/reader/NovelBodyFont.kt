package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import android.graphics.Typeface
import android.os.Build

internal enum class NovelBodyFont(val id: Int, val label: String, private val asset: String? = null) {
    // Display order: system default first, then pinyin of the Chinese labels; IDs are persisted separately.
    SYSTEM(0, "系统默认"),
    SOURCE_HAN_SANS(9, "思源黑体", "source-han-sans-cn-regular.otf"),
    SERIF(2, "思源宋体", "noto-serif-sc.ttf"),
    WENKAI(3, "霞鹜文楷", "lxgw-wenkai-tc.ttf"),
    HEI_TEXT(6, "昭源黑体（正文）", "chiron-hei-text.otf"),
    SUNG_TEXT(7, "昭源宋体（正文）", "chiron-sung-text.otf"),
    ROUNDED(8, "昭源圆体", "chiron-rounded.otf");

    @Volatile private var cachedTypeface: Typeface? = null

    fun typeface(context: Context): Typeface = cachedTypeface ?: synchronized(this) {
        cachedTypeface ?: createTypeface(context).also { cachedTypeface = it }
    }

    private fun createTypeface(context: Context): Typeface {
        if (this == SYSTEM) return Typeface.DEFAULT
        val path = "novel-fonts/$asset"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = Typeface.Builder(context.assets, path)
                .setFallback(if (this == SERIF || this == SUNG_TEXT) "serif" else "sans-serif")
            if (this == SERIF) builder.setFontVariationSettings("'wght' 400")
            builder.build()?.let { return it }
        }
        return Typeface.createFromAsset(context.assets, path)
    }

    companion object {
        fun fromId(id: Int) = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}
