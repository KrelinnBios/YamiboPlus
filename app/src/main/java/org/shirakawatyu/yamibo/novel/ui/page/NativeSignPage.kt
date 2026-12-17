package org.shirakawatyu.yamibo.novel.ui.page

import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import org.shirakawatyu.yamibo.novel.util.ManualSignResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import org.shirakawatyu.yamibo.novel.bean.SignCalendarDay
import org.shirakawatyu.yamibo.novel.bean.SignRecord
import org.shirakawatyu.yamibo.novel.repository.SignRepository
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.ui.vm.SignPageVM

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeSignPage(
    navController: NavController,
    bottomBarPadding: Dp = 0.dp,
    viewModel: SignPageVM = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val signing by viewModel.signing.collectAsState()
    val manualResult by viewModel.manualResult.collectAsState()
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val colors = yamiboComponentColors()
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
            if (!viewModel.signing.value) viewModel.load()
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
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = returnToMine) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = colors.topBarContent
                    )
                }
                Text(
                    text = "签到",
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
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SignCalendar(
                        year = state.year,
                        month = state.month,
                        days = state.calendar(),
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
                        onClick = { viewModel.sign(context) },
                        enabled = !state.signedToday && !signing,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(when {
                            state.signedToday -> "今日已打卡"
                            signing -> "正在打卡…"
                            else -> "点击打卡"
                        }, fontSize = 16.sp)
                    }
                    if (!state.signedToday && !signing &&
                        (manualResult == ManualSignResult.WAF_BLOCKED || manualResult == ManualSignResult.FAILED ||
                            state.error != null)) {
                        Text(
                            text = if (manualResult == ManualSignResult.WAF_BLOCKED)
                                "论坛要求验证，请在应用内验证页完成验证并打卡，返回后会自动更新记录。"
                            else if (manualResult == ManualSignResult.FAILED) "未确认打卡结果。请先刷新记录，避免重复操作。"
                            else "如需论坛验证，可在应用内验证页完成验证并打卡，返回后会自动核对记录。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        TextButton(onClick = {
                            navController.navigate("OtherWebPage/" + Uri.encode(SignRepository.MANUAL_SIGN_URL))
                        }) {
                            Text("在应用内验证并打卡")
                        }
                    }
                }
                state.error?.let { message ->
                    item {
                        Text(message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
                state.details?.let { data ->
                    if (data.announcement.isNotBlank()) {
                        item {
                            SignSection(title = "打卡公告") {
                                Text(
                                    text = data.announcement,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }
                    }
                    if (data.myStats.isNotEmpty()) {
                        item {
                            SignSection(title = "我的打卡动态") {
                                data.myStats.forEach { line ->
                                    Text(
                                        text = line,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (data.records.isNotEmpty()) {
                        item {
                            Text(
                                text = "最近打卡",
                                color = MaterialTheme.colorScheme.onBackground,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(data.records, key = { "${it.uid}-${it.lastSignTime}" }) { record ->
                            SignRecordCard(record)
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
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    SignSection {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onPrevious) { Text("上个月") }
            Text(
                text = "${year}年${month}月",
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onNext) { Text("下个月") }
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
                    Box(
                        modifier = Modifier.weight(1f).aspectRatio(1f).padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (day != null) SignCalendarCell(day)
                    }
                }
                repeat(7 - week.size) {
                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                }
            }
        }
    }
}

@Composable
private fun SignCalendarCell(day: SignCalendarDay) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = CircleShape,
        color = when {
            day.signed -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (day.today) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else null
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = day.day.toString(),
                color = if (day.signed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontSize = 13.sp,
                fontWeight = if (day.today) FontWeight.Bold else FontWeight.Normal
            )
            if (day.holiday.isNotBlank()) {
                Text(
                    text = day.holiday,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SignRecordCard(record: SignRecord) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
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
                    record.totalDays.takeIf(String::isNotBlank)?.let { "累计 ${it} 天" },
                    record.lastReward.takeIf(String::isNotBlank)?.let { "奖励 ${it}" }
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp
            )
        }
    }
}
