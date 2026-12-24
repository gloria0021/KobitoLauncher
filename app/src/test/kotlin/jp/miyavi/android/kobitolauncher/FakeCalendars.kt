package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarReader
import jp.miyavi.android.kobitolauncher.core.calendar.EventInstance
import kotlinx.coroutines.flow.MutableSharedFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** 端末のカレンダーの代わり。予定は架空。 */
class FakeCalendars(var allowed: Boolean = true) : CalendarReader {
    var reads = 0
    /** 端末のカレンダーが応えない。 */
    var broken = false
    val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val list = mutableListOf(
        CalendarInfo(1, "me@example.com", 0xFF4285F4.toInt(), "me@example.com", "com.google", true, "k-me"),
        CalendarInfo(2, "教室", 0xFFF4511E.toInt(), "me@example.com", "com.google", false, "k-school"),
    )
    val events = mutableListOf<EventInstance>()
    private var next = 1L

    fun add(title: String, from: Double, to: Double, calendar: Long, color: Long? = null, day: LocalDate = DAY) {
        val start = day.atStartOfDay(ZONE).toInstant()
        fun at(h: Double) = start.plusSeconds((h * 3600).toLong())
        events += EventInstance(next++, calendar, title, at(from), at(to), false, color?.toInt() ?: list.first { it.id == calendar }.color, ownColor = color != null)
    }

    fun allDay(title: String, calendar: Long, day: LocalDate = DAY) {
        events += EventInstance(next++, calendar, title, day.atStartOfDay(ZoneOffset.UTC).toInstant(), day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), true, 0xFFF6BF26.toInt(), ownColor = true)
    }

    /** モックと同じ 1 日。 */
    fun fill() = apply {
        allDay("燃えるゴミの日", 1)
        add("朝のランニング", 7.5, 8.25, 1); add("歯医者", 10.0, 11.0, 1, 0xFFE67C73); add("友人とランチ", 12.5, 14.0, 1, 0xFFB39DDB); add("荷物の受け取り", 16.0, 16.5, 1, 0xFF33B679); add("クリスマスの夕食", 19.0, 21.0, 1, 0xFFF6BF26)
        add("カリキュラム会議", 10.0, 12.0, 2, 0xFF8E24AA); add("資料レビュー", 10.5, 11.75, 2, 0xFF0B8043); add("体験レッスン", 13.0, 14.5, 2); add("教材づくり", 13.5, 15.5, 2, 0xFF039BE5); add("通常クラス", 16.0, 17.5, 2, 0xFF009688); add("上級クラス", 18.0, 19.5, 2, 0xFFD81B60)
        add("買い物", 11.0, 13.0, 1, day = DAY.plusDays(1))
    }

    override fun granted() = allowed
    override fun calendars() = if (allowed) list.toList() else emptyList()
    override suspend fun instances(from: Instant, to: Instant, calendarIds: Set<Long>): List<EventInstance> { reads++; check(!broken); return events.filter { it.calendarId in calendarIds && it.begin < to && it.end > from } }
    override fun changes() = changed

    companion object {
        val ZONE: ZoneId = ZoneId.of("Asia/Tokyo")
        val DAY: LocalDate = LocalDate.of(2026, 12, 24)
        fun at(h: Int, m: Int = 0): Instant = DAY.atTime(h, m).atZone(ZONE).toInstant()
    }
}
