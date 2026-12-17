package org.shirakawatyu.yamibo.novel.ui.state

import androidx.annotation.DrawableRes
import org.shirakawatyu.yamibo.novel.R

data class BottomNavIcon(
    @DrawableRes val unselectedRes: Int,
    @DrawableRes val selectedRes: Int
)

data class BottomNavBarState(
    var icons: List<BottomNavIcon> = listOf(
        BottomNavIcon(R.drawable.ic_nav_search, R.drawable.ic_nav_search_selected),
        BottomNavIcon(R.drawable.ic_nav_favorite, R.drawable.ic_nav_favorite_selected),
        BottomNavIcon(R.drawable.ic_nav_home, R.drawable.ic_nav_home_selected),
        BottomNavIcon(R.drawable.ic_nav_mine, R.drawable.ic_nav_mine_selected)
    )
)
