package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.Favorite
import org.shirakawatyu.yamibo.novel.item.FavoriteItem
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.widget.TopBar
import java.io.File

class FavoriteManagementCapsuleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun managementEntryWorksWithNoVisibleFavoritesAndWithFailedUpdates() {
        val managing = mutableStateOf(false)
        val failedUpdates = mutableStateOf(0)
        val hidden = Favorite("隐藏的收藏", "hidden", type = 3, isHidden = true)
        var retryCount = 0
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize()) {
                    TopBar("") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (managing.value) "管理收藏 (0)" else "全部 (0)", Modifier.weight(1f))
                            FavoriteManagementMenuButton(
                                failedUpdateCount = failedUpdates.value,
                                topBarContentColor = MaterialTheme.colorScheme.onSurface,
                                onManage = { managing.value = true },
                                onRetry = { retryCount++ }
                            )
                        }
                    }
                    if (managing.value) Text(hidden.title)
                }
            }
        }
        compose.onNodeWithText("全部 (0)").assertIsDisplayed()
        compose.onNodeWithContentDescription("管理收藏").assertIsEnabled().performClick()
        compose.onNodeWithText("管理收藏 (0)").assertIsDisplayed()
        compose.onNodeWithText(hidden.title).assertIsDisplayed()
        compose.runOnIdle { managing.value = false; failedUpdates.value = 2 }
        compose.onNodeWithContentDescription("收藏操作").assertIsEnabled().performClick()
        compose.onNodeWithText("管理收藏").assertIsEnabled().performClick()
        compose.onNodeWithText(hidden.title).assertIsDisplayed()
        assertEquals(0, retryCount)
    }

    @Test fun visibilityActionsMatchCurrentSelectionAndCaptureAllStates() {
        val hidden = Favorite("\u9690\u85cf\u7684\u6536\u85cf", "hidden", type = 2, isHidden = true)
        val visible = Favorite("\u6b63\u5e38\u663e\u793a\u7684\u6536\u85cf", "visible", type = 3)
        val favorites = listOf(hidden, visible)
        // An absent URL is a stale selection and must not enable any actions.
        val selected = mutableStateOf(setOf("stale"))
        val actions = mutableListOf<String>()
        compose.setContent {
            _300文学Theme {
                val active = selectedFavoriteItems(favorites, selected.value)
                val selectedUrls = active.map { it.url }.toSet()
                val all = active.size == favorites.size
                val colors = yamiboComponentColors()
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar("\u7ba1\u7406\u6536\u85cf (${active.size})")
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            favorites.forEachIndexed { index, item ->
                                FavoriteItem(
                                    title = item.title,
                                    lastView = item.lastView,
                                    lastPage = item.lastPage,
                                    lastChapter = item.lastChapter,
                                    onClick = {
                                        selected.value = if (item.url in selected.value) selected.value - item.url
                                        else selected.value + item.url
                                    },
                                    onLongClick = {},
                                    containerColor = if (index % 2 == 0) colors.baseRow else colors.alternateRow,
                                    isManageMode = true,
                                    isSelected = item.url in selectedUrls,
                                    isHidden = item.isHidden,
                                    type = item.type
                                )
                            }
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp)) {
                        FavoriteManagementCapsule(
                            selectedCount = active.size,
                            supportsSelectAll = true,
                            allSelected = all,
                            hiddenSelectedCount = active.count { it.isHidden },
                            onToggleAll = { selected.value = if (all) emptySet() else favorites.map { it.url }.toSet() },
                            onHide = { actions += "hide" },
                            onShow = { actions += "show" },
                            onDelete = { actions += "delete" }
                        )
                    }
                }
            }
        }
        val hide = "\u9690\u85cf"
        val show = "\u663e\u793a"
        val delete = "\u5220\u9664"
        fun screenshot(name: String) {
            compose.waitForIdle()
            Thread.sleep(1000)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val bitmap = instrumentation.uiAutomation.takeScreenshot()
            File(instrumentation.targetContext.filesDir, name).outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }

        for (label in listOf(hide, show, delete)) {
            compose.onNodeWithText(label).assertIsDisplayed().assertIsNotEnabled()
        }
        screenshot("favorite-manage-zero.png")

        compose.onNodeWithText(hidden.title).performClick()
        compose.onNodeWithText(hide).assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText(show).assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText(delete).assertIsEnabled()
        screenshot("favorite-manage-hidden.png")
        compose.onNodeWithText(show).performClick()

        compose.onNodeWithText(hidden.title).performClick()
        compose.onNodeWithText(visible.title).performClick()
        compose.onNodeWithText(hide).assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithText(show).assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithText(delete).assertIsEnabled()
        screenshot("favorite-manage-visible.png")
        compose.onNodeWithText(hide).performClick()

        compose.onNodeWithText("\u5168\u9009").assertIsEnabled().performClick()
        for (label in listOf(hide, show, delete)) {
            compose.onNodeWithText(label).assertIsDisplayed().assertIsEnabled()
        }
        screenshot("favorite-manage-mixed.png")
        compose.onNodeWithText(hide).performClick()
        compose.onNodeWithText(show).performClick()
        compose.onNodeWithText(delete).performClick()
        compose.onNodeWithText("\u53d6\u6d88").performClick()
        for (label in listOf(hide, show, delete)) {
            compose.onNodeWithText(label).assertIsNotEnabled()
        }
        compose.runOnIdle {
            assertEquals(listOf("show", "hide", "hide", "show", "delete"), actions)
        }
    }
}
