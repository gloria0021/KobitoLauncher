package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant

/** 予定の行なら、その予定。 */
val TimelineRow.slice: TimedSlice?
    get() = when (this) {
        is TimelineRow.Past -> slice
        is TimelineRow.Focus -> slice
        is TimelineRow.Upcoming -> slice
        else -> null
    }

/** 行の始まりの時刻。線の上の位置は、この時刻どうしの間を結んで決める。 */
val TimelineRow.start: Instant
    get() = when (this) {
        is TimelineRow.Past -> slice.visibleStart
        is TimelineRow.Focus -> slice.visibleStart
        is TimelineRow.Upcoming -> slice.visibleStart
        is TimelineRow.Free -> start
        is TimelineRow.NowMarker -> now
        is TimelineRow.Bound -> at
    }

/** 直前の行も予定で、開始時刻が同じ行の番号（時刻の列を空ける）。空きをはさむと、また出す。 */
fun sameStartAsPrevious(rows: List<TimelineRow>): Set<Int> =
    rows.indices.filter { i -> i > 0 && rows[i].slice != null && rows[i].slice?.visibleStart == rows[i - 1].slice?.visibleStart }.toSet()

/**
 * 1 日の並び。ウィジェットと違って今の印が線の上を動くので、予定の間に「今」の行は挟まない。
 */
fun TimelineModel.day(): List<TimelineRow> = (TimelineStretch.withBounds(this) ?: rows).filterNot { it is TimelineRow.NowMarker }
