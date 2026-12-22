package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso.pressBack
import org.junit.Rule
import org.junit.Test

class ForumSystemBackUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun normalBoardBackReturnsToForumIndexBeforeLeavingForum() {
        compose.setContent {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "manga") {
                composable("manga") {
                    Button(onClick = { nav.navigate("forum") }) { Text("Manga root") }
                }
                composable("forum") {
                    var boardSelected by rememberSaveable { mutableStateOf(false) }
                    ForumBoardBackHandler(boardSelected, false) { boardSelected = false }
                    Column {
                        if (boardSelected) {
                            Text("Board content")
                            Button(onClick = { nav.navigate("thread") }) { Text("Open thread") }
                        } else {
                            Button(onClick = { boardSelected = true }) { Text("Forum index") }
                        }
                    }
                }
                composable("thread") { Text("Thread content") }
            }
        }
        compose.onNodeWithText("Manga root").performClick()
        compose.onNodeWithText("Forum index").performClick()
        compose.onNodeWithText("Board content").assertIsDisplayed()
        compose.onNodeWithText("Open thread").performClick()
        compose.onNodeWithText("Thread content").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Board content").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Forum index").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Manga root").assertIsDisplayed()
    }

    @Test fun linkedBoardLetsNavigationReturnToActualSource() {
        compose.setContent {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "search") {
                composable("search") {
                    Button(onClick = { nav.navigate("linkedBoard") }) { Text("Search result") }
                }
                composable("linkedBoard") {
                    var boardSelected by rememberSaveable { mutableStateOf(true) }
                    ForumBoardBackHandler(boardSelected, true) { boardSelected = false }
                    Text(if (boardSelected) "Linked board content" else "Forum index")
                }
            }
        }
        compose.onNodeWithText("Search result").performClick()
        compose.onNodeWithText("Linked board content").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Search result").assertIsDisplayed()
    }
}
