package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.navigation.compose.rememberNavController
import org.shirakawatyu.yamibo.novel.R
import org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.widget.BottomNavBar
import org.shirakawatyu.yamibo.novel.util.LocalLanguageMode
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTabRow
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import java.io.File

class MessageUnreadUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun realRowsAndTabsDistinguishReadFromUnread() {
        val tab = mutableIntStateOf(0)
        val pm = listOf(
            SpaceListItem.PrivateMessage("1", "测试用户 A", "2026-12-22 15:20", "这是一条未读私信。", null, "", "2", true),
            SpaceListItem.PrivateMessage("2", "测试用户 B", "2026-12-22 14:10", "这条已经阅读。", null, "", "3", false),
            SpaceListItem.PrivateMessage("3", "测试用户 C", "2026-12-21 10:00", "谢谢你！", null, "", "1", false)
        )
        val notices = listOf(
            SpaceListItem.Notice("测试用户 D", "2026-12-22 15:15", "回复了您的帖子", null, "", true, "1"),
            SpaceListItem.Notice("测试用户 E", "2026-12-22 12:25", "请求加您为好友", null, "", false, "2"),
            SpaceListItem.Notice("测试用户 F", "2026-12-21 08:00", "评论了您的日志", null, "", true, "3")
        )
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("消息", {})
                    YamiboTabRow(listOf("私信", "提醒"), tab.intValue, { tab.intValue = it }, unreadIndices = setOf(0, 1))
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (tab.intValue == 0) pm.forEach { PmItemRow(it, {}, {}) }
                        else notices.forEach { NoticeItemRow(it, {}) }
                    }
                }
            }
        }
        compose.onAllNodesWithContentDescription("未读", useUnmergedTree=true).assertCountEquals(3)
        capture("message-private-preview.png")
        compose.onNodeWithText("提醒").performClick()
        compose.onAllNodesWithContentDescription("未读", useUnmergedTree=true).assertCountEquals(4)
        capture("message-notice-preview.png")
    }

    @Test fun unreadUpdatesBothRealEntryBadgesAndDoesNotLeakAccounts() {
        val uid = "999999991"
        val oldUid = GlobalData.currentUid
        val oldGeneration = GlobalData.sessionGeneration
        val oldUnread = MessageUnreadStatus(GlobalData.hasNewPrivateMessage, GlobalData.hasNewNotice)
        val generation = oldGeneration + 1
        val vm = BottomNavBarVM()
        val unreadLabel = "\u4e3b\u9875\uff0c\u6709\u672a\u8bfb\u6d88\u606f"
        val profileBadge = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "\u6709\u672a\u8bfb\u6d88\u606f")
        try {
            compose.runOnIdle {
                GlobalData.sessionGeneration = generation
                GlobalData.currentUid = uid
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(false, false), generation, 1)
            }
            compose.setContent {
                _300文学Theme {
                    val nav = rememberNavController()
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        ProfileActionButton("\u6d88\u606f", R.drawable.ic_mine_message, {}, showNewBadge = vm.hasNewMessage)
                        Spacer(Modifier.weight(1f))
                        CompositionLocalProvider(LocalLanguageMode provides LanguageModeUtil.SIMPLIFIED) {
                            BottomNavBar(nav, "MinePage", vm)
                        }
                    }
                }
            }
            fun assertBadges(visible: Boolean) {
                if (visible) {
                    compose.onNodeWithContentDescription(unreadLabel, useUnmergedTree = true).assertExists()
                    compose.onNode(profileBadge, useUnmergedTree = true).assertExists()
                } else {
                    compose.onNodeWithContentDescription(unreadLabel, useUnmergedTree = true).assertDoesNotExist()
                    compose.onNode(profileBadge, useUnmergedTree = true).assertDoesNotExist()
                }
            }
            assertBadges(false)
            compose.runOnIdle {
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(null, true), generation, 2)
            }
            assertBadges(true)
            capture("message-entry-unread.png")
            compose.runOnIdle {
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(false, false).positiveEvidence(), generation, 3)
            }
            assertBadges(true)
            compose.runOnIdle {
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(true, false), generation, 4)
            }
            assertBadges(true)
            compose.runOnIdle {
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(false, false), generation, 5)
            }
            assertBadges(false)
            compose.runOnIdle {
                GlobalData.updateMessageBadge(uid, MessageUnreadStatus(true, true), generation, 6)
                GlobalData.currentUid = "999999992"
            }
            assertBadges(false)
        } finally {
            compose.runOnIdle {
                GlobalData.sessionGeneration = oldGeneration
                GlobalData.currentUid = oldUid
                GlobalData.updateMessageBadge(oldUid, oldUnread, oldGeneration)
            }
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, name).outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
