package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** 予定の一覧から、ある日・あるグループの [DayAgenda] を作る（research R2）。 */
object AgendaBuilder {

    /**
     * 端末のカレンダーへ問い合わせる範囲。終日の予定は UTC の日付で保存されているので、
     * 端末のタイムゾーンの 1 日より前後に 1 日ずつ広げて取り、[build] で絞る。
     */
    fun queryWindow(date: LocalDate, zone: ZoneId): Pair<Instant, Instant> =
        date.minusDays(1).atStartOfDay(zone).toInstant() to date.plusDays(2).atStartOfDay(zone).toInstant()

    fun build(
        instances: List<EventInstance>,
        date: LocalDate,
        zone: ZoneId,
        calendarIds: Set<Long>,
    ): DayAgenda {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        // 別々のカレンダーに入った同じ予定は 1 つにまとめる（マスター指定 2026-12-17）
        val visible = EventMerge.merge(instances.filter {
            !it.canceled && it.response != Response.Declined && it.calendarId in calendarIds
        })

        val allDay = visible
            .filter { it.allDay && coversUtcDate(it, date) }
            .sortedWith(compareBy<EventInstance> { it.begin }.thenBy { it.title })

        val timed = visible
            .filter { !it.allDay && overlaps(it, dayStart, dayEnd) }
            .map { TimedSlice(it, maxOf(it.begin, dayStart), minOf(it.end, dayEnd)) }
            .sortedWith(
                compareBy<TimedSlice> { it.visibleStart }
                    .thenByDescending { it.visibleEnd }
                    .thenBy { it.instance.title },
            )

        return DayAgenda(date, zone, allDay, timed)
    }

    /** 終日の予定は [begin, end) を UTC の日付として読む。 */
    private fun coversUtcDate(e: EventInstance, date: LocalDate): Boolean {
        val first = e.begin.atOffset(ZoneOffset.UTC).toLocalDate()
        val endExclusive = e.end.atOffset(ZoneOffset.UTC).toLocalDate()
        val last = if (endExclusive > first) endExclusive.minusDays(1) else first
        return date in first..last
    }

    /** 長さ 0 の予定は、開始がその日の中にあれば含める。 */
    private fun overlaps(e: EventInstance, dayStart: Instant, dayEnd: Instant): Boolean =
        if (e.end <= e.begin) e.begin >= dayStart && e.begin < dayEnd
        else e.begin < dayEnd && e.end > dayStart
}
