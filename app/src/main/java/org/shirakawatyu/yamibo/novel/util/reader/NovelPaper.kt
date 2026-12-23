package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import kotlin.random.Random

internal enum class NovelPaper(val label: String, val paper: Color, val ink: Color, val selectionOutline: Color) {
    THEME("跟随主题", Color.Unspecified, Color.Unspecified, Color.Unspecified),
    IVORY("暖白", Color(0xFFECE8DE), Color(0xFF342C24), Color(0xFF827364)),
    RICE("米白", Color(0xFFF1E8D5), Color(0xFF3B2D20), Color(0xFF927448)),
    VINTAGE("麦黄", Color(0xFFE8D7AD), Color(0xFF3B2A18), Color(0xFF98712B)),
    KRAFT("沙棕", Color(0xFFDDBD98), Color(0xFF33251D), Color(0xFF8B552C)),
    APRICOT("杏粉", Color(0xFFF0DDD5), Color(0xFF452C2B), Color(0xFFA15F58)),
    SAKURA("灰粉", Color(0xFFE4D8DE), Color(0xFF432D3C), Color(0xFF92607A)),
    TEA("茶绿", Color(0xFFE3E7D3), Color(0xFF303825), Color(0xFF697C42)),
    MIST("雾青", Color(0xFFDCE9E4), Color(0xFF263D39), Color(0xFF4B8175)),
    SLATE("灰蓝", Color(0xFFDEE5EF), Color(0xFF28394B), Color(0xFF557BA5)),
    LAVENDER("藤紫", Color(0xFFE7E1ED), Color(0xFF382E49), Color(0xFF8166A6)),
    COCOA("深棕", Color(0xFF372A25), Color(0xFFF3DFC7), Color(0xFFC49B75)),
    INK("墨灰", Color(0xFF26282C), Color(0xFFE2E4E8), Color(0xFF969EAD));

    companion object {
        fun fromId(id: String?): NovelPaper = entries.firstOrNull { it.name == id } ?: THEME

        private fun prefs(context: Context) =
            context.applicationContext.getSharedPreferences("novel_appearance", Context.MODE_PRIVATE)

        fun load(context: Context) = fromId(prefs(context).getString("paper", null))
        fun save(context: Context, paper: NovelPaper) {
            prefs(context).edit { putString("paper", paper.name) }
        }
    }
}

internal fun Modifier.novelPaperTexture(paper: NovelPaper): Modifier {
    if (paper == NovelPaper.THEME) return this
    return drawWithCache {
        val random = Random(74)
        val fine = Path()
        val fibers = Path()
        val count = (size.width * size.height / (6.dp.toPx() * 6.dp.toPx())).toInt().coerceIn(0, 24000)
        repeat(count) {
            val x = random.nextFloat() * size.width
            val y = random.nextFloat() * size.height
            val path = if (it % 5 == 0) fibers else fine
            val length = (if (path === fibers) 3.dp.toPx() else 1.dp.toPx()) * (0.5f + random.nextFloat())
            path.moveTo(x, y)
            path.lineTo(x + length, y + (random.nextFloat() - 0.5f) * length)
        }
        val stroke = Stroke(width = 0.65.dp.toPx())
        onDrawBehind {
            drawPath(fine, paper.ink.copy(alpha = 0.035f), style = stroke)
            drawPath(fibers, paper.ink.copy(alpha = 0.055f), style = stroke)
        }
    }
}
