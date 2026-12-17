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
    fun persistThemePreferenceAtomicWritesAllFiveKeysInSingleEdit() = runBlocking {
        val store = FakePreferencesDataStore()
        val rapidSelections = listOf(
            YamiboThemePreference(YamiboThemePalette.CLASSIC, YamiboThemeMode.LIGHT, false),
            YamiboThemePreference(YamiboThemePalette.SAKURA, YamiboThemeMode.DARK, true),
            YamiboThemePreference(YamiboThemePalette.BLUE, YamiboThemeMode.DARK, false),
            YamiboThemePreference(YamiboThemePalette.PURPLE, YamiboThemeMode.DARK, false)
        )

        val channel = Channel<Pair<YamiboThemePreference, YamiboAppTheme>>(Channel.CONFLATED)
        rapidSelections.forEach { pref ->
            channel.trySend(pref to pref.resolve(systemDark = true))
        }
        channel.close()
        for ((pref, resolved) in channel) {
            SettingsUtil.persistThemePreferenceAtomic(store, pref, resolved)
        }

        // Conflated channel collapses rapid taps and writes all 5 keys atomically in one edit.
        assertEquals(1, store.editCount.get())
        val prefs = store.current()
        assertEquals("PURPLE", prefs[stringPreferencesKey("theme_palette")])
        assertEquals("DARK", prefs[stringPreferencesKey("theme_mode")])
        assertEquals("false", prefs[stringPreferencesKey("pure_black")])
        assertEquals("MIDNIGHT_PURPLE", prefs[stringPreferencesKey("app_theme")])
        assertEquals("true", prefs[stringPreferencesKey("dark_mode")])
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
