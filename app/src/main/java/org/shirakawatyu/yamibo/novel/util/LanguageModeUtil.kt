package org.shirakawatyu.yamibo.novel.util

import android.content.Context
import android.content.res.Configuration
import android.webkit.CookieManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import org.shirakawatyu.yamibo.novel.util.reader.ChineseConvertUtil
import java.util.Locale

val LocalLanguageMode = staticCompositionLocalOf { LanguageModeUtil.SIMPLIFIED }

@Composable
fun localizedUiText(simplifiedText: String): String {
    val mode = LanguageModeUtil.normalize(LocalLanguageMode.current)
    if (mode != LanguageModeUtil.TRADITIONAL) return simplifiedText
    return remember(mode, simplifiedText) { LanguageModeUtil.displayText(simplifiedText) }
}

object LanguageModeUtil {
    const val SIMPLIFIED = "zh-hans"
    const val TRADITIONAL = "zh-hant"
    @Volatile private var displayContext: Context? = null
    @Volatile private var displayMode: String = SIMPLIFIED

    private val COMMON_UI_LABELS = listOf(
        "首页", "漫画", "收藏", "论坛", "主页", "搜索", "设置", "主题", "简繁切换",
        "简体中文", "繁体中文", "切换简体/繁体中文", "网络优化", "自定义 DNS", "历史记录",
        "屏蔽管理", "应用设置", "支持项目", "退出登录", "常用功能", "全部", "最新回复",
        "热门", "精华", "新帖", "置顶", "子板块", "主题", "今日", "排名", "查看",
        "回复", "最后回复", "暂无回复", "上一页", "下一页", "跳转页码", "页码", "跳转",
        "取消", "确定", "关闭", "保存", "返回", "重试", "刷新页面", "回复主题", "主题已关闭",
        "修改于", "只看楼主", "评分", "点评", "分享", "管理", "编辑", "删除", "楼主",
        "投票", "单选投票", "多选投票", "提交投票", "投票后显示结果", "查看全部评分",
        "用户名", "时间", "理由", "暂无评分明细", "总计", "评分分值", "预设理由", "选择理由",
        "评分理由（可选）", "提交评分", "点评内容会显示在该楼层下方", "请输入点评内容",
        "发表点评", "请输入回复内容", "发表回复", "请输入评论内容", "搜索论坛", "输入帖子关键词",
        "没有可显示的搜索结果", "我收藏的版块", "个板块", "置顶帖子", "展开或折叠子板块",
        "收起置顶帖子", "展开置顶帖子", "这个板块暂时没有主题", "主题已按屏蔽设置隐藏",
        "论坛暂时无法打开", "在浏览器中验证", "今日评分额度已用完或暂无可用分值", "重新加载",
        "评分信息加载失败", "评分明细加载失败", "匿名", "未知用户", "请输入标题", "输入标题",
        "输入正文", "正文（HTML）", "分类", "可见范围", "发布动态", "禁止评论",
        "打开论坛原始表单（不带入草稿）", "发表", "保存修改", "正在提交…", "退出后草稿保留在本机",
        "有一份未提交的本地草稿。恢复后请核对内容和可见范围。", "恢复草稿", "丢弃草稿",
        "未选择", "请选择", "好友", "我的好友", "在线成员", "我的访客", "我的足迹", "消息",
        "私信", "提醒", "日志", "记录", "相册", "留言板", "搜索当前版区漫画", "中文漫画", "漫画图源",
        "支持组合查询", "清除", "清空搜索",
        "点评", "签到", "去打卡", "今日未打卡", "今日已打卡", "连续打卡", "天",
        "全站最近打卡", "查看全站打卡", "管理日志", "新增", "添加图片", "发表于", "楼",
        "票", "共有", "人参与", "收起", "查看更多点评", "正在加载更多点评…",
        "我的主题", "我的回复", "我的点评", "我的日志", "好友的日志", "随便看看",
        "我和好友的记录", "我的记录", "全部好友", "编辑", "删除", "已置顶", "置顶", "取消置顶"
    )

    fun normalize(mode: String?): String {
        return when (mode?.lowercase()) {
            TRADITIONAL, "zh-tw", "zh-hk", "traditional", "繁體中文", "繁体中文" -> TRADITIONAL
            else -> SIMPLIFIED
        }
    }

