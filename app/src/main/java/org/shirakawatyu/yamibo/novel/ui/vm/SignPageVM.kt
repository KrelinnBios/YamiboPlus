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
import org.shirakawatyu.yamibo.novel.repository.SignCalendarSnapshot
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
    val signedToday get() = today in signedDates || details?.let { it.year * 100 + it.month == today / 100 && it.signedToday } == true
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
    private var account: String? = null

    fun load(year: Int = state.value.year, month: Int = state.value.month, forceRefresh: Boolean = false) {
        request?.cancel()
        val hash = AutoSignManager.getCurrentAccountHash()
        val date = AutoSignManager.getServerTodayPublic()
        val today = date.replace("-", "").toInt()
        val previous = state.value
        val changed = account != hash || previous.today != today
        val (safeYear, safeMonth) = boundedSignMonth(
            if (changed) today / 10000 else year,
            if (changed) today / 100 % 100 else month,
            today
        )
        account = hash
        if (hash == null) {
            _state.value = SignPageState(today = today, error = "请先登录。")
            return
        }
        val captured = SignRepository.getCapturedDetails(hash, date)
        _state.value = if (changed) {
            SignPageState(today = today, details = captured, loading = true)
        } else {
            previous.copy(year = safeYear, month = safeMonth, details = captured ?: previous.details, loading = true, error = null)
        }
        fun ensureCurrent() {
            if (hash != AutoSignManager.getCurrentAccountHash() || date != AutoSignManager.getServerTodayPublic()) {
                _state.value = SignPageState(error = "账号或日期已变化，请下拉刷新。")
                throw CancellationException()
            }
        }
        request = viewModelScope.launch {
            val cache = try {
                val existing = repository.getCachedSnapshot(hash, today)
                if (!forceRefresh && existing?.covers(safeYear, safeMonth) != true &&
                    safeYear * 100 + safeMonth == today / 100 &&
                    AutoSignManager.getCachedTodaySignStatus(hash, date) != null) {
                    repository.warmTodayCalendar(hash) ?: existing
                } else existing
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            ensureCurrent()
            val signedToday = AutoSignManager.getCachedTodaySignStatus(hash, date) == TodaySignStatus.SIGNED
            ensureCurrent()
            _state.value = state.value.copy(signedDates = state.value.signedDates + cache?.signedDates.orEmpty() +
                if (signedToday) setOf(today) else emptySet())
            if (!forceRefresh && cache?.covers(safeYear, safeMonth) == true) {
                _state.value = state.value.copy(loading = false)
                return@launch
            }
            val detailsJob = launch {
                try {
                    val details = repository.getDetails(safeYear, safeMonth)
                    ensureCurrent()
                    val pluginDates = details.calendar.filterNotNull().filter { it.signed }
                        .map { details.year * 10000 + details.month * 100 + it.day }.filter { it <= today }
                    _state.value = state.value.copy(details = details, signedDates = state.value.signedDates + pluginDates)
                    if (state.value.signedToday) AutoSignManager.saveTodaySignStatus(hash, date, TodaySignStatus.SIGNED)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ensureCurrent()
                }
            }
            try {
                val confirmedDates = mutableSetOf<Int>()
                repository.signedDates(safeYear, safeMonth).collect { dates ->
                    ensureCurrent()
                    confirmedDates.addAll(dates.filter { it <= today })
                    _state.value = state.value.copy(signedDates = state.value.signedDates + confirmedDates)
                    if (today in dates) AutoSignManager.saveTodaySignStatus(hash, date, TodaySignStatus.SIGNED)
                }
                detailsJob.join()
                ensureCurrent()
                runCatching {
                    repository.storeSnapshot(hash, SignCalendarSnapshot(today, safeYear * 100 + safeMonth, state.value.signedDates))
                }.onFailure { if (it is CancellationException) throw it }
                if (state.value.signedToday) AutoSignManager.saveTodaySignStatus(hash, date, TodaySignStatus.SIGNED)
                _state.value = state.value.copy(loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureCurrent()
                _state.value = state.value.copy(loading = false, error = "积分流水未完整加载，打卡记录可能不全，请下拉刷新。")
            }
        }
    }
}