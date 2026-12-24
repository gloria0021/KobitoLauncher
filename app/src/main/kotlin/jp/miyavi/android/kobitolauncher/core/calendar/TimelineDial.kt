package jp.miyavi.android.kobitolauncher.core.calendar

import kotlin.math.cos
import kotlin.math.min

/**
 * 入りきらないタイムラインを、スクロールさせずにダイヤル（円柱）のように収める（マスター指定 2026-12-16「ダイヤル滑らかで良い」）。
 * 今の行が円柱の正面で平らに大きく、上下の端へ離れるほど奥へ回り込んで縮んで見える。各行の縮み s（1 = 正面のまま）は
 * 正面からの距離 d に対して cos(min(MAX_TURN, d × k)) とし、曲げの強さ k は、行の高さの合計がちょうど使える高さに収まるまで強める。
 * 縮み方が段にならないので、文字の大きさを段で切り替えるより円柱に見える。入りきる日は曲げない（[TimelineStretch] で伸ばす）。
 * 予定は消さない。強く曲げても入らない日は、一番強く曲げたまま残りをスクロールに回す。
 */
object TimelineDial {

    /** 一番奥の行の回り込み（ラジアン）。cos で 0.22 ＝元の高さの 2 割ほどまで縮む（実際は文字の下限 11sp で止まる）。 */
    const val MAX_TURN = 1.35f

    /**
     * 各行の縮み。[base] は縮めない時の行の高さ、[focus] は正面にする行、[available] は使える高さ、
     * [heightAt] は縮み s のときの行の高さ（文字の大きさの下限などで、s に比例して縮むとは限らない）。
     * 入りきるなら null（曲げない）。
     */
    fun scales(base: List<Float>, focus: Int, available: Float, heightAt: (Int, Float) -> Float): List<Float>? {
        if (base.isEmpty() || base.sum() <= available) return null
        val f = focus.coerceIn(base.indices)
        // 正面からの距離は、縮めない時の行の真ん中どうしの距離（行の数ではなく高さで測ると、背の高い行の先ほど奥へ回る）
        var acc = 0f
        val mid = base.map { h -> (acc + h / 2).also { acc += h } }
        val d = mid.map { kotlin.math.abs(it - mid[f]) }
        val nearest = d.filter { it > 0f }.minOrNull() ?: return null
        fun at(k: Float) = d.map { cos(min(MAX_TURN, it * k)) }
        fun total(s: List<Float>) = s.indices.sumOf { heightAt(it, s[it]).toDouble() }.toFloat()
        // どの行も一番奥まで回る強さ。それでも入らなければ、そのまま（残りはスクロール）
        val most = MAX_TURN / nearest
        if (total(at(most)) > available) return at(most)
        var lo = 0f
        var hi = most
        repeat(40) {
            val k = (lo + hi) / 2
            if (total(at(k)) > available) lo = k else hi = k
        }
        return at(hi)
    }

    /**
     * 正面にする行＝今いる所。始まる前・終わった後の端、今の目印、今いる空き、進行中の予定の順に探し、
     * 無ければ次の予定（[TimelineRow.Focus]）、それも無ければ最初のこれからの予定、最後の行。
     */
    fun focusIndex(rows: List<TimelineRow>): Int {
        val i = rows.indexOfFirst {
            (it is TimelineRow.Bound && (it.waiting || it.finished)) || it is TimelineRow.NowMarker ||
                (it is TimelineRow.Free && it.current) || (it is TimelineRow.Focus && it.ongoing)
        }
        if (i >= 0) return i
        rows.indexOfFirst { it is TimelineRow.Focus }.takeIf { it >= 0 }?.let { return it }
        rows.indexOfFirst { it is TimelineRow.Upcoming }.takeIf { it >= 0 }?.let { return it }
        return rows.lastIndex.coerceAtLeast(0)
    }
}
