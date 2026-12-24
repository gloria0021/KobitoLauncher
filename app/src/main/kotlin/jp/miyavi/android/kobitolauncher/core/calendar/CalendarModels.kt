package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 端末にある 1 つのカレンダー。[key] は端末を替えても同じになる見分けの値（[CalendarKeys]）。設定にはこれを書き、[id] は書かない。
 */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val color: Int,
    val accountName: String,
    val accountType: String,
    val isPrimary: Boolean,
    val key: String = id.toString(),
    /** カレンダーのアプリで表示にしてあるか。 */
    val visible: Boolean = true,
    /** 設定にこの値で残っていても、同じカレンダーとみなす（[CalendarKeys]）。 */
    val alias: String? = null,
) {
    fun isIn(keys: Set<String>): Boolean = key in keys || alias != null && alias in keys
    fun colorIn(colors: Map<String, Int>): Int? = colors[key] ?: alias?.let { colors[it] }
}

/** 予定への自分の返事。`CalendarContract.Attendees.ATTENDEE_STATUS_*` に対応する。 */
enum class Response { None, Accepted, Declined, NeedsAction, Tentative }

/**
 * 1 日の中の予定の 1 回（繰り返しは展開済み）。
 * 終日の予定の [begin] / [end] は UTC の 0:00 を指す（CalendarContract の決まり）。
 */
data class EventInstance(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val begin: Instant,
    val end: Instant,
    val allDay: Boolean,
    val color: Int,
    val response: Response = Response.None,
    val canceled: Boolean = false,
    /** 予定の ID（iCalendar の UID）。招待で共有された同じ予定は、別のカレンダーでも同じ。 */
    val uid: String? = null,
    /** ほかのカレンダーに入った同じ予定（[EventMerge]）。手前のこれに重ねて見せる。 */
    val others: List<EventInstance> = emptyList(),
    /** 予定自身に色が付いている（カレンダーの色を設定で変えても、この色のまま）。 */
    val ownColor: Boolean = false,
) {
    /** まとめた予定のカレンダー（手前が先頭）。 */
    val calendarIds: List<Long> get() = listOf(calendarId) + others.map { it.calendarId }
}

/** 時刻のある予定のうち、ある日の 0:00〜24:00 に掛かる部分。 */
data class TimedSlice(
    val instance: EventInstance,
    val visibleStart: Instant,
    val visibleEnd: Instant,
) {
    val startsBeforeDay: Boolean get() = instance.begin < visibleStart
    val endsAfterDay: Boolean get() = instance.end > visibleEnd
}

/** ある日の、あるビューの予定。 */
data class DayAgenda(
    val date: LocalDate,
    val zone: ZoneId,
    val allDay: List<EventInstance>,
    val timed: List<TimedSlice>,
) {
    val isEmpty: Boolean get() = allDay.isEmpty() && timed.isEmpty()
}
