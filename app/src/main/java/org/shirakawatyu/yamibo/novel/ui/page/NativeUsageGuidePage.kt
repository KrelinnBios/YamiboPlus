package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.shirakawatyu.yamibo.novel.ui.component.YamiboAlertDialog
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@Composable
internal fun NativeWelcomeGuideDialog(onDismiss: () -> Unit, onOpenGuide: () -> Unit) {
    YamiboAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedUiText("欢迎使用 300Plus")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(localizedUiText("点底栏切换搜索、收藏、首页和我的；长按可刷新。"))
                Text(localizedUiText("阅读漫画或小说时，点屏幕中央打开阅读工具。"))
                Text(localizedUiText("在「我的」登录论坛，登录后点头像可签到。"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localizedUiText("稍后")) } },
        confirmButton = { TextButton(onClick = onOpenGuide) { Text(localizedUiText("查看完整说明")) } }
    )
}

@Composable
fun NativeUsageGuidePage(onBack: () -> Unit) {
    val colors = yamiboComponentColors()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Surface(color = colors.topBarContainer, contentColor = colors.topBarContent) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = localizedUiText("返回"))
                }
                Text(localizedUiText("使用说明"), Modifier.semantics { heading() },
                    fontSize = 18.sp, fontWeight = FontWeight.Medium)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
        ) {
            item {
                Text(
                    localizedUiText("点开分类查看每个页面的入口、操作和限制。说明可离线阅读。"),
                    Modifier.padding(bottom = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            items(usageGuideSections, key = { it.title }) { section ->
                val isOpen = expanded == section.title
                val disclosureState = localizedUiText(if (isOpen) "已展开" else "已折叠")
                HorizontalDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .clickable(role = Role.Button) { expanded = if (isOpen) null else section.title }
                        .semantics { heading(); stateDescription = disclosureState },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(localizedUiText(section.title), Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge, fontSize = 16.sp, fontWeight = FontWeight.Normal)
                    Icon(if (isOpen) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null)
                }
                if (isOpen) {
                    val guideRailColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 18.dp)
                            .drawBehind {
                                drawRect(
                                    color = guideRailColor,
                                    size = Size(2.dp.toPx(), size.height)
                                )
                            }
                            .padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        section.entries.forEach { entry ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(localizedUiText(entry.title), Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.titleSmall, fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                Text(localizedUiText(entry.route), style = MaterialTheme.typography.labelLarge,
                                    fontSize = 13.sp, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary)
                                Text(localizedUiText(entry.help), style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class GuideEntry(val title: String, val route: String, val help: String)
private data class GuideSection(val title: String, val entries: List<GuideEntry>)

private fun section(title: String, vararg entries: GuideEntry) = GuideSection(title, entries.toList())
private fun entry(title: String, route: String, help: String) = GuideEntry(title, route, help)

private val usageGuideSections = listOf(
    section("导航、搜索与收藏",
        entry("底部导航", "底栏 → 搜索、收藏、首页、我的",
            "点图标切换栏目；再次点击当前栏目，可从子页回到该栏首页。长按刷新对应页面，留意顶部提示。"),
        entry("漫画搜索与列表", "底栏 → 放大镜",
            "在搜索框输入漫画名称并提交，搜索当前分类；点叉号清除关键词。没找到时可切换分类或换个关键词，加载失败时可以重试。"),
        entry("论坛搜索", "底栏 → 首页（论坛）→ 右上角放大镜",
            "输入关键词再提交；点结果打开主题。有多页结果时可翻页，没搜到时换个关键词。"),
        entry("收藏", "底栏 → 收藏",
            "点条目继续查看；长按条目查看可用操作。列表为空时，先到内容页使用收藏入口。")
    ),
    section("漫画与小说阅读",
        entry("漫画阅读器", "漫画列表 → 点作品进入阅读",
            "点屏幕中央显示或隐藏工具栏。工具栏可换页、打开目录和调整阅读设置；图片加载失败可点重试。重开读过的漫画能续读。"),
        entry("小说阅读器与章节目录", "论坛小说主题 → 阅读 → 点屏幕中央打开菜单",
            "从「目录」跳到章节，可按序号或章节号查找。目录还在补全时，稍等再看。重新打开读过的小说可续读。"),
        entry("小说阅读设置", "小说阅读器 → 阅读菜单 → 设置",
            "这里单独调整小说正文的字号等阅读参数。「应用设置」里的界面字号不会改变小说正文。")
    ),
    section("论坛板块、帖子与编辑",
        entry("板块与板块列表", "底栏 → 首页（论坛）→ 选择板块",
            "点子板块进入；板块入口也可长按展开或折叠子板块。可按最新回复、热门、精华或新帖切换，再按可用分类筛选；置顶帖单独展开。"),
        entry("帖子详情和楼层", "点板块、搜索结果或通知里的主题",
            "查看并翻阅楼层，可收藏或分享。带楼层信息的通知会尝试定位原回复。没有权限或帖子已删除时，无法打开原内容。"),
        entry("发主题、回帖与引用", "板块右上角「＋」；帖子底部「回复主题」；楼层操作菜单",
            "回复整帖用底部按钮；回复某个人请从对应楼层发起，先核对引用对象。发送失败不要重复提交，返回同一位置可检查草稿。发帖和回复须登录并符合板块权限。"),
        entry("楼层评分", "帖子中的「查看全部评分」或楼层菜单",
            "查看评分人、分值与理由。能否评分或使用其他楼层操作，由论坛权限决定。")
    ),
    section("账户、签到、积分与消息",
        entry("我的与登录", "底栏 → 我的",
            "未登录时点登录入口，用百合会账号登录；登录后可进消息、好友、主题、回复、日志和记录。资料没同步时可点「重新同步」，退出登录也在此页。"),
        entry("个人资料与空间", "我的 → 点用户名；或点帖子、日志评论里的用户名",
            "可打开该用户的资料，再进其空间条目。对方未公开、空间为空或本账号权限不足时，能看到的内容会受限。"),
        entry("月历与签到", "我的 → 点自己的头像",
            "在签到页查看个人打卡记录。箭头可翻过往月份，不能超过论坛当前月份，这里没有排行榜。若论坛要求人机验证，请在打卡页面亲手完成，返回后会更新。"),
        entry("积分明细与用户组", "我的 → 点积分数字或用户名下的用户组",
            "积分能查看论坛记录的明细；用户组页显示论坛提供的组别信息，应用不能修改论坛权限。"),
        entry("消息与提醒", "我的 → 消息",
            "「私信」是会话列表；「提醒」是论坛通知。点提醒可尝试打开对应记录、主题或楼层，原内容不可访问时可能无法跳转。"),
        entry("私信会话", "消息 → 私信 → 点会话",
            "在底部输入消息后点发送。发送需要登录；若失败，先核对网络和会话权限再试。")
    ),
    section("个人空间、日志与社交",
        entry("空间主题与回复", "我的 → 主题／回复；或他人资料 → 对应入口",
            "分别查看用户发过的主题和回帖。点条目打开帖子；有原楼层信息时可定位原回复。"),
        entry("日志列表", "我的 → 日志；或个人资料 → 日志",
            "按页面标签切换列表，点标题开详情。自己的日志列表可进入发布；他人日志能否阅读取决于权限。"),
        entry("日志详情与评论", "日志列表 → 日志标题",
            "查看正文、图片和评论。点评论者名字打开其资料；可评论整篇，也可从特定评论下发起回复。编辑、删除仅在有权限时出现。"),
        entry("记录与记录评论", "我的 → 记录；或个人资料 → 记录",
            "从标签切换记录列表，展开评论。论坛提供回复关系时会显示谁回复谁；要回某位用户，请从对应评论发起。"),
        entry("好友、在线成员、访客和足迹", "我的 → 好友 → 切换上方标签",
            "查看各类名单；点用户打开资料。名单为空时可刷新确认。"),
        entry("相册与照片", "个人资料 → 相册 → 选择相册",
            "点缩略图查看大图；加载失败可重试。未公开的相册和权限不足的照片无法查看。"),
        entry("留言板", "个人资料 → 留言板",
            "可读已有留言；点「写留言」或从单条留言发起回复。写入需要登录且符合对方的空间权限。")
    ),
    section("历史记录与屏蔽",
        entry("历史记录", "我的 → 历史记录",
            "可组合搜索或按日期筛选；点条目重新打开。管理模式可删除指定条目，清空会删除本机浏览历史。"),
        entry("屏蔽管理", "我的 → 屏蔽管理",
            "查看或搜索被屏蔽的帖子和用户，点移除解除屏蔽。可在应用设置开启或关闭「论坛屏蔽」。")
    ),
    section("设置、备份、更新与支持",
        entry("应用设置", "我的 → 应用设置",
            "管理简繁体、界面字号、网络与 DNS、论坛屏蔽和缓存。右上角可恢复原始设置，不会清除收藏、历史记录和备份。"),
        entry("界面字号", "我的 → 应用设置 → 界面字号",
            "拖动滑块选择五档字号之一。小说正文仍由阅读器内的设置独立控制。"),
        entry("主题", "我的 → 应用设置 → 主题",
            "选自动、浅色、深色或纯黑，再点色样换配色。默认是浅色模式和「经典」配色。"),
        entry("备份管理", "我的 → 应用设置 → 备份管理",
            "导出应用数据到选定位置。换机或重装后可选择备份文件导入；确认前先查看恢复范围。应用备份不是论坛账号备份。"),
        entry("检查更新", "我的 → 应用设置 → 检查更新",
            "连接网络后检查新版本。有更新可查看版本信息，再按提示下载安装。"),
        entry("反馈建议与错误日志", "我的 → 应用设置 → 反馈建议",
            "在错误日志查看近期异常；反馈页也能打开 GitHub。提交前检查随附信息，避免公开账号或私人内容。"),
        entry("支持项目", "我的 → 支持项目",
            "可打开爱发电、微信赞赏或 GitHub 入口。支持完全自愿，不影响应用功能。"),
        entry("站外链接与论坛验证", "主动点开站外链接；或论坛要求手动验证",
            "外部站点使用移动网页。论坛要求的验证须手动完成，再返回应用；常用列表、阅读和个人功能可直接在应用内用。")
    )
)
