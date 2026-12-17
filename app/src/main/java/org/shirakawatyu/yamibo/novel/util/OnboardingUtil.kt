package org.shirakawatyu.yamibo.novel.util

import androidx.datastore.preferences.core.stringPreferencesKey

/** Stores whether the first-launch usage guide prompt has been shown. */
object OnboardingUtil {
    enum class Page(val storageKey: String) {
        WELCOME("welcome_guide"),
    }

    private fun keyFor(page: Page) = stringPreferencesKey("onboarding_${page.storageKey}_shown")

    fun hasShown(page: Page, callback: (Boolean) -> Unit) {
        DataStoreUtil.getData(keyFor(page), callback = {
            callback(it.toBooleanStrictOrNull() ?: false)
        }, onNull = { callback(false) })
    }

    fun markShown(page: Page) {
        DataStoreUtil.addData(true.toString(), keyFor(page))
    }
}
