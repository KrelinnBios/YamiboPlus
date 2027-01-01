package org.shirakawatyu.yamibo.novel.ui.page

import androidx.compose.foundation.background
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
import org.shirakawatyu.yamibo.novel.ui.component.YamiboDialogTextButton
import org.shirakawatyu.yamibo.novel.ui.theme.yamiboComponentColors
import org.shirakawatyu.yamibo.novel.util.localizedUiText

@Composable
internal fun NativeWelcomeGuideDialog(onDismiss: () -> Unit, onOpenGuide: () -> Unit) {
    YamiboAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedUiText("欢迎使用 300Plus")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(localizedUiText("点底栏切换搜索、收藏、首页和主页；长按可刷新。"))
                Text(localizedUiText("阅读漫画或小说时，点屏幕中央打开阅读工具。"))
                Text(localizedUiText("在「主页」登录论坛，登录后点头像可签到。"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(localizedUiText("稍后")) } },
        confirmButton = { YamiboDialogTextButton(onClick = onOpenGuide) { Text(localizedUiText("查看完整说明")) } }
    )
}

@Composable
fun NativeUsageGuidePage(onBack: () -> Unit) {
    val colors = yamiboComponentColors()
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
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
    section("入门与链接",
        entry("底部导航", "底栏 → 搜索、收藏、首页、主页",
            "点图标回到对应栏目的首页并滚到顶部。点「搜索」或「收藏」还会清空该栏的搜索词。\n长按当前图标刷新页面。长按其他图标会先切换栏目，再刷新。"),
        entry("从其他应用打开帖子", "复制百合会帖子链接 → 切回 300 Plus",
            "看到「检测到百合会链接」时，点「打开」进入帖子，或点「以后再说」关闭提示。链接带有楼层信息时会尝试定位到对应回复。"),
        entry("站外链接与论坛验证", "主动点开站外链接；或论坛要求手动验证",
            "外部站点使用移动网页。论坛要求的验证须手动完成，再返回应用；常用列表、阅读和个人功能可直接在应用内用。")
    ),
    section("账号与签到",
        entry("主页与登录", "底栏 → 主页",
            "点「点击登录百合会论坛」，输入用户名和密码。如果账号设置了安全问题，选好问题并填写答案，再点「登录」。\n登录表单打不开时，点「重新加载登录表单」。需要验证时点「在浏览器中完成验证」。浏览器与 App 的登录状态独立，完成验证后回到 App 登录。登录后资料缺失可点「重新同步」，也可下拉刷新。退出登录在「主页」底部。"),
        entry("个人资料与空间", "主页 → 点用户名；或点帖子、日志评论里的用户名",
            "点自己的用户名进入个人主页，点「编辑资料」修改可编辑的项目，再点「保存」。点「主题」「日志」「相册」等入口查看对应内容。\n查看他人资料时，可按页面提供的选项点「加为好友」「解除好友」或「发私信」。对方的隐私设置和论坛权限会影响可用操作。"),
        entry("月历与签到", "主页 → 点自己的头像",
            "点头像进入签到页，未签到时点「去打卡」。若出现人机验证，请手动完成。确认签到成功后会更新本地状态，同一账号当天再次打开时直接读取本地状态。每天首次打开 App 自动核对并保存签到状态，确认未打卡时弹窗提醒一次，同一天后续打开签到页直接读取缓存；切换账号、查看未缓存月份或手动刷新时重新获取。\n点月份两侧的箭头查看过往记录，不能翻到论坛当前月份之后。"),
        entry("积分明细与用户组", "主页 → 点积分数字或用户名下的用户组",
            "点「总积分」「积分」或「对象」下的数字，都会打开积分与对象记录。点用户名下方的用户组查看组别和权限。")
    ),
    section("论坛浏览",
        entry("板块与板块列表", "底栏 → 首页（论坛）→ 选择板块",
            "点板块名进入列表。带子板块的入口可长按展开，再长按收起。点论坛首页的头图可打开关联主题，没有关联主题的图片无法点击。\n进入板块后，点顶栏板块名查看统计，点爱心收藏本版或取消收藏。点排序和分类标签筛选，点「置顶帖子」展开或收起已置顶的主题，不会改变论坛上的置顶状态。"),
        entry("跳到指定页", "板块列表或帖子详情 → 底部分页栏",
            "点左右按钮逐页翻看。想直接去某一页，点中间的页码，输入目标页码后确认。"),
        entry("帖子详情和楼层", "点板块、搜索结果或通知里的主题",
            "列表中的眼睛是浏览次数，气泡是回复数；标题前有投票图标的主题可以打开查看投票。点主题标题进入帖子。点楼层头像或用户名查看作者资料，点折叠内容的标题展开或收起。点附件名打开附件链接。\n按正序浏览全部楼层时会记录阅读位置。带楼层信息的通知会尝试定位原回复，内容已删除或无权访问时无法打开。"),
        entry("只看楼主和倒序浏览", "帖子右上角 → 更多（⋮）",
            "点「只看楼主」隐藏其他人的回复，点「查看全部」恢复。想先看最新回复，选「倒序浏览」，再选「正序浏览」恢复。"),
        entry("收藏和复制链接", "帖子右上角 → 爱心或分享图标",
            "点爱心收藏主题，再点取消。点顶栏分享图标或回复下方的「分享」，都会复制整个主题的链接，不包含所点楼层的位置。"),
        entry("浏览帖子图片", "点正文图片 → 图片预览",
            "点画面隐藏或显示标题、张数和切换按钮，点左上角返回。双指或双击缩放，放大后拖动查看细节。多图时向左滑进入下一张，向右滑返回上一张；隐藏控件后可点两侧切换。")
    ),
    section("搜索",
        entry("漫画搜索与列表", "底栏 → 放大镜",
            "点顶部版区名称切换搜索范围，输入漫画名并提交。点结果打开作品，点搜索框旁的叉号清空关键词。加载失败时点错误提示重试。"),
        entry("论坛搜索", "底栏 → 首页（论坛）→ 右上角放大镜",
            "输入关键词再提交；点结果打开主题。有多页结果时可翻页，没搜到时换个关键词。")
    ),
    section("漫画阅读",
        entry("漫画阅读器", "漫画列表 → 点作品进入阅读",
            "再次打开读过的漫画可续读。点屏幕中央显示或隐藏工具栏，可换页、打开目录或调整阅读方向。要回到当前话的论坛原帖，点顶栏中间的漫画标题；左侧箭头只是退出阅读器。图片加载失败时点「重试」。\n纵向阅读时，上下滑动浏览，双击图片放大，再双击还原。回到本话开头后继续下拉，看到「松开加载上一话」再松手。"),
        entry("横向阅读漫画", "漫画阅读器 → 设置图标 → 阅读方向",
            "选从左到右时，点右边缘看下一页，点左边缘看上一页。从右到左时方向相反。两侧各约占屏幕宽度的 15%。\n点中间显示工具栏。工具栏显示时，先点画面收起，再点边缘翻页。亮度也可在「设置」里调整。"),
        entry("查看和更新漫画目录", "漫画阅读器 → 点画面中央 → 目录图标",
            "点目录标题展开或收起长标题，点排序箭头切换排列（向下为正序，向上为倒序），点章节进入阅读。点目录外的画面或按系统返回可关闭目录。\n章节不全时，点刷新图标核对漫画名称、汉化组和发布者，再点「保存并更新」。指定汉化组后，目录只显示匹配该组的章节。")
    ),
    section("小说阅读",
        entry("小说阅读器与章节目录", "小说帖 → 顶栏书本图标",
            "在小说帖顶栏点爱心左侧的书本图标进入阅读。点正文中央显示工具栏，点底部目录图标查看章节。要回论坛原帖，点顶栏中间的小说标题；左侧箭头只是退出阅读器。再次打开读过的小说可续读。\n点排序图标切换正序和倒序，点放大镜输入序号或章节号，再点结果跳转。若显示「目录补全中…」，可稍后再查。"),
        entry("小说阅读设置", "小说阅读器 → 阅读菜单 → 设置图标",
            "点「←→」横向翻页，点「↑↓」纵向滚动。可调整亮度、阅读背景、正文字体、字号、行距和页边距。字体按需下载；阅读背景默认跟随主题。应用的界面字号不影响小说正文。\n横向翻页时，点屏幕左侧四分之一区域翻到上一页，点右侧四分之一区域翻到下一页，点中间区域打开菜单。"),
        entry("阅读时收藏与跳页", "漫画或小说阅读器 → 点屏幕中央",
            "点顶栏右侧的爱心收藏，再点取消收藏。\n拖动底部进度条跳页。漫画进度条对应当前一话。点进度条两侧的按钮切换上一话、下一话或相邻章节。"),
        entry("显示小说插图", "小说阅读器 → 设置图标 → 正文图片",
            "点「显示」后选择「确认开启」，按正文位置加载帖子中的可访问图片。图片较多时加载会变慢，点「关闭」可停止显示。")
    ),
    section("收藏管理",
        entry("收藏", "底栏 → 收藏",
            "点收藏条目打开内容。下拉列表或长按底栏「收藏」同步论坛收藏。条目有更新或检查失败时，点旁边的刷新图标可重新检查。\n长按条目打开菜单。「置顶／取消置顶」只调整本机收藏列表的顺序，不会置顶论坛主题；「清理缓存」只删除离线副本，不会取消收藏。"),
        entry("筛选和查找收藏", "底栏 → 收藏 → 顶部分类名称",
            "点分类名称切换「全部」「小说」「漫画」或「其他」。点放大镜按标题搜索，用空格分隔多个词可查找同时包含这些词的标题。想恢复完整列表，清空搜索词并选「全部」。检查更新失败时，可从「收藏操作」点「重试失败项」。"),
        entry("未识别的收藏", "长按未识别的条目 → 选择类型",
            "按内容点「设为小说」「设为漫画」或「设为其他（过滤）」。如果只是想暂时不显示这条收藏，请用管理模式里的「隐藏」。"),
        entry("检查漫画更新", "长按漫画收藏 → 检查更新",
            "已配置的漫画会直接检查。出现设置窗口时，有标签可选「标签页拉取」或「全局搜索」，无标签时使用搜索。\n搜索时点「＋」可添加第二个关键词。核对漫画名称和关键词后点「开始查询」。若提示冷却，请等倒计时结束再试。"),
        entry("批量管理收藏", "底栏 → 收藏 → 管理收藏",
            "管理模式不需要登录，即使所有收藏都隐藏，也可以进入。点条目选中，再点取消。点「全选」选中当前筛选结果。「隐藏」「显示」「删除」始终显示，不适用时置灰。点「隐藏」后，条目会从普通列表消失。\n想找回隐藏项，重新进入管理模式，选中标有「已隐藏」的条目，点「显示」。删除需要登录，点「删除」并确认会同步删除论坛收藏。")
    ),
    section("浏览历史",
        entry("历史记录", "主页 → 历史记录",
            "点条目重新打开帖子。搜索时可用空格分隔多个关键词，例如作者名和标题中的词。每个词都要能在标题、作者或版块名中找到。\n点日历，用箭头切换月份。点一个有记录的日期选单日，再点另一个日期选范围，点「确定」应用筛选。点列表上方的日期标签可取消筛选。"),
        entry("删除浏览历史", "主页 → 历史记录 → 条目右侧的叉号",
            "点叉号会直接删除这一条。批量删除时，点「管理」后逐条勾选，再点「删除」。右上角的「清空」会删除全部浏览历史，确认前请核对范围。")
    ),
    section("发帖与互动",
        entry("发布投票", "论坛版块 → 右上角＋ → 发布投票",
            "写好标题和正文，至少填两项不同的选项。最多可选 1 项为单选，填 2 或更多为多选。截止天数留空或填 0 表示不限时。提交前核对分类和选项；是否允许发布，以论坛权限为准。"),
        entry("屏蔽主题或楼层", "板块列表 → 长按主题，或帖子详情 → 长按楼层",
            "只想隐藏一条内容，长按他人发布的主题选「屏蔽主题」，或长按具体回复选「屏蔽楼层」。想屏蔽作者时，选「屏蔽用户」。自己的内容不会弹出屏蔽菜单。"),
        entry("发主题、回帖与引用", "板块右上角「＋」；帖子底部「回复主题」；楼层下方「回复」",
            "登录后，在板块点「＋」发主题。点「回复主题」回复整帖，点某层的「回复」会引用该层。正文右下角始终显示字数；直接回复主题至少需要 21 字，未达标时字数为红色，达到后恢复主题色。点自己楼层旁的「编辑」修改内容。作为楼主，点某条回复下的「置顶」，未置顶时确认框显示「置顶」，已置顶时显示「取消置顶」。只影响这一层，不会改变整个主题的排序。\n主题、投票、回复和点评的正文编辑框里点笑脸选择表情，字数实时显示。标题、投票选项、资料和私信等短输入框不显示字数。回复框里点图片按钮最多选 4 张图，点缩略图上的移除按钮取消选择。选图不等于已上传，发表时才上传，且取决于论坛是否允许当前账号上传。点「清空」会同时清除回复草稿和已选图片。"),
        entry("恢复草稿与添加图片", "发帖、编辑帖子或写日志 → 编辑器",
            "重进编辑器时，点「恢复草稿」继续写，或点「丢弃草稿」放弃本地内容。打开论坛原始表单不会带入草稿。\n点「添加图片」上传。需要在正文中插入已上传的图片时，点「图片 #编号」追加图片代码，点旁边的叉号移除。只有公开日志可上传本地图片，图片会保存到论坛默认相册。"),
        entry("点评和投票", "楼层下方 → 点评，或投票帖 → 投票选项",
            "点「点评」输入内容，再点「发表点评」，内容会显示在该楼层下方。点评超过 3 条时，点卡片标题行右上角的「查看更多点评」展开。\n在可投票的帖子里，点选项后再点「提交投票」。部分投票提交后才能看到结果。"),
        entry("楼层评分", "楼层下方的评分卡或「评分」",
            "点击评分卡可查看评分人、分值和理由。评分超过 3 条时，也可点卡片标题行右上角的「查看全部评分」。给他人评分时，点楼层下的「评分」，选择分值，可选预设理由或填写理由，理由框实时显示字数，再点「提交评分」。可用分值和额度由论坛决定。")
    ),
    section("消息与私信",
        entry("消息与提醒", "主页 → 消息",
            "有未读私信或论坛提醒时，底栏的「主页」图标和主页的「消息」按钮会显示红点。消息页的「私信」「提醒」标签及相应未读行也会显示红点。启动应用、切回前台、进入主页或消息页、离开聊天页时会核对未读状态。在前台使用时约每 5 分钟自动核对一次，后台不轮询。浏览论坛时，如果返回的数据带有未读信息，红点也会同步更新。也可以在主页或消息页下拉刷新。点提醒可尝试打开对应记录、主题或楼层。也可从其他用户的个人空间点「发私信」，进入与该用户的会话。"),
        entry("私信会话", "消息 → 私信 → 点会话",
            "打开聊天页或收发消息后，每 5 秒检查一次新私信。没有新消息时，1 分钟后改为每 15 秒，3 分钟后改为每 30 秒，5 分钟后暂停。触碰聊天页或输入文字即可恢复。\n翻看历史时，右下角的数字表示对方发来的新消息条数，点数字可跳到最新消息。\n点输入框旁的笑脸可以选择论坛表情。点「发送」后，消息会先显示「待确认」。如果论坛暂时没有显示这条消息，点「刷新会话」核对，避免重复发送。翻页失败时点「重试翻页」。")
    ),
    section("个人空间",
        entry("空间主题与回复", "主页 → 主题／回复；或他人资料 → 对应入口",
            "点「主题」「回复」「点评」切换内容。同一帖子下有多条回复或点评时，点分组标题打开主题，点具体条目尝试定位对应楼层。"),
        entry("好友、在线成员、访客和足迹", "主页 → 好友 → 切换上方标签",
            "查看各类名单；点用户打开资料。名单为空时可刷新确认。"),
        entry("相册与照片", "个人资料 → 相册 → 选择相册",
            "点「我的相册」「好友的相册」或「随便看看」切换列表。点相册封面查看照片，点缩略图看大图。点大图显示或隐藏切换按钮，双指可缩放。加载失败时点提示重试，私密内容需要相应权限。"),
        entry("留言板", "个人资料 → 留言板",
            "点「写留言」输入内容，再点「发表」。写留言和回复时可点笑脸选择论坛表情。回复已有留言时，点该条旁的「回复」，写好后点「发送」。有权限时可点「删除」并确认。若提示提交未确认，先查看留言板再决定是否重发。")
    ),
    section("日志与记录",
        entry("日志列表", "主页 → 日志；或个人资料 → 日志",
            "点标题阅读全文。有分类时点分类名筛选。在「好友的日志」里，点筛选栏中的好友名只看对方的日志，点「全部好友」恢复。\n长按自己的日志，可按权限选择「置顶」「编辑」或「删除」。已置顶的日志可用同样的方法取消置顶。\n长按他人的日志，可选「屏蔽日志」或「屏蔽用户」。"),
        entry("发布和批量管理日志", "主页 → 日志 → 我的日志",
            "点右上角「＋」写日志，发表前核对分类和可见范围。点管理图标进入多选模式，点日志勾选或取消。\n选好后点「全站」「好友」或「自己」直接更改可见范围。要删除多篇日志，点「删除」并核对数量后确认。"),
        entry("日志详情与评论", "日志列表 → 日志标题",
            "点作者名查看资料。顶栏可收藏或分享日志，有编辑权限时可点「编辑」。点他人日志下方的表态选项即可提交，自己的日志只能查看表态。\n点「回复日志」评论整篇，点某条评论的「回复」回复该用户。评论、回复及编辑评论时可选择论坛表情。点评论者头像或名字可看资料。自己的评论按权限显示编辑和删除，不显示回复；他人的评论只显示论坛允许的操作。"),
        entry("记录与记录评论", "主页 → 记录；或个人资料 → 记录",
            "在自己的记录页点「＋」，输入内容后点「发布」。发布记录和回复时均可点笑脸选择表情。点记录旁的「回复」回应发布者，点评论旁的「回复」回应评论者。点头像或用户名查看资料。\n长按他人的记录，可选「屏蔽记录」或「屏蔽用户」。有删除权限时，点对应记录或评论旁的「删除」并确认。")
    ),
    section("屏蔽管理",
        entry("如何添加屏蔽", "板块／帖子详情／日志／记录 → 长按他人的内容",
            "屏蔽主题：在板块的帖子列表长按一条帖子，点「屏蔽主题」。\n屏蔽楼层：打开帖子，长按那条回复的正文区域，点「屏蔽楼层」。\n屏蔽日志或记录：回到日志或记录列表，长按卡片，点「屏蔽日志」或「屏蔽记录」。\n屏蔽作者：在同一个长按菜单里点「屏蔽用户」。只有能识别作者账号时才会显示这个选项。自己的内容不能屏蔽。"),
        entry("屏蔽管理", "主页 → 屏蔽管理",
            "点分类筛选用户、主题、楼层、日志或记录，也可点放大镜搜索。点用户、主题或楼层条目可尝试打开对应资料或帖子。点条目右边的叉号解除单项屏蔽。点「清空」并确认会移除全部屏蔽项。\n屏蔽或解除屏蔽用户会同步到论坛黑名单。单独屏蔽内容只在本机生效。「主页 → 应用设置 → 论坛屏蔽」可控制是否隐藏已屏蔽内容。")
    ),
    section("主题与字号",
        entry("界面字号", "主页 → 应用设置 → 主题 → 界面字号",
            "拖动滑块选择五档字号之一。小说正文仍由阅读器内的设置独立控制。"),
        entry("主题", "主页 → 应用设置 → 主题",
            "点色样切换配色，点「自动」跟随系统，也可选浅色、深色或纯黑。\n「黑白」合并了原来的月白和墨黑，支持自动、浅色、深色与纯黑。")
    ),
    section("应用设置与备份",
        entry("应用设置", "主页 → 应用设置",
            "管理简繁体、界面字号、网络与 DNS、论坛屏蔽和缓存。右上角可恢复原始设置，不会清除收藏、历史记录和备份。"),
        entry("自定义 DNS 地址", "主页 → 应用设置 → 自定义 DNS",
            "打开右侧开关，在弹窗中输入 IP 地址或 DoH 地址，点「保存」。之后点「自定义 DNS 地址」可以修改。清空地址后保存可恢复默认解析。"),
        entry("备份管理", "主页 → 应用设置 → 备份管理",
            "换机、重装或从 300 Lite 迁移前，先在旧 App 点「导出备份」。备份不会自动迁移，别先卸载旧版。草稿、缓存和登录状态不随备份迁移。\n在 300 Plus 的「备份管理」点「导入备份」，选择导出的 ZIP。导入会覆盖已有的本地数据；确认前可先备份当前数据。完成后按提示重启。"),
        entry("手动清理缓存", "主页 → 应用设置 → 自动清理缓存",
            "点这一行的文字查看缓存大小，确认后清理。右侧开关用于开启或关闭定期清理。只清理一部作品时，到「收藏」长按对应条目，选「清理缓存」。")
    ),
    section("更新与支持",
        entry("检查更新", "主页 → 应用设置 → 检查更新",
            "点「手动检查更新」立即查询。打开「自动检查更新」后，应用会在启动时检查。\n发现新版本后点「下载并安装」。如果系统要求安装权限，按提示授权后返回即可继续。安装成功、失败或取消后会清理安装包；失败时选择「手动下载」前往 GitHub。也可点「版本发布」打开 GitHub 下载页。"),
        entry("反馈建议与错误日志", "主页 → 应用设置 → 反馈建议",
            "点「错误日志」，再点日期查看当天的记录。点「复制」复制内容，点「删除」删除当天日志。列表右上角可清空全部日志。\n点「前往 GitHub 提交 issue」打开反馈页。若提示日志已复制，粘贴到正文后先检查日志和设备信息，移除私人内容再提交。"),
        entry("支持项目", "主页 → 支持项目",
            "点「微信赞赏」后，长按赞赏码保存图片，再用微信扫一扫识别。也可选择爱发电或 GitHub。支持完全自愿，不影响应用功能。")
    )
)
