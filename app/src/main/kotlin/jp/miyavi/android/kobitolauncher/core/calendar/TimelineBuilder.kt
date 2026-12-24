package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Duration
import java.time.Instant

/** タイムラインの 1 行。線の上と下の区間が「通った」かどうかも持つ（FR-008〜FR-012）。 */
sealed interface TimelineRow {
    val railTopDone: Boolean
    val railBottomDone: Boolean

    /** 終わった予定（1 日の予定は消さずに並べ、どこまで進んだかを線で見せる。マスター指摘 2026-12-14）。 */
    data class Past(val slice: TimedSlice) : TimelineRow {
        override val railTopDone = true
        override val railBottomDone = true
    }

    /** 進行中または次の予定。1 件だけ。 */
    data class Focus(val slice: TimedSlice, val ongoing: Boolean, val minutes: Long) : TimelineRow {
        override val railTopDone = ongoing
        override val railBottomDone = false
    }

    /** これからの予定（Focus と重なって進行中のものも含む）。 */
    data class Upcoming(val slice: TimedSlice, val ongoing: Boolean) : TimelineRow {
        override val railTopDone = ongoing
        override val railBottomDone = false
    }

    /**
     * 時刻の範囲の中の空き時間（予定の無い [start]〜[end]。マスター指定 2026-12-14）。
     * 今が中にあれば [current]（今の目印を兼ねる）。線は今より前が「通った」。
     */
    data class Free(val start: Instant, val end: Instant, val now: Instant) : TimelineRow {
        val current: Boolean get() = now >= start && now < end
        override val railTopDone: Boolean get() = now > start
        override val railBottomDone: Boolean get() = now >= end
    }

    /**
     * 1 日の端（時刻の範囲の始まり・終わり。マスター了承 2026-12-16）。線をこの時刻で始め・終えるので、端の空きもほかの空きと同じく
     * 前後の行に挟まれ、間隔を伸ばしたときに行の真ん中に置ける。高さが余るときだけ描く（[TimelineStretch.withBounds]）。
     * 点ははじまりが太陽・おわりが月（マスター指定 2026-12-16）。[count] は、はじまりはその日の予定の件数、おわりは次の日の予定の件数（null は出さない）。
     * はじまりは、今日で最初の予定が始まるまで（[morningUntil]）「おはようございます」と光る（[morning]。マスター指定 2026-12-16）。
     * その時刻より前なら今の目印も兼ねる（[waiting]）。おわりは、今日でその時刻を過ぎたら「おつかれさまでした」（[finished]）。
     */
    data class Bound(val at: Instant, val top: Boolean, val now: Instant, val today: Boolean, val count: Int? = null, val morningUntil: Instant? = null) : TimelineRow {
        val finished: Boolean get() = !top && today && now >= at
        val waiting: Boolean get() = top && today && now < at
        val morning: Boolean get() = top && today && now < (morningUntil ?: at)
        override val railTopDone: Boolean get() = now >= at
        override val railBottomDone: Boolean get() = now >= at
    }

    /** 予定と予定の間、または全部終わった後の今の目印。[minutesToNext] が null なら今日は終わり。 */
    data class NowMarker(val now: Instant, val minutesToNext: Long?) : TimelineRow {
        override val railTopDone = true
        override val railBottomDone = false
    }
}

data class TimelineModel(
    val agenda: DayAgenda,
    val allDay: List<EventInstance>,
    val rows: List<TimelineRow>,
    val remainingCount: Int,
    /** 時刻の範囲（空きを出す範囲。間隔を伸ばすときもこの範囲の時間だけを数える。null なら 1 日）。 */
    val hours: IntRange? = null,
    /** 組み立てた時の今（1 日の端の「過ぎたか」に使う）。 */
    val now: Instant? = null,
    /** 次の日の予定の件数（おわりの端に出す。読んでいなければ null）。 */
    val nextCount: Int? = null,
) {
    /** この日の予定の件数（時刻のある予定と終日の予定。前の日から続く予定は数えない）。 */
    val dayCount: Int get() = agenda.timed.count { !it.startsBeforeDay } + agenda.allDay.size
    val focus: TimelineRow.Focus? get() = rows.firstNotNullOfOrNull { it as? TimelineRow.Focus }
    val isEmpty: Boolean get() = agenda.timed.isEmpty() && allDay.isEmpty()
}

