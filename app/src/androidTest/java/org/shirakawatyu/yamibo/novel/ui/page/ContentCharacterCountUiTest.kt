package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.bean.forum.ForumPost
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
