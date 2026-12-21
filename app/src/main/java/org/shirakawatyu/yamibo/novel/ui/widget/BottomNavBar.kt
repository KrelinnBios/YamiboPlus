package org.shirakawatyu.yamibo.novel.ui.widget

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import org.shirakawatyu.yamibo.novel.ui.theme.UnreadBadgeColor
import org.shirakawatyu.yamibo.novel.ui.theme.bottomNavSelectionColors
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.util.localizedUiText

enum class BottomNavGesture {
    SingleClick,
    LongPress
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomNavBar(
    navController: NavController,
    currentRoute: String?,
    navBarVM: BottomNavBarVM,
    selectedRoute: String? = currentRoute,
    onGesture: ((index: Int, gesture: BottomNavGesture) -> Boolean)? = null
) {
    if (!navBarVM.showBottomNavBar) return

    val uiState by navBarVM.uiState.collectAsState()
    val pageList = listOf("MangaHomePage", "FavoritePage", "BBSPage", "MinePage")
    val baseRoute =
        if (selectedRoute?.startsWith("MineHistoryPostPage") == true) "MinePage" else selectedRoute

    val componentColors = yamiboComponentColors()
    val containerColor = componentColors.bottomBarContainer
    val (indicatorColor, selectedColor) = bottomNavSelectionColors(MaterialTheme.colorScheme, containerColor)
    val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(containerColor)
    ) {
        NavigationBar(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(50.dp),
            windowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = containerColor
        ) {
            uiState.icons.forEachIndexed { index, icon ->
                val targetRoute = pageList[index]
                val selected = baseRoute == targetRoute
                val interactionSource = remember(targetRoute) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            // 单击：直接回到该板块首页并滚到顶部。
                            onClick = {
                                val handled = onGesture?.invoke(index, BottomNavGesture.SingleClick) == true
                                if (!handled) {
                                    navBarVM.requestCategoryHome(index, currentRoute, navController)
                                }
                            },
                            // 长按：刷新当前页面（在其它板块长按时切到目标页并刷新）。
                            onLongClick = {
                                if (onGesture?.invoke(index, BottomNavGesture.LongPress) != true) {
                                    navBarVM.requestRefresh(
                                        index = index,
                                        currentRoute = currentRoute,
                                        navController = navController,
                                        isSelectedTab = selected
                                    )
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(32.dp)
                                .background(indicatorColor, RoundedCornerShape(999.dp))
                        )
                    }
                    val showBadge = targetRoute == "MinePage" && navBarVM.hasNewMessage
                    Icon(
                        painter = painterResource(if (selected) icon.selectedRes else icon.unselectedRes),
                        contentDescription = when {
                            showBadge -> localizedUiText("主页，有未读消息")
                            targetRoute == "MinePage" -> localizedUiText("主页")
                            else -> null
                        },
                        tint = if (selected) selectedColor else unselectedColor,
                        modifier = Modifier.size(24.dp)
                    )
                    if (showBadge) {
                        Box(
                            Modifier.offset(x = 11.dp, y = (-10).dp).size(8.dp)
                                .background(UnreadBadgeColor, CircleShape)
                        )
                    }
                }
            }
        }
    }
}