    fun acceptLanguageHeader(mode: String?): String {
        return if (normalize(mode) == TRADITIONAL) {
            "zh-Hant,zh-TW;q=0.9,zh;q=0.8,en-US;q=0.7,en;q=0.6"
        } else {
            "zh-Hans,zh-CN;q=0.9,zh;q=0.8,en-US;q=0.7,en;q=0.6"
        }
    }

    fun readerTranslationMode(mode: String?): Int {
        return if (normalize(mode) == TRADITIONAL) 2 else 1
    }

    /**
     * 仅更新内存显示模式，不触发 Chromium CookieManager 初始化。
     */
    fun setDisplayMode(mode: String?) {
        displayMode = normalize(mode)
    }

    fun currentDisplayMode(): String = displayMode

    /**
     * 在后台线程预热常用 UI 文案到繁体缓存，避免切到繁体时主线程多次创建 OpenCC 实例。
     */
    fun prewarmCommonUiLabels(context: Context, mode: String) {
        val normalized = normalize(mode)
        if (normalized != TRADITIONAL) return
        val appContext = context.applicationContext
        displayContext = appContext
        ChineseConvertUtil.toTraditionalBatch(COMMON_UI_LABELS, appContext)
    }

    /**
     * 用于硬编码简体界面文案：简体模式下零 OpenCC 开销直接返回原文，繁体模式再走 OpenCC。
     */
    fun uiText(simplifiedText: String): String =
        if (displayMode == TRADITIONAL) displayText(simplifiedText) else simplifiedText

    /**
     * 转换原生界面和原生解析结果中的可见文本。
     * 网络请求的语言参数仍然保留，OpenCC 负责兜底处理论坛未按语言返回的内容。
     */
    fun displayText(text: String): String {
        val context = displayContext ?: return text
        return if (displayMode == TRADITIONAL) {
            ChineseConvertUtil.toTraditional(text, context)
        } else {
            ChineseConvertUtil.toSimplified(text, context)
        }
    }

    /** 按行批量转换短文本，并同时填充单项缓存。 */
    internal fun displayLabels(fields: Set<String>): Map<String, String> {
        if (fields.isEmpty()) return emptyMap()
        val context = displayContext ?: return fields.associateWith { it }
        return if (displayMode == TRADITIONAL) {
            ChineseConvertUtil.toTraditionalBatch(fields, context)
        } else {
            ChineseConvertUtil.toSimplifiedBatch(fields, context)
        }
    }
    internal fun displayForumPostTexts(fields: Set<String>): Map<String, String> {
        if (fields.isEmpty()) return emptyMap()
        val context = displayContext ?: return fields.associateWith { it }
        return ChineseConvertUtil.convertForumScriptBatch(fields, displayMode == TRADITIONAL, context)
    }

    fun applyForumCookies(mode: String?, currentUrl: String? = null) {
        val normalized = normalize(mode)
        displayMode = normalized
        val target = if (normalized == TRADITIONAL) "traditional" else "simplified"
        val flag = if (normalized == TRADITIONAL) "hant" else "hans"
        val cookieValues = listOf(
            "yamibo_language=$normalized; path=/; max-age=31536000; SameSite=Lax",
            "yamibo_language_mode=$normalized; path=/; max-age=31536000; SameSite=Lax",
            "yamiOpenCCMode=$target; path=/; max-age=31536000; SameSite=Lax",
            "yamiOpenCC=$flag; path=/; max-age=31536000; SameSite=Lax",
        )
        val urls = buildList {
            add("https://bbs.yamibo.com/")
            add("https://yamibo.com/")
            if (!currentUrl.isNullOrBlank()) add(currentUrl)
        }
        try {
            val cookieManager = CookieManager.getInstance()
            urls.distinct().forEach { url ->
                cookieValues.forEach { cookie -> cookieManager.setCookie(url, cookie) }
            }
            cookieManager.flush()
        } catch (_: Exception) {}
    }

    fun applyLocale(context: Context, mode: String?) {
        val normalized = normalize(mode)
        displayContext = context.applicationContext
        displayMode = normalized
        val locale = if (normalized == TRADITIONAL) Locale("zh", "TW") else Locale("zh", "CN")
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }
}
