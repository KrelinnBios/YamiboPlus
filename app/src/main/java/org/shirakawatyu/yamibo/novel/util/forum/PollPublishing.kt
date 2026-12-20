package org.shirakawatyu.yamibo.novel.util.forum

internal const val MAX_POLL_OPTIONS = 20
internal const val MAX_POLL_OPTION_LENGTH = 80

internal data class PollDraft(
    val options: List<String> = listOf("", ""),
    val maxChoices: String = "1",
    val expiration: String = ""
) {
    fun validate(): PollSubmission {
        val clean = options.map(String::trim)
        require(clean.size in 2..MAX_POLL_OPTIONS && clean.all {
            it.isNotBlank() && it.length <= MAX_POLL_OPTION_LENGTH && '\n' !in it && '\r' !in it
        }) { "请填写 2–20 个投票选项，每项最多 80 字，不留空项" }
        require(clean.distinct().size == clean.size) { "投票选项不能重复" }
        val choices = maxChoices.trim().toIntOrNull()
        require(choices != null && choices in 1..clean.size) { "最多可选项数不能超过选项总数" }
        val days = expiration.trim().ifEmpty { "0" }.toIntOrNull()
        require(days != null && days in 0..365) { "截止天数请填 0–365，0 表示不设截止" }
        return PollSubmission(clean, choices, days)
    }
}

internal data class PollSubmission(
    val options: List<String>,
    val maxChoices: Int,
    val expirationDays: Int
)
