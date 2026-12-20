package org.shirakawatyu.yamibo.novel.util.reader

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object ReadingBrightness {
    const val MIN = 0.20f
    const val DEFAULT = 1f
    const val SLIDER_STEPS = 7

    private const val PREFERENCES = "reading_brightness_prefs"
    private const val INTERFACE_KEY = "interface_brightness"
    private const val NOVEL_KEY = "novel_brightness"
    private val interfaceLevel = MutableStateFlow(DEFAULT)
    val interfaceBrightness = interfaceLevel.asStateFlow()

    fun normalized(value: Float): Float = if (value.isFinite()) value.coerceIn(MIN, DEFAULT) else DEFAULT

    fun showsInterfaceOverlay(route: String?): Boolean =
        route?.substringBefore('/')?.substringBefore('?') !in setOf("ReaderPage", "NativeMangaPage")

    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun loadInterface(context: Context) {
        interfaceLevel.value = normalized(preferences(context).getFloat(INTERFACE_KEY, DEFAULT))
    }

    fun setInterface(context: Context, value: Float) {
        val level = normalized(value)
        interfaceLevel.value = level
        preferences(context).edit { putFloat(INTERFACE_KEY, level) }
    }

    fun loadNovel(context: Context): Float =
        normalized(preferences(context).getFloat(NOVEL_KEY, DEFAULT))

    fun saveNovel(context: Context, value: Float) {
        preferences(context).edit { putFloat(NOVEL_KEY, normalized(value)) }
    }
}
