package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import org.shirakawatyu.yamibo.novel.bean.SignCalendarDay
import org.shirakawatyu.yamibo.novel.bean.SignRecord
import org.shirakawatyu.yamibo.novel.repository.SignRepository
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.vm.BottomNavBarVM
import org.shirakawatyu.yamibo.novel.ui.vm.SignPageVM
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeSignPage(
    navController: NavController,
    bottomBarPadding: Dp = 0.dp,
    viewModel: SignPageVM = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val owner = LocalLifecycleOwner.current
    val activity = LocalContext.current as? ComponentActivity
    val bottomNavBarVM: BottomNavBarVM? = activity?.let { viewModel(viewModelStoreOwner = it) }
    val colors = yamiboComponentColors()
    val openManualSignPage = {
        navController.navigate("ManualSignWebPage")
    }
    val openLeaderboardPage = {
        navController.navigate("OtherWebPage/" + Uri.encode(SignRepository.MANUAL_SIGN_URL))
    }
    val returnToMine = {
        navController.previousBackStackEntry
            ?.savedStateHandle
            ?.set(NATIVE_MINE_SIGN_RESULT_KEY, true)
        navController.popBackStack()
        Unit
    }

    BackHandler(onBack = returnToMine)

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.load()
        }
    }
    LaunchedEffect(bottomNavBarVM) {
        bottomNavBarVM?.refreshEvent?.collect { index ->
            if (index == 3) viewModel.load()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = bottomBarPadding)
    ) {
        Surface(color = colors.topBarContainer, contentColor = colors.topBarContent) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = returnToMine) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = localizedUiText("返回"),
                        tint = colors.topBarContent
                    )
                }
                Text(
                    text = localizedUiText("签到"),
                    color = colors.topBarContent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = { viewModel.load() },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    SignCalendar(
                        year = state.year,
                        month = state.month,
                        days = state.calendar(),
                        signedToday = state.signedToday,
                        streakDays = state.streakDays,
                        onPrevious = {
                            val year = if (state.month == 1) state.year - 1 else state.year
                            val month = if (state.month == 1) 12 else state.month - 1
                            viewModel.load(year, month)
                        },
                        onNext = {
                            val year = if (state.month == 12) state.year + 1 else state.year
                            val month = if (state.month == 12) 1 else state.month + 1
                            viewModel.load(year, month)
                        }
                    )
                }
                item {
                    Button(
                        onClick = openManualSignPage,
                        enabled = !state.signedToday,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = localizedUiText(if (state.signedToday) "今日已打卡" else "去打卡"),
                            fontSize = 16.sp
                        )
                    }
                    if (!state.signedToday) {
                        Text(
                            text = localizedUiText("论坛给打卡加了人机验证，请在打卡页面亲手点击完成；点完返回这里会自动更新。"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                state.error?.let { message ->
                    item {
                        Text(localizedUiText(message), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
                val details = state.details
                if (details == null) {
                    item {
                        SignSection(title = localizedUiText("全站最近打卡")) {
                            Text(
                                text = localizedUiText("进入打卡页面完成一次论坛验证后，返回这里即可同步显示全站最近打卡记录。"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                            TextButton(
                                onClick = openLeaderboardPage,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text(localizedUiText("查看全站打卡"))
                            }
                        }
                    }
                } else {
                    if (details.records.isNotEmpty()) {
                        item {
                            Text(
                                text = localizedUiText("全站最近打卡"),
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        items(details.records, key = { "${it.uid}-${it.lastSignTime}" }) { record ->
                            SignRecordCard(
                                record = record,
                                onClick = {
                                    if (record.uid.isNotBlank()) {
                                        navController.navigate("NativeUserProfilePage/${Uri.encode(record.uid)}")
                                    }
                                }
                            )
                        }
                    }
                    if (details.myStats.isNotEmpty()) {
                        item {
                            SignSection(title = localizedUiText("我的打卡动态")) {
                                details.myStats.forEach { line ->
                                    Text(
                                        text = line,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (details.announcement.isNotBlank()) {
                        item {
                            SignSection(title = localizedUiText("打卡公告")) {
                                Text(
                                    text = details.announcement,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignSection(
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun SignCalendar(
    year: Int,
    month: Int,
    days: List<SignCalendarDay?>,
    signedToday: Boolean,
    streakDays: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    SignSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = localizedUiText(if (signedToday) "今日已打卡" else "今日未打卡"),
                color = if (signedToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${localizedUiText("连续打卡")} $streakDays ${localizedUiText("天")}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrevious) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = localizedUiText("上个月")
                )
            }
            Text(
                text = "${year}年${month}月",
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = localizedUiText("下个月")
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { weekday ->
                Text(
                    text = weekday,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f).height(44.dp))
                    } else {
                        SignCalendarCell(
                            day = day,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .padding(1.5.dp)
                        )
                    }
                }
                repeat(7 - week.size) {
                    Spacer(Modifier.weight(1f).height(44.dp))
                }
            }
        }
    }
}

@Composable
private fun SignCalendarCell(
    day: SignCalendarDay,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val dayShape = RoundedCornerShape(8.dp)
    val containerColor = if (day.signed) {
        primary.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    Box(
        modifier = modifier
            .clip(dayShape)
            .then(if (day.today) Modifier.border(2.dp, primary, dayShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (day.today) 4.dp else 0.dp)
                .clip(dayShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = day.day.toString(),
                color = if (day.signed) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 12.sp,
                fontWeight = if (day.today) FontWeight.Bold else null
            )
        }
    }
}

@Composable
private fun SignRecordCard(
    record: SignRecord,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = record.uid.isNotBlank(), onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = record.username,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = record.lastSignTime,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            Text(
                text = listOfNotNull(
                    record.level.takeIf(String::isNotBlank),
                    record.totalDays.takeIf(String::isNotBlank)?.let { "${localizedUiText("累计")} $it ${localizedUiText("天")}" },
                    record.lastReward.takeIf(String::isNotBlank)?.let { "${localizedUiText("奖励")} $it" }
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}
