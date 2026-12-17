package org.shirakawatyu.yamibo.novel.ui.vm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.shirakawatyu.yamibo.novel.bean.SignCalendarDay
import org.shirakawatyu.yamibo.novel.bean.SignPageData
import org.shirakawatyu.yamibo.novel.repository.SignRepository
import org.shirakawatyu.yamibo.novel.util.AutoSignManager
import org.shirakawatyu.yamibo.novel.util.TodaySignStatus
import java.util.Calendar
import java.util.TimeZone

internal fun computeSignStreak(signedDates: Set<Int>, today: Int): Int {
    if (signedDates.isEmpty() || today <= 0) return 0
    val cal = Calendar.getInstance(TimeZone.getTimeZone("GMT+08:00")).apply {
        isLenient = false
        clear()
        set(today / 10000, (today / 100 % 100) - 1, today % 100)
    }
    fun currentIntDate(): Int =
        cal.get(Calendar.YEAR) * 10000 + (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
    // 与 Kuri 一致：今天还没打卡时从昨天算起；今天已打卡从今天算起。
    if (currentIntDate() !in signedDates) {
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    var streak = 0
    while (currentIntDate() in signedDates) {
        streak++
        cal.add(Calendar.DAY_OF_YEAR, -1)
    }
    return streak
}

internal fun boundedSignMonth(year: Int, month: Int, today: Int): Pair<Int, Int> {
    val currentYear = today / 10000
    val currentMonth = today / 100 % 100
    val valid = year > 0 && month in 1..12 &&
        (year < currentYear || year == currentYear && month <= currentMonth)
    return if (valid) year to month else currentYear to currentMonth
}

data class SignPageState(
    val today: Int = AutoSignManager.getServerTodayPublic().replace("-", "").toInt(),
    val year: Int = today / 10000,
    val month: Int = today / 100 % 100,
    val signedDates: Set<Int> = emptySet(),
    val details: SignPageData? = null,
    val loading: Boolean = false,
    val error: String? = null
) {
    val canGoToNextMonth: Boolean get() = year.toLong() * 100 + month < today / 100
    val signedToday get() = today in signedDates || details?.signedToday == true
    val streakDays: Int
        get() = computeSignStreak(
            signedDates = if (signedToday) signedDates + today else signedDates,
            today = today
        )

    fun calendar(): List<SignCalendarDay?> {
        val first = Calendar.getInstance(TimeZone.getTimeZone("GMT+08:00")).apply {
            clear()
            set(year, month - 1, 1)
        }
        val offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val pluginDays = details?.takeIf { it.year == year && it.month == month }
            ?.calendar?.filterNotNull()?.associateBy { it.day }.orEmpty()
        return buildList {
            repeat(offset) { add(null) }
            for (day in 1..first.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                val date = year * 10000 + month * 100 + day
                val pluginDay = pluginDays[day]
                add(SignCalendarDay(
                    day = day,
                    signed = date in signedDates || pluginDay?.signed == true || (date == today && signedToday),
                    today = date == today,
                    holiday = pluginDay?.holiday.orEmpty()
                ))
            }
        }
    }
}

class SignPageVM(
    private val repository: SignRepository = SignRepository()
) : ViewModel() {
    private val _state = MutableStateFlow(SignPageState())
    val state = _state.asStateFlow()
    private var request: Job? = null
    private var account: Int? = null

    fun load(year: Int = state.value.year, month: Int = state.value.month) {
        request?.cancel()
        val hash = AutoSignManager.getCurrentAccountHash()
        val date = AutoSignManager.getServerTodayPublic()
        val today = date.replace("-", "").toInt()
        val (safeYear, safeMonth) = boundedSignMonth(year, month, today)
        val capturedDetails = SignRepository.getCapturedDetails(hash)
        val previous = state.value
        _state.value = if (account != hash || previous.today != today) {
            SignPageState(today = today, details = capturedDetails, loading = true)
        } else {
            previous.copy(
                year = safeYear,
                month = safeMonth,
                details = previous.details ?: capturedDetails,
                loading = true,
                error = null
            )
        }
        account = hash
        val target = state.value
        request = viewModelScope.launch {
            // 公告、全站记录与打卡动态仅作补充，验证或超时不影响月历与直接打卡入口。
            launch {
                try {
                    val details = repository.getDetails(target.year, target.month)
                    if (hash == AutoSignManager.getCurrentAccountHash()) {
                        _state.value = state.value.copy(details = details)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 保留当前账号已捕获的可见网页快照，不清空已有全站记录。
                    if (hash == AutoSignManager.getCurrentAccountHash()) {
                        val fallback = state.value.details ?: SignRepository.getCapturedDetails(hash)
                        _state.value = state.value.copy(details = fallback)
                    }
                }
            }
            try {
                if (hash != null && AutoSignManager.getCachedTodaySignStatus(hash, date) == TodaySignStatus.SIGNED &&
                    hash == AutoSignManager.getCurrentAccountHash()) {
                    _state.value = state.value.copy(signedDates = state.value.signedDates + today)
                }
                repository.signedDates(target.year, target.month).collect { dates ->
                    if (hash != AutoSignManager.getCurrentAccountHash() ||
                        date != AutoSignManager.getServerTodayPublic()) {
                        _state.value = SignPageState(error = "账号或日期已变化，请下拉刷新。")
                        throw CancellationException()
                    }
                    _state.value = state.value.copy(signedDates = state.value.signedDates + dates)
                    if (hash != null && today in dates) {
                        AutoSignManager.saveTodaySignStatus(hash, date, TodaySignStatus.SIGNED)
                    }
                }
                _state.value = state.value.copy(loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = if (hash != AutoSignManager.getCurrentAccountHash()) {
                    SignPageState(error = "账号已变化，请下拉刷新。")
                } else {
                    state.value.copy(
                        loading = false,
                        error = "积分流水未能完整加载，打卡记录可能不全。可下拉刷新。"
                    )
                }
            }
        }
    }
}
