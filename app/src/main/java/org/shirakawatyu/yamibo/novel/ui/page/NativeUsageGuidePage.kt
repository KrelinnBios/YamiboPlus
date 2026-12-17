package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@Composable
fun NativeUsageGuidePage(onBack: () -> Unit) {
    val componentColors = yamiboComponentColors()
    Column(Modifier.fillMaxSize()) {
        Surface(
            color = componentColors.topBarContainer,
            contentColor = componentColors.topBarContent
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = localizedUiText("返回"))
                }
                Text(
                    text = localizedUiText("使用说明"),
                    modifier = Modifier.semantics { heading() },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth()
                .navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            UsageGuideSection(
                "底部导航",
                "点底栏图标可切换搜索、收藏、首页和我的；再点当前图标可回到该栏目首页。长按可刷新，留意顶部的刷新提示。"
            )
            HorizontalDivider()
            UsageGuideSection(
                "论坛签到",
                "在「我的」点头像打开签到页，再点「签到」。如果论坛要求验证，请按页面提示手动完成。"
            )
            HorizontalDivider()
            UsageGuideSection(
                "漫画阅读",
                "阅读时点屏幕中央可显示或隐藏操作栏；在操作栏打开目录或阅读设置。"
            )
            HorizontalDivider()
            UsageGuideSection(
                "继续阅读",
                "在「我的 → 历史记录」查找最近浏览过的内容。重新打开读过的漫画或小说时，可接着上次的位置阅读。"
            )
        }
    }
}

@Composable
private fun UsageGuideSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = localizedUiText(title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = localizedUiText(body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
