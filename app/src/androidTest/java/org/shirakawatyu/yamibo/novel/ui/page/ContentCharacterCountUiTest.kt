package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
import org.shirakawatyu.yamibo.novel.bean.forum.ForumComment
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPostAuthor
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRateOption
import org.shirakawatyu.yamibo.novel.bean.forum.ForumRatePopout
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboInputContainerColor
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import java.io.File

class ContentCharacterCountUiTest {
    @get:Rule val compose = createComposeRule()
    private val post = ForumPost("1", "1", ForumPostAuthor(name = "测试用户"), "2026-12-24",
        floor = 2, isOriginalPost = false, blocks = emptyList())

    @Test fun commentRetainsTextUntilSuccessfulRetryAndDisablesRepeatSubmission() {
        val response = CompletableDeferred<Unit>()
        val open = mutableStateOf(true)
        val submitted = mutableListOf<String>()
        compose.setContent {
            _300文学Theme {
                if (open.value) ForumCommentDialog(post, { open.value = false }) { message ->
                    submitted.add(message)
                    if (submitted.size == 1) response.await()
                }
            }
        }
        val original = "原文[em:2:]"
        compose.onNode(hasSetTextAction()).performTextInput(original)
        compose.onNodeWithText("发表点评").performClick()
        compose.onNodeWithText("提交中").assertIsNotEnabled()
        compose.onNodeWithText("取消").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(listOf(original), submitted)
            response.completeExceptionally(IllegalStateException("权限不足"))
        }
        compose.onNodeWithText("权限不足").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertTextContains(original)
        compose.onNodeWithText("发表点评").performClick()
        compose.onNodeWithText("发表点评").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(original, original), submitted) }
    }

    @Test fun cancelledCommentDoesNotDismissOrLeaveEditorBusy() {
        var dismissed = false
        compose.setContent {
            _300文学Theme {
                ForumCommentDialog(post, { dismissed = true }) { throw CancellationException() }
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("仍可编辑")
        compose.onNodeWithText("发表点评").performClick()
        compose.onNodeWithText("发表点评").assertIsEnabled()
        compose.onNode(hasSetTextAction()).assertTextContains("仍可编辑")
        compose.runOnIdle { assertTrue(!dismissed) }
    }

    @Test fun loadedCommentsExpandOnNextFrameAndCollapseToThree() {
        val comments = listOf(
            ForumComment("1", "白露", createdAt = "2026-12-28 12:00", message = "翻到这一话才发现，开头那封信的落款和最后一页的字迹一模一样。"),
            ForumComment("2", "山茶", createdAt = "2026-12-28 12:03", message = "原来前面就有提示！"),
            ForumComment("3", "小满", createdAt = "2026-12-28 12:06", message = "我也回去看了一遍。"),
            ForumComment("4", "流萤", createdAt = "2026-12-28 12:10", message = "期待下一话。")
        )
        compose.setContent {
            _300文学Theme {
                Box(Modifier.testTag("comments").background(MaterialTheme.colorScheme.surface).padding(12.dp)) {
                    ForumCommentsV2(comments) {}
                }
            }
        }
        val image = compose.onNodeWithTag("comments").captureToImage()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.filesDir, "floor-comments.png").outputStream().use {
            assertTrue(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithText(comments.last().message).assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("查看更多点评").performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText(comments.last().message).assertExists()
            compose.onNodeWithText("正在加载更多点评…").assertDoesNotExist()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText("收起").performClick()
        compose.onNodeWithText(comments.last().message).assertDoesNotExist()
        compose.onNodeWithText(comments[2].message).assertIsDisplayed()
    }

    private fun assertCounterBottomRight() {
        val input = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val counter = compose.onNodeWithText("0 字", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("right gap: ${input.right - counter.right}", input.right - counter.right in 14.dp..18.dp)
        assertTrue("bottom gap: ${input.bottom - counter.bottom}", input.bottom - counter.bottom in 8.dp..12.dp)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        Thread.sleep(700)
        val i = InstrumentationRegistry.getInstrumentation()
        File(i.targetContext.filesDir, name).outputStream().use {
            assertTrue(i.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun forumCommentCountStaysVisible() {
        compose.setContent {
            _300文学Theme {
                ForumCommentDialog(post, {}, {})
            }
        }
        compose.onNodeWithText("0 字", useUnmergedTree = true).assertIsDisplayed()
        assertCounterBottomRight()
        capture("counter-forum-comment.png")
        compose.onNode(hasSetTextAction()).performTextReplacement("点评测试")
        compose.onNodeWithText("4 字", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun ratingErrorReloadsThroughIconAndKeepsSubmitDisabledUntilReady() {
        val error = "抱歉，您不能对同一个帖子重复评分"
        val open = mutableStateOf(false)
        var requests = 0
        var pending: ((Result<ForumRatePopout>) -> Unit)? = null
        compose.setContent {
            _300文学Theme {
                SmallActionText("评分", { open.value = true })
                if (open.value) ForumRateDialog(
                    post = post.copy(floor = 1, isOriginalPost = true),
                    loadPopout = { callback ->
                        requests++
                        if (requests == 1) callback(Result.failure(IllegalStateException(error)))
                        else pending = callback
                    },
                    onDismiss = { open.value = false },
                    onSubmit = { _, _, _ -> error("重试不应提交评分") }
                )
            }
        }
        compose.onNodeWithText("评分").performClick()
        compose.onNodeWithText("评分 · 1 楼").assertIsDisplayed()
        compose.onNodeWithText(error).assertIsDisplayed()
        compose.onNodeWithText("提交评分").assertIsNotEnabled()
        capture("rating-duplicate.png")
        compose.onNodeWithText("重新加载").assertDoesNotExist()
        val retry = compose.onNodeWithContentDescription("重新加载")
        retry.assertIsDisplayed().assertIsEnabled().assertHasClickAction()
        val text = compose.onNodeWithText(error).fetchSemanticsNode().boundsInRoot
        val button = retry.fetchSemanticsNode().boundsInRoot
        assertTrue(button.left >= text.right)
        assertEquals(text.center.y, button.center.y, 1f)
        retry.performTouchInput { click(center) }
        retry.assertDoesNotExist()
        compose.onNodeWithText(error).assertDoesNotExist()
        compose.onNodeWithText("提交评分").assertIsNotEnabled()
        capture("rating-loading.png")
        compose.runOnIdle {
            assertEquals(2, requests)
            checkNotNull(pending)(Result.failure(IllegalStateException("评分信息加载失败")))
        }
        compose.onNodeWithText("评分信息加载失败").assertIsDisplayed()
        retry.performClick()
        compose.runOnIdle {
            assertEquals(3, requests)
            checkNotNull(pending)(Result.success(ForumRatePopout(listOf(ForumRateOption(1, "+1")))))
        }
        retry.assertDoesNotExist()
        compose.onNodeWithText("提交评分").assertIsEnabled()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.onNodeWithText("提交评分").assertDoesNotExist()
    }

    @Test fun ratingReasonCountStaysVisible() {
        compose.setContent {
            _300文学Theme {
                ForumRateDialog(post, { callback ->
                    callback(Result.success(ForumRatePopout(
                        availableScores = listOf(ForumRateOption(1, "+1"), ForumRateOption(2, "+2")),
                        defaultReasons = listOf("很赞", "感谢分享")
                    )))
                }, {}, { _, _, _ -> })
            }
        }
        compose.onNodeWithText("0 字", useUnmergedTree = true).assertIsDisplayed()
        assertCounterBottomRight()
        capture("counter-forum-rating.png")
        compose.onNodeWithText("+1").performClick()
        compose.onNodeWithText("+2").performClick()
        compose.onNodeWithText("+2").assertIsDisplayed()
        compose.onNodeWithText("选择理由").performClick()
        compose.onNodeWithText("感谢分享").performClick()
        compose.onNodeWithText("4 字", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun blogCommentCountStaysVisible() {
        compose.setContent {
            _300文学Theme {
                BlogCommentEditorDialog(BlogCommentEditorRequest(null, false), false, {}, {})
            }
        }
        compose.onNodeWithText("0 字", useUnmergedTree = true).assertIsDisplayed()
        capture("counter-blog-comment.png")
    }

    @Test fun wallCommentCountStaysVisible() {
        compose.setContent {
            _300文学Theme {
                WallCommentEditorDialog(false, {}, {})
            }
        }
        compose.onNodeWithText("0 字", useUnmergedTree = true).assertIsDisplayed()
        capture("counter-wall-comment.png")
    }

    @Test fun editorChoiceBoxesStayClickableWithoutArrows() {
        val category = mutableStateOf("")
        val visibility = mutableStateOf("0")
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("发表日志", {})
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorChoice("分类", category.value, listOf("" to "选择分类", "1" to "随笔"), true) {
                            category.value = it
                        }
                        EditorChoice("可见范围", visibility.value, listOf("0" to "全站", "1" to "好友"), true) {
                            visibility.value = it
                        }
                    }
                }
            }
        }
        capture("choice-editor-no-arrow.png")
        compose.onNodeWithText("选择分类").performClick()
        compose.onNodeWithText("随笔").performClick()
        compose.onNodeWithText("随笔").assertIsDisplayed()
        compose.onNodeWithText("全站").performClick()
        compose.onNodeWithText("好友").performClick()
        compose.onNodeWithText("好友").assertIsDisplayed()
    }
    @Test fun nativeBodyEditorCountWithoutTitleCount() {
        val body = mutableStateOf("")
        compose.setContent {
            _300文学Theme {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    AccountTopBar("发表主题", {})
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Surface(shape = MaterialTheme.shapes.large, color = yamiboInputContainerColor(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            val colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            )
                            Column {
                                TextField("", {}, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                    colors = colors, placeholder = { Text("输入标题") })
                                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                NativeEditorBodyField(body.value, { body.value = it },
                                    modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge,
                                    placeholder = { Text("输入正文") }, colors = colors)
                            }
                        }
                    }
                }
            }
        }
        compose.onAllNodesWithText("0 字", useUnmergedTree = true).assertCountEquals(1)
        capture("counter-native-body.png")
    }
}
