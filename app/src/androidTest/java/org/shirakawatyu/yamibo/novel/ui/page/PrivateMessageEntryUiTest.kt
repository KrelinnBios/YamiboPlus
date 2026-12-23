package org.shirakawatyu.yamibo.novel.ui.page

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.network.SpaceApi
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.repository.SpaceRepository
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme
import org.shirakawatyu.yamibo.novel.util.YamiboPostLinkUtil
import retrofit2.Retrofit
import java.io.File

class PrivateMessageEntryUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun opensExistingChatFromActualProfileButton() {
        val uid = "999999999"
        val title = "测试用户"
        val message = "这是已存在的会话记录。"
        val avatar = "file:///android_asset/nonexistent-test-avatar.png"
        val profile = SpaceAccountRepository(fetchHtml = { url, _ ->
            assertTrue(url.contains("uid=$uid"))
            """
                <div id="uhd"><h2 class="mt">$title<span>(UID: $uid)</span></h2>
                <div class="avt"><img src="$avatar"></div>
                <a href="home.php?mod=spacecp&ac=pm&touid=$uid">发私信</a></div>
            """.trimIndent() to url
        })
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("GET", request.method)
            val url = request.url.toString()
            seen += url
            assertEquals("space", request.url.queryParameter("mod"))
            assertEquals("pm", request.url.queryParameter("do"))
            assertEquals("view", request.url.queryParameter("subop"))
            assertEquals(uid, request.url.queryParameter("touid"))
            val body = """
                <div class="tbmu"><div class="xw1"><a href="space-uid-$uid.html">$title</a></div></div>
                <div id="pm_ul">
                  <dl id="pmlist_1"><dd class="avt"><img src="$avatar"></dd>
                    <dd class="ptm"><a class="xw1" href="space-uid-$uid.html">$title</a><br>
                    $message<br><span class="xg1">2026-12-22 10:00</span></dd></dl>
                </div>
                <form id="pmform" action="home.php?mod=spacecp&ac=pm&op=send&pmid=10">
                  <input name="topmuid" value="$uid"><input name="formhash" value="fixture">
                </form>
            """.trimIndent()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://bbs.yamibo.com/").client(client).build().create(SpaceApi::class.java)
        val repository = SpaceRepository(api, accountKeyProvider = { "fixture" })
        compose.setContent {
            _300文学Theme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "profile") {
                    composable("profile") {
                        NativeUserProfilePage(uid, nav, onOpenPm = { url ->
                            val route = requireNotNull(YamiboPostLinkUtil.nativeSpaceRoute(url))
                            nav.navigate(route)
                        }, repositoryOverride = profile)
                    }
                    composable("NativePrivateMessagePage/{url}", arguments = listOf(
                        navArgument("url") { type = NavType.StringType }
                    )) { entry ->
                        NativePrivateMessagePage(nav, Uri.decode(entry.arguments?.getString("url").orEmpty()), repository)
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText("发私信").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("发私信").assertIsDisplayed().performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(message).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText("暂无私信记录").assertDoesNotExist()
        assertTrue(seen.isNotEmpty())
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, "profile-pm-preview.png").outputStream().use {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5").assertIsDisplayed().performClick()
        compose.onNodeWithTag("forum-smiley-grid").assertIsDisplayed()
        compose.waitForIdle()
        Thread.sleep(1000)
        val smileyBitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, "pm-smiley-expanded.png").outputStream().use {
            assertTrue(smileyBitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        compose.onNodeWithContentDescription("\u8bba\u575b\u8868\u60c5 7").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("[em:7:]")
    }
}