object TimelineBuilder {

    /** これより短い空きは出さない。 */
    const val MIN_FREE_MINUTES = 30L

    /** [hours] は空き時間を出す時刻の範囲（グループの範囲。null なら空きを出さない）。 */
    fun build(agenda: DayAgenda, now: Instant, hours: IntRange? = null): TimelineModel {
        val slices = agenda.timed
        val free = hours?.let { freeSlots(agenda, it, now) }.orEmpty()
        // 行は時刻の順。同じ時刻なら先に入れたもの（予定）が先
        fun sorted(rows: List<Pair<Instant, TimelineRow>>) = rows.sortedBy { it.first }.map { it.second }
        // 今日以外の日（‹ › で送ったとき）は、今の目印を出さずに並べるだけ
        val dayStart = agenda.date.atStartOfDay(agenda.zone).toInstant()
        val dayEnd = agenda.date.plusDays(1).atStartOfDay(agenda.zone).toInstant()
        if (now < dayStart) {
            val rows = slices.map { it.visibleStart to TimelineRow.Upcoming(it, ongoing = false) } + free.map { it.start to it }
            return TimelineModel(agenda, agenda.allDay, sorted(rows), slices.size, hours, now)
        }
        if (now >= dayEnd) {
            return TimelineModel(agenda, agenda.allDay, sorted(slices.map { it.visibleStart to TimelineRow.Past(it) } + free.map { it.start to it }), 0, hours, now)
        }
        val ongoing = slices.filter { it.visibleStart <= now && now < it.visibleEnd }
        // 進行中が複数あれば、いちばん後に始まったもの（同じなら先に終わるもの）を強調する
        val current = ongoing.maxWithOrNull(
            compareBy<TimedSlice> { it.visibleStart }.thenByDescending { it.visibleEnd },
        )
        val next = if (current == null) slices.firstOrNull { it.visibleStart > now } else null
        val focus = current ?: next

        val rows = mutableListOf<Pair<Instant, TimelineRow>>()
        for (s in slices) {
            rows += s.visibleStart to when {
                s === focus && current != null -> TimelineRow.Focus(s, true, minutesBetween(now, s.visibleEnd))
                s === focus -> TimelineRow.Focus(s, false, minutesBetween(now, s.visibleStart))
                s.visibleEnd <= now -> TimelineRow.Past(s)
                else -> TimelineRow.Upcoming(s, ongoing = s.visibleStart <= now)
            }
        }
        rows += free.map { it.start to it }
        // 進行中の予定も、今を含む空きも無いときだけ、今の目印を置く
        if (current == null && free.none { it.current } && (slices.isNotEmpty() || free.isNotEmpty())) {
            rows += now to TimelineRow.NowMarker(now, next?.let { minutesBetween(now, it.visibleStart) })
        }

        return TimelineModel(
            agenda = agenda,
            allDay = agenda.allDay,
            rows = sorted(rows),
            remainingCount = slices.count { it.visibleEnd > now },
            hours = hours,
            now = now,
        )
    }

    /** [hours] の中で予定の無い時間（[MIN_FREE_MINUTES] 分以上）。重なる予定はまとめて 1 つの塞がった時間とみなす。 */
    private fun freeSlots(agenda: DayAgenda, hours: IntRange, now: Instant): List<TimelineRow.Free> {
        val day = agenda.date.atStartOfDay(agenda.zone)
        val from = day.plusHours(hours.first.toLong()).toInstant()
        val to = day.plusHours(hours.last.toLong()).toInstant()
        val out = mutableListOf<TimelineRow.Free>()
        var cursor = from
        for (s in agenda.timed.sortedBy { it.visibleStart }) {
            if (s.visibleEnd <= cursor || s.visibleStart >= to) continue
            if (s.visibleStart > cursor) out += TimelineRow.Free(cursor, s.visibleStart, now)
            cursor = maxOf(cursor, s.visibleEnd)
        }
        if (cursor < to) out += TimelineRow.Free(cursor, to, now)
        return out.filter { Duration.between(it.start, it.end).toMinutes() >= MIN_FREE_MINUTES }
    }

    /** 分は切り上げる（「あと 0 分」を出さない）。 */
    private fun minutesBetween(from: Instant, to: Instant): Long {
        val sec = Duration.between(from, to).seconds
        return if (sec <= 0) 0 else (sec + 59) / 60
    }
}
