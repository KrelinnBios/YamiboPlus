package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.junit.Rule
import org.junit.Test
import org.shirakawatyu.yamibo.novel.repository.SpaceAccountRepository
import org.shirakawatyu.yamibo.novel.ui.theme._300文学Theme

class ProfileButtonsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun allSixProfileContentButtonsPreserveTheSelectedUserAndTab() {
        val uid = "999999999"
        val repository = SpaceAccountRepository(fetchHtml = { url, _ ->
            """
                <div id="uhd"><h2 class="mt">测试用户<span>(UID: $uid)</span></h2>
                <div class="avt"><img src="file:///android_asset/fixture-avatar.png"></div></div>
            """.trimIndent() to url
        })
        compose.setContent {
            _300文学Theme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "profile") {
                    composable("profile") {
                        NativeUserProfilePage(uid, nav, repositoryOverride = repository)
                    }
                    composable("NativeUserThreadsPage?tab={tab}&uid={uid}", arguments = listOf(
                        navArgument("tab") { defaultValue = "thread" },
                        navArgument("uid") { defaultValue = "" }
                    )) { entry ->
                        Button(onClick = { nav.popBackStack() }) {
                            Text(entry.arguments?.getString("tab").orEmpty() + ":" + entry.arguments?.getString("uid").orEmpty())
                        }
                    }
                    composable("NativeBlogPage?uid={uid}", arguments = listOf(navArgument("uid") { defaultValue = "" })) { entry ->
                        Button(onClick = { nav.popBackStack() }) { Text("blog:" + entry.arguments?.getString("uid").orEmpty()) }
                    }
                    composable("NativeDoingPage?uid={uid}&doid={doid}", arguments = listOf(
                        navArgument("uid") { defaultValue = "" }, navArgument("doid") { defaultValue = "" }
                    )) { entry ->
                        Button(onClick = { nav.popBackStack() }) { Text("doing:" + entry.arguments?.getString("uid").orEmpty()) }
                    }
                    composable("NativeAlbums/{uid}?albumId={albumId}&title={title}", arguments = listOf(
                        navArgument("albumId") { defaultValue = "" },
                        navArgument("title") { defaultValue = "" }
                    )) { entry ->
                        Button(onClick = { nav.popBackStack() }) { Text("album:" + entry.arguments?.getString("uid").orEmpty()) }
                    }
                    composable("NativeWall/{uid}") { entry ->
                        Button(onClick = { nav.popBackStack() }) { Text("wall:" + entry.arguments?.getString("uid").orEmpty()) }
                    }
                }
            }
        }
        val destinations = listOf(
            "主题" to "thread", "回复" to "reply", "日志" to "blog",
            "记录" to "doing", "相册" to "album", "留言板" to "wall"
        )
        for ((label, destination) in destinations) {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(label).assertIsDisplayed().performClick()
            compose.onNodeWithText("$destination:$uid").assertIsDisplayed().performClick()
        }
    }
}
