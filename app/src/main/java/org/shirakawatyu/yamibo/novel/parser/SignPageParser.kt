package org.shirakawatyu.yamibo.novel.parser

import org.jsoup.Jsoup
import org.shirakawatyu.yamibo.novel.bean.SignCalendarDay
import org.shirakawatyu.yamibo.novel.bean.SignPageData
import org.shirakawatyu.yamibo.novel.bean.SignRecord
import java.util.Calendar
import java.util.TimeZone

internal data class SignCreditPage(
    val signedDates: Set<Int>,
    val oldestDate: Int?,
    val hasMore: Boolean
)

object SignPageParser {
    private val creditDate = Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})(?:\s|$)""")

    // 流水时间已是论坛当地时间，只取年月日，不按设备时区换算。
    internal fun parseCredits(html: String, page: Int): SignCreditPage {
        val doc = Jsoup.parse(html, ORIGIN)
        val rows = doc.select("li:has(.mtime):has(.xi1)")
        val logTab = doc.selectFirst("a[href*='ac=credit'][href*='op=log']")
        check(rows.isNotEmpty() || (logTab != null && doc.selectFirst(".mtime, .xi1") == null)) {
            "未能读取积分流水"
        }
        val pager = doc.selectFirst(".pg")
        val current = pager?.selectFirst("strong")?.text()?.trim()?.toIntOrNull() ?: 1
        check(current == page) { "积分流水页码不匹配" }
        val total = pager?.selectFirst("label span[title]")?.attr("title")
            ?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }
        val hasMore = (total != null && current < total) || pager?.selectFirst("a.nxt[href]") != null
        val signedDates = mutableSetOf<Int>()
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+08:00")).apply {
            isLenient = false
            clear()
        }
        val dates = rows.map { row ->
            val name = row.selectFirst("p > span")?.text()?.trim().orEmpty()
            val time = row.selectFirst(".mtime")?.text()?.trim().orEmpty()
            val match = checkNotNull(creditDate.find(time)) { "无法识别积分流水日期" }
            val (year, month, day) = match.groupValues.drop(1).map(String::toInt)
            calendar.set(year, month - 1, day)
            check(name.isNotEmpty() && runCatching { calendar.timeInMillis }.isSuccess) {
                "积分流水记录不完整"
            }
            val date = year * 10000 + month * 100 + day
            if ("打卡" in name || "签到" in name || "簽到" in name) signedDates.add(date)
            date
        }
        return SignCreditPage(signedDates, dates.minOrNull(), hasMore)
    }

    private const val ORIGIN = "https://bbs.yamibo.com"
    private val monthPattern = Regex("(\\d{4})年\\s*(\\d{1,2})月")

    fun parse(html: String): SignPageData {
        val document = Jsoup.parse(html, ORIGIN)
        val monthMatch = monthPattern.find(
            document.selectFirst("#tablehead th")?.text().orEmpty()
        ) ?: throw IllegalStateException("签到月历内容为空")
        val year = monthMatch.groupValues[1].toInt()
        val month = monthMatch.groupValues[2].toInt()
        val signButton = document.selectFirst(".signbtn a")
        val statusText = signButton?.text()?.trim().orEmpty()
        val signedToday = statusText.contains("已打卡") || statusText.contains("已签到") ||
            statusText.contains("已簽到")
        val announcementTitle = document.select(".hui-common-title-txt")
            .firstOrNull { it.text().trim() == "打卡公告" }
        val announcement = announcementTitle
            ?.parent()
            ?.nextElementSibling()
            ?.text()
            ?.trim()
            .orEmpty()
        val calendar = document.select("#tablebody tbody").firstOrNull()
            ?.select("tr > td")
            ?.map { cell ->
                val dayElement = cell.selectFirst(".day") ?: return@map null
                val day = dayElement.text().trim().toIntOrNull() ?: return@map null
                SignCalendarDay(
                    day = day,
                    signed = dayElement.hasClass("on"),
                    today = dayElement.hasClass("today"),
                    holiday = cell.selectFirst(".holiday")?.text()?.trim().orEmpty()
                )
            }
            .orEmpty()
        val records = document.select("#tblist .hui-media-content").mapNotNull { item ->
            val author = item.selectFirst("a[href*='uid=']") ?: return@mapNotNull null
            val lines = item.select("p").map { it.text().trim() }
            fun value(label: String): String = lines.firstOrNull { it.startsWith(label) }
                ?.substringAfter("：")
                ?.substringBefore("今日已打卡")
                ?.trim()
                .orEmpty()
            SignRecord(
                uid = Regex("[?&]uid=(\\d+)").find(author.attr("href"))
                    ?.groupValues?.getOrNull(1).orEmpty(),
                username = author.text().trim(),
                level = value("打卡等级"),
                totalDays = value("总天数"),
                monthDays = value("月天数"),
                totalReward = value("总奖励"),
                lastReward = value("上次奖励"),
                lastSignTime = value("上次打卡时间")
            )
        }
        val statsTitle = document.select(".hui-common-title-txt")
            .firstOrNull { it.text().trim() == "我的打卡动态" }
        val myStats = statsTitle
            ?.parent()
            ?.nextElementSibling()
            ?.select(".hui-list-text")
            ?.map { it.text().trim() }
            ?.filter(String::isNotBlank)
            .orEmpty()
        return SignPageData(
            year = year,
            month = month,
            statusText = statusText.ifBlank { if (signedToday) "今日已打卡" else "点击打卡" },
            signedToday = signedToday,
            actionUrl = signButton?.absUrl("href").orEmpty(),
            announcement = announcement,
            calendar = calendar,
            records = records,
            myStats = myStats
        )
    }
}
