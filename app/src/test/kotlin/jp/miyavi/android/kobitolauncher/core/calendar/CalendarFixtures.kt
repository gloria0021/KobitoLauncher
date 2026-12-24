package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

val TOKYO: ZoneId = ZoneId.of("Asia/Tokyo")
val DAY: LocalDate = LocalDate.of(2026, 12, 14)

/** [DAY] の東京の時刻。h は 24 以上も可（翌日）。 */
fun at(h: Int, m: Int = 0, day: LocalDate = DAY, zone: ZoneId = TOKYO): Instant =
    day.atStartOfDay(zone).plusHours(h.toLong()).plusMinutes(m.toLong()).toInstant()

private var nextId = 1L

fun ev(
    title: String,
    begin: Instant,
    end: Instant,
    calendarId: Long = 1,
    response: Response = Response.Accepted,
    canceled: Boolean = false,
    color: Long? = null,
): EventInstance = EventInstance(nextId++, calendarId, title, begin, end, false, color?.toInt() ?: colorOf(calendarId), response, canceled)

/** カレンダーごとの色（Google カレンダーのピーコック・セージ・トマト）。 */
fun colorOf(calendarId: Long): Int = when (calendarId) {
    2L -> 0xFF33B679.toInt()
    3L -> 0xFFE67C73.toInt()
    else -> 0xFF039BE5.toInt()
}

/** 終日の予定。[first]〜[last] の日付（両端を含む）。保存は UTC の 0:00。 */
fun allDay(title: String, first: LocalDate, last: LocalDate = first, calendarId: Long = 1, color: Long = 0xFF33B679): EventInstance =
    EventInstance(
        nextId++, calendarId, title,
        first.atStartOfDay(ZoneOffset.UTC).toInstant(),
        last.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(),
        true, color.toInt(),
    )

fun agenda(vararg e: EventInstance, day: LocalDate = DAY, zone: ZoneId = TOKYO, calendars: Set<Long> = setOf(1, 2, 3)): DayAgenda =
    AgendaBuilder.build(e.toList(), day, zone, calendars)
