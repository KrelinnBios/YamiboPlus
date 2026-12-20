package org.shirakawatyu.yamibo.novel.ui.theme

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.shirakawatyu.yamibo.novel.util.SettingsUtil
import java.util.concurrent.atomic.AtomicInteger

class ThemePersistenceAndCacheTest {

    private class FakePreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        val editCount = AtomicInteger(0)
        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            editCount.incrementAndGet()
            val updated = transform(state.value)
            state.value = updated
            return updated
        }

        fun current(): Preferences = state.value
    }

    @Test
    fun pureBlackEffectiveSchemeReturnsCachedInstanceWithoutReallocation() {
        YamiboAppTheme.entries.filter { it.isDark }.forEach { theme ->
            val first = theme.effectiveScheme(pureBlack = true)
            val second = theme.effectiveScheme(pureBlack = true)
            assertSame(theme.name, first, second)
        }
        YamiboAppTheme.entries.filterNot { it.isDark }.forEach { theme ->
            assertSame(theme.name, theme.scheme, theme.effectiveScheme(pureBlack = true))
        }
    }

    @Test
    fun persistAppearanceAtomicKeepsResetAsTheFinalSnapshot() = runBlocking {
        val store = FakePreferencesDataStore()
        val rapidSelections = listOf(
            YamiboThemePreference(YamiboThemePalette.CLASSIC, YamiboThemeMode.LIGHT, false),
            YamiboThemePreference(YamiboThemePalette.SAKURA, YamiboThemeMode.DARK, true),
            YamiboThemePreference(YamiboThemePalette.BLUE, YamiboThemeMode.DARK, false),
            YamiboThemePreference(YamiboThemePalette.PURPLE, YamiboThemeMode.DARK, false)
        )

        val customSize = InterfaceFontSize.entries.last()
        val customTheme = rapidSelections[1]
        SettingsUtil.persistAppearanceAtomic(store, customTheme, customTheme.resolve(systemDark = true), customSize)
        assertEquals(customSize.name, store.current()[stringPreferencesKey("interface_font_size")])
        val channel = Channel<Triple<YamiboThemePreference, YamiboAppTheme, InterfaceFontSize>>(Channel.CONFLATED)
        rapidSelections.forEach { pref ->
            channel.trySend(Triple(pref, pref.resolve(systemDark = true), customSize))
        }
        val defaults = YamiboThemePreference()
        channel.trySend(Triple(defaults, defaults.resolve(systemDark = true), InterfaceFontSize.DEFAULT))
        channel.close()
        for ((pref, resolved, fontSize) in channel) {
            SettingsUtil.persistAppearanceAtomic(store, pref, resolved, fontSize)
        }

        // The reset supersedes pending picks and persists the theme and font together.
        assertEquals(2, store.editCount.get())
        val prefs = store.current()
        assertEquals(YamiboThemePalette.DEFAULT.name, prefs[stringPreferencesKey("theme_palette")])
        assertEquals("LIGHT", prefs[stringPreferencesKey("theme_mode")])
        assertEquals("false", prefs[stringPreferencesKey("pure_black")])
        assertEquals("CLASSIC_LIGHT", prefs[stringPreferencesKey("app_theme")])
        assertEquals("false", prefs[stringPreferencesKey("dark_mode")])
        assertEquals(InterfaceFontSize.DEFAULT.name, prefs[stringPreferencesKey("interface_font_size")])
    }

    @Test
    fun applyThemePreferenceUpdatesUnifiedAndLegacyFlows() {
        val target = YamiboThemePreference(
            palette = YamiboThemePalette.TEAL,
            mode = YamiboThemeMode.DARK,
            pureBlack = true
        )
        val resolved = YamiboThemeStateHolder.applyThemePreference(target, systemDark = false)

        assertEquals(YamiboAppTheme.TEAL_DARK, resolved)
        assertEquals(target, YamiboThemeStateHolder.themePreference.value)
        assertEquals(YamiboThemePalette.TEAL, YamiboThemeStateHolder.themePalette.value)
        assertEquals(YamiboThemeMode.DARK, YamiboThemeStateHolder.themeMode.value)
        assertTrue(YamiboThemeStateHolder.pureBlackMode.value)
        assertEquals(YamiboAppTheme.TEAL_DARK, YamiboThemeStateHolder.appTheme.value)
        assertTrue(YamiboThemeStateHolder.isDarkMode.value)
    }
}
