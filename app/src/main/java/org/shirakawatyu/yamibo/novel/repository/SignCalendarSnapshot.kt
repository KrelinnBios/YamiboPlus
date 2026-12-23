package org.shirakawatyu.yamibo.novel.repository

/** Coverage denotes a completely loaded credit history from this month to today. */
internal data class SignCalendarSnapshot(
    val today: Int,
    val earliestMonth: Int,
    val signedDates: Set<Int>
) {
    fun covers(year: Int, month: Int): Boolean =
        month in 1..12 && year * 100 + month in earliestMonth..(today / 100)

    fun merge(other: SignCalendarSnapshot): SignCalendarSnapshot {
        require(today == other.today)
        return SignCalendarSnapshot(today, minOf(earliestMonth, other.earliestMonth), signedDates + other.signedDates)
    }

    fun encode(): String = "$today|$earliestMonth|" + signedDates.sorted().joinToString(",")

    companion object {
        fun decode(value: String, today: Int): SignCalendarSnapshot? {
            val parts = value.split('|')
            if (parts.size != 3 || parts[0].toIntOrNull() != today) return null
            val month = parts[1].toIntOrNull() ?: return null
            if (month !in 101..(today / 100) || month % 100 !in 1..12) return null
            val dates = if (parts[2].isEmpty()) emptySet() else {
                parts[2].split(',').map {
                    val date = it.toIntOrNull() ?: return null
                    if (date !in 10101..today || date / 100 % 100 !in 1..12 || date % 100 !in 1..31) return null
                    date
                }.toSet()
            }
            return SignCalendarSnapshot(today, month, dates)
        }
    }
}