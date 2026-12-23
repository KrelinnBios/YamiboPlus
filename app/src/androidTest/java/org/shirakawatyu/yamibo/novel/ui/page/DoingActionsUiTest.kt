package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.space.DoingComment
import org.shirakawatyu.yamibo.novel.bean.space.SpaceListItem
import org.shirakawatyu.yamibo.novel.ui.component.YamiboTabRow
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import java.io.File

class DoingActionsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun createDoingDialogExposesSmileysAndPassesTokenToSubmit() {
        var submitted = ""
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("记录", {})
                    YamiboTabRow(listOf("我和好友的记录", "我的记录", "随便看看"), 1, {})
                    DoingCreateDialog(busy = false, onDismiss = {}, onSubmit = { submitted = it })
                }
            }
        }
        fun screenshot(name: String) {
            compose.waitForIdle()
            // Allow the window animation and asynchronously loaded smileys to settle.
            Thread.sleep(1000)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val bitmap = instrumentation.uiAutomation.takeScreenshot()
            File(instrumentation.targetContext.filesDir, name).outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        }
        screenshot("doing-create-collapsed.png")
        compose.onNodeWithContentDescription("论坛表情").performClick()
        compose.onNodeWithTag("forum-smiley-grid").assertIsDisplayed()
        screenshot("doing-create-expanded.png")
        compose.onNodeWithContentDescription("论坛表情 7").performClick()
        compose.onNodeWithText("发布").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("[em:7:]", submitted) }
    }

    @Test fun blogCommentActionsMatchDoingActionSize() {
        val clicks = mutableListOf<String>()
        val own = org.shirakawatyu.yamibo.novel.bean.space.BlogComment(
            "1", "我自己的评论", "1", null, "2026-12-24 01:58", "这是我发表的评论。",
            replyUrl = "unexpected-reply", editUrl = "edit-1", deleteUrl = "delete-1"
        )
        val other = org.shirakawatyu.yamibo.novel.bean.space.BlogComment(
            "2", "其他用户", "2", null, "2026-12-24 01:59", "这是其他用户发表的评论。",
            replyUrl = "reply-2"
        )
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("日志评论", {})
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(own, other).forEach { comment ->
                            BlogCommentCard(
                                comment = comment,
                                viewerUid = "1",
                                onOpenProfile = null,
                                onReply = { clicks += "reply-${comment.id}" },
                                onEdit = { clicks += "edit-${comment.id}" },
                                onDelete = { clicks += "delete-${comment.id}" }
                            )
                        }
                    }
                }
            }
        }
        val actions = listOf("回复", "编辑", "删除").map {
            compose.onAllNodesWithText(it).filter(hasClickAction()).assertCountEquals(1)[0].assertIsEnabled()
        }
        val bounds = actions.map { it.getUnclippedBoundsInRoot() }
        bounds.forEach {
            assertTrue(it.right - it.left in 47.dp..49.dp)
            assertTrue(it.bottom - it.top in 31.dp..33.dp)
        }
        assertEquals(bounds[1].top, bounds[2].top)
        compose.waitForIdle()
        Thread.sleep(1000)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        File(instrumentation.targetContext.filesDir, "blog-comment-permissions.png").outputStream().use {
            assertTrue(instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        actions.forEach { it.performClick() }
        compose.runOnIdle { assertEquals(listOf("reply-2", "edit-1", "delete-1"), clicks) }
    }
    @Test fun recordAndReplyActionsStayCompactAndIndependentlyClickable() {
        val item = SpaceListItem.Doing(
            doId = "1", uid = "1", name = "测试用户", avatarUrl = null,
            time = "2026-12-22 15:30", content = "这是一条记录。",
            comments = listOf(
                DoingComment("1", "用户 A", "12-22 15:31", "这是回复。",
                    replyUrl = "reply-1", deleteUrl = "delete-1", replyToName = "测试用户", repliesToRecord = true),
                DoingComment("2", "测试用户", "12-22 15:32", "谢谢！",
                    replyUrl = "reply-2", deleteUrl = "delete-2", replyToName = "用户 A")
            ),
            spaceUrl = "", replyUrl = "reply-record", deleteUrl = "delete-record"
        )
        val clicked = mutableListOf<String>()
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("记录", {})
                    YamiboTabRow(listOf("我和好友的记录", "我的记录", "随便看看"), 1, {})
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        DoingItemRow(item, { clicked += it.actionUrl }, { clicked += it.actionUrl }, {}, null)
                    }
                }
            }
        }
        val replies = compose.onAllNodesWithText("回复").filter(hasClickAction())
        val deletes = compose.onAllNodesWithText("删除").filter(hasClickAction())
        replies.assertCountEquals(3)
        deletes.assertCountEquals(3)
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, "doing-compact-actions.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        repeat(3) { i ->
            val first = replies[i].getUnclippedBoundsInRoot()
            val second = deletes[i].getUnclippedBoundsInRoot()
            assertTrue(first.right - first.left >= 47.dp)
            assertTrue(second.right - second.left >= 47.dp)
            assertTrue(second.left >= first.right)
            assertTrue(second.left - first.left <= 50.dp)
            replies[i].performClick()
            deletes[i].performClick()
        }
        compose.runOnIdle {
            assertEquals(listOf("reply-record","delete-record","reply-1","delete-1","reply-2","delete-2"), clicked)
        }

    }
}
