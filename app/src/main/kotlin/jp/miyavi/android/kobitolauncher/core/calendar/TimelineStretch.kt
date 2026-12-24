package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Duration
import java.time.Instant

/**
 * タイムラインの間隔を伸ばす（マスター指定 2026-12-16「スペースがある場合は設定した時間の範囲にフィットするように間隔を伸ばす」、案 B）。
 * 行が高さに入りきって余ったら、各行の高さを受け持つ時間に比例させる（短い行は元の高さのまま）。長い空き・長い予定ほど背が高くなり、
 * 点とピルの位置が時刻の範囲の中で時刻どおりに近づく。入りきらないときは伸ばさない（今までどおりスクロール）。
 */
object TimelineStretch {

    /**
     * 各行が受け持つ分（範囲の外は数えない）。行の始まりから次の行の始まりまで。
     * 予定の長さそのものではなく「次の行まで」にするのは、重なった予定の時間を二重に数えないため。これで点と点の間隔が時間に比例する。
     * 最後の行は 0（伸ばさない）。点から下に線が無いので、伸ばしたぶんが下の空白になる
     * （マスター指摘 2026-12-16「まだスカスカ」。14:30〜21:00 の空きが最後の行で、余りの半分が下の空白になっていた）。
     */
    fun minutes(model: TimelineModel, rows: List<TimelineRow> = model.rows): List<Long> {
        if (rows.isEmpty()) return emptyList()
        val day = model.agenda.date.atStartOfDay(model.agenda.zone)
        val from = model.hours?.let { day.plusHours(it.first.toLong()).toInstant() } ?: day.toInstant()
        val to = model.hours?.let { day.plusHours(it.last.toLong()).toInstant() } ?: day.plusDays(1).toInstant()
        fun clip(t: Instant) = t.coerceIn(from, to)
        return rows.indices.map { i ->
            if (i == rows.lastIndex) return@map 0L
            Duration.between(clip(startOf(rows[i])), clip(startOf(rows[i + 1]))).toMinutes().coerceAtLeast(0)
        }
    }

    /**
     * 各行に足す高さ。[base] は行の高さ、[available] は使える高さ（どちらも同じ単位）。
     * 行の高さを受け持つ分に比例させ（1 分あたり k）、比例させると [base] より低くなる行だけは [base] のまま残す。
     * k は、高さの合計が [available] になるように決める（水を満たすように、[base] のまま残す行を決め直しながら）。
     * 余りを分に比例して足すだけだと元の高さの差が残り、4 時間の空きと 1 時間の空きがほぼ同じ高さに見えるため。
     * 余りが無い・時間が 0 なら全部 0。足した合計は余りと同じ。
     */
    fun extras(base: List<Float>, minutes: List<Long>, available: Float): List<Float> {
        require(base.size == minutes.size) { "size" }
        val none = List(base.size) { 0f }
        if (available - base.sum() <= 0f || minutes.sum() <= 0L) return none
        // [base] のまま残す行（時間が 0 の行は最初から）
        val fixed = BooleanArray(base.size) { minutes[it] <= 0L }
        var k = 0f
        repeat(base.size + 1) {
            val budget = available - base.indices.filter { fixed[it] }.sumOf { base[it].toDouble() }.toFloat()
            val mins = base.indices.filter { !fixed[it] }.sumOf { minutes[it] }
            if (mins <= 0L || budget <= 0f) return none
            k = budget / mins
            val more = base.indices.filter { !fixed[it] && k * minutes[it] < base[it] }
            if (more.isEmpty()) return base.indices.map { if (fixed[it]) 0f else k * minutes[it] - base[it] }
            more.forEach { fixed[it] = true }
        }
        return none
    }

    private fun startOf(r: TimelineRow): Instant = when (r) {
        is TimelineRow.Past -> r.slice.visibleStart
        is TimelineRow.Focus -> r.slice.visibleStart
        is TimelineRow.Upcoming -> r.slice.visibleStart
        is TimelineRow.Free -> r.start
        is TimelineRow.NowMarker -> r.now
        is TimelineRow.Bound -> r.at
    }

    private fun endOf(r: TimelineRow): Instant? = when (r) {
        is TimelineRow.Past -> r.slice.visibleEnd
        is TimelineRow.Focus -> r.slice.visibleEnd
        is TimelineRow.Upcoming -> r.slice.visibleEnd
        is TimelineRow.Free -> r.end
        else -> null
    }

    /**
     * 行の前後に 1 日の端（[TimelineRow.Bound]）を足した並び（マスター了承 2026-12-16）。始まりは範囲の始まり（それより早い予定があればその始まり）、
     * 終わりは範囲の終わり（それより遅く終わる予定があればその終わり）。終わりの端が「おつかれさまでした」になるときは、
     * 「今日の予定は終わり」の今の目印をそこへまとめる。はじまりより前の今の目印は、はじまりの端（「あと 30分」）へまとめる
     * （はじまりの下に今が来て、時刻が逆に並ばないように）。はじまりは、最初の予定が始まるまで「おはようございます」と光る
     * （時刻のある予定が無い日は、正午まで。マスター指定 2026-12-16）。範囲が無い・行が無いときは null。
     */
    fun withBounds(model: TimelineModel): List<TimelineRow>? {
        val hours = model.hours ?: return null
        val now = model.now ?: return null
        val rows = model.rows
        if (rows.isEmpty()) return null
        val day = model.agenda.date.atStartOfDay(model.agenda.zone)
        val from = day.plusHours(hours.first.toLong()).toInstant()
        val to = day.plusHours(hours.last.toLong()).toInstant()
        val today = now >= day.toInstant() && now < day.plusDays(1).toInstant()
        val first = minOf(from, rows.filterNot { it is TimelineRow.NowMarker }.minOfOrNull { startOf(it) } ?: from)
        val last = maxOf(to, rows.mapNotNull { endOf(it) }.maxOrNull() ?: to)
        val firstEvent = rows.filter { it is TimelineRow.Past || it is TimelineRow.Focus || it is TimelineRow.Upcoming }.minOfOrNull { startOf(it) }
        val morningUntil = maxOf(first, firstEvent ?: day.plusHours(12).toInstant())
        val start = TimelineRow.Bound(first, top = true, now = now, today = today, count = model.dayCount, morningUntil = morningUntil)
        val end = TimelineRow.Bound(last, top = false, now = now, today = today, count = model.nextCount)
        val body = rows.filterNot {
            it is TimelineRow.NowMarker && ((end.finished && it.minutesToNext == null) || (start.waiting && it.now < first))
        }
        return listOf(start) + body + end
    }
}
