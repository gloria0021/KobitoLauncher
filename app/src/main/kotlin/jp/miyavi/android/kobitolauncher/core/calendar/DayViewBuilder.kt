package jp.miyavi.android.kobitolauncher.core.calendar

import java.time.Instant

/**
 * 日ビューの帯 1 つ。位置は範囲の始まりからの分で持ち、dp への換算は描くときに行う。
 * 横の置き方（並べる・重ねる）は、タイトルの高さが分かる描く時に [DayViewBuilder.layout] で決める。
 */
data class DayBlock(
    val slice: TimedSlice,
    val startMinute: Int,
    val endMinute: Int,
    val cutTop: Boolean,
    val cutBottom: Boolean,
)

/**
 * 帯の横の位置（幅の割合 0〜1）。[overlay] は、先に置いた帯の上に実際に重なっているか（縁を付ける）。
 * 重ねた組に入っていても、下に帯が無ければ縁を付けない（マスター指定 2026-12-17「重なってる予定に限定」）。
 */
data class BlockPlacement(val left: Float, val right: Float, val overlay: Boolean)

data class DayViewModel(
    val agenda: DayAgenda,
    val startHour: Int,
    val endHour: Int,
    val blocks: List<DayBlock>,
    val beforeCount: Int,
    val afterCount: Int,
    /** 範囲の中で今がどこか（0〜1）。表示している日が今日でない、または範囲の外なら null。 */
    val nowFraction: Float?,
    /** 時刻と罫線の刻み（時間。グループの設定）。 */
    val gridStepHours: Int = 2,
) {
    val totalMinutes: Int get() = (endHour - startHour) * 60
}

object DayViewBuilder {

    /** 重ねるときに、下の帯の左端から右へずらす幅。 */
    const val OVERLAY_INDENT = 0.08f
    /** 重ねずに置ける、横の空きの最小の幅。重ねた帯の最小の幅もこれ。 */
    const val MIN_SPAN = 0.3f

    /**
     * 帯の横の置き方（Google カレンダーの日ビューにならう。マスター指摘 2026-12-14「重ねるところと並列を使い分ける」）。
     * [blocks] は開始の順（[build] の順）。[titleMinutes] はタイトルの所（2 行ぶん）を分に直したもの。
     *
     * - 横に並べる: 続いている帯の始まりから [titleMinutes] 以内に始まる帯は、そのタイトルを隠さないよう、同じ組の別の列にする。
     *   列は空けば使い回し、帯は右の列が同じ時間に空いていれば右へ広げる。
     * - 列の上に重ねる: 空いた列が無くても、タイトルを過ぎた帯だけが続いている列があれば、新しい列を足さずにその列の上へ
     *   [OVERLAY_INDENT] だけ右に寄せて重ねる（列を足すと組の帯がみな細くなるため。マスター指摘 2026-12-15）。
     * - 空きに置く: それより後に始まる帯は新しい組にし、続いている帯の無い横の空きが [MIN_SPAN] 以上あればそこに置く。
     * - 重ねる: 空きが無ければ、続いている帯の左端から [OVERLAY_INDENT] だけ右に寄せて、右端まで重ねる。
     * 短い帯は、1 行ぶん（[titleMinutes] の半分）を長さとみなす（下に隠れないように）。
     */
    fun layout(blocks: List<DayBlock>, titleMinutes: Float): List<BlockPlacement> {
        val t = titleMinutes.coerceAtLeast(1f)
        fun end(b: DayBlock) = maxOf(b.endMinute.toFloat(), b.startMinute + t / 2)
        fun overlaps(a: DayBlock, b: DayBlock) = a.startMinute < end(b) && b.startMinute < end(a)

        val out = arrayOfNulls<BlockPlacement>(blocks.size)

        class Group(val left: Float, val right: Float, val overlay: Boolean) {
            val members = mutableListOf<Int>()
            val column = mutableMapOf<Int, Int>()
            val columnEnds = mutableListOf<Float>()
            /** 列の上に重ねた帯。 */
            val stacked = mutableSetOf<Int>()

            fun add(i: Int) {
                val b = blocks[i]
                var c = columnEnds.indexOfFirst { it <= b.startMinute }
                if (c < 0) {
                    // 空いた列が無ければ、続いている帯のタイトルをどれも隠さない列の上に重ねる（左の列から）
                    val soft = columnEnds.indices.firstOrNull { col ->
                        members.filter { j -> column[j] == col && overlaps(blocks[j], b) }.all { j -> b.startMinute >= blocks[j].startMinute + t }
                    }
                    if (soft != null) {
                        c = soft
                        stacked += i
                        columnEnds[c] = maxOf(columnEnds[c], end(b))
                    } else {
                        columnEnds += end(b); c = columnEnds.lastIndex
                    }
                } else columnEnds[c] = end(b)
                members += i
                column[i] = c
            }

            fun close() {
                val k = columnEnds.size
                val w = (right - left) / k
                for (i in members) {
                    val c = column.getValue(i)
                    // 右の列が同じ時間に空いていれば、帯を右へ広げる
                    var last = c
                    while (last + 1 < k && members.none { j -> column[j] == last + 1 && overlaps(blocks[i], blocks[j]) }) last++
                    val indent = if (i in stacked) minOf(OVERLAY_INDENT, w * (last + 1 - c) / 2) else 0f
                    out[i] = BlockPlacement(left + w * c + indent, left + w * (last + 1), overlay || i in stacked)
                }
            }
        }

        var group: Group? = null
        blocks.forEachIndexed { i, b ->
            val g = group
            // 今の組の、続いている帯のタイトルにかかるなら、横に並べる
            if (g != null && g.members.any { j -> overlaps(blocks[j], b) && b.startMinute < blocks[j].startMinute + t }) {
                g.add(i)
                return@forEachIndexed
            }
            g?.close()
            val active = (0 until i).filter { j -> overlaps(blocks[j], b) }.map { out[it]!! }
            val next = if (active.isEmpty()) {
                Group(0f, 1f, overlay = false)
            } else {
                val gap = widestGap(active)
                if (gap != null && gap.second - gap.first >= MIN_SPAN) Group(gap.first, gap.second, overlay = false)
                else Group(minOf(active.maxOf { it.left } + OVERLAY_INDENT, 1f - MIN_SPAN), 1f, overlay = true)
            }
            next.add(i)
            group = next
        }
        group?.close()
        // 縁は、先に置いた帯に時刻も横もかかる帯だけに付ける
        val placed = out.map { it!! }
        return placed.mapIndexed { i, p ->
            if (!p.overlay) p
            else p.copy(overlay = (0 until i).any { j ->
                overlaps(blocks[j], blocks[i]) && placed[j].left < p.right - 0.001f && p.left < placed[j].right - 0.001f
            })
        }
    }

    /**
     * 帯ごとの、上に重なる帯に隠れずに見えている長さ（分。隠れなければ null）。
     * 後の帯ほど上に描くので、後に始まって横に重なる帯の始まりまでが見えている所（マスター指摘 2026-12-15「名前が隠れる」）。
     * 帯の中身（タイトル・時刻・名前）は、この長さの中に収める。
     */
    fun visibleMinutes(blocks: List<DayBlock>, places: List<BlockPlacement>): List<Int?> = blocks.indices.map { i ->
        val b = blocks[i]
        (i + 1 until blocks.size)
            .filter { j ->
                val o = blocks[j]
                o.startMinute > b.startMinute && o.startMinute < b.endMinute &&
                    places[j].left < places[i].right - 0.001f && places[i].left < places[j].right - 0.001f
            }
            .minOfOrNull { blocks[it].startMinute - b.startMinute }
    }

    /** [placed] のどれにも覆われていない横の区間のうち、いちばん広いもの。 */
    private fun widestGap(placed: List<BlockPlacement>): Pair<Float, Float>? {
        val spans = placed.map { it.left to it.right }.sortedBy { it.first }
        var best: Pair<Float, Float>? = null
        var x = 0f
        for ((l, r) in spans) {
            if (l > x && (best == null || l - x > best.second - best.first)) best = x to l
            x = maxOf(x, r)
        }
        if (x < 1f && (best == null || 1f - x > best.second - best.first)) best = x to 1f
        return best
    }

    fun build(agenda: DayAgenda, startHour: Int, endHour: Int, now: Instant, gridStepHours: Int = 2): DayViewModel {
        val zone = agenda.zone
        val rangeStart = agenda.date.atStartOfDay(zone).plusHours(startHour.toLong()).toInstant()
        val rangeEnd = agenda.date.atStartOfDay(zone).plusHours(endHour.toLong()).toInstant()
        val total = (endHour - startHour) * 60

        // 長さ 0 の予定は、開始が範囲の中にあれば範囲の中とみなす
        fun inside(s: TimedSlice) =
            if (s.visibleEnd <= s.visibleStart) s.visibleStart >= rangeStart && s.visibleStart < rangeEnd
            else s.visibleStart < rangeEnd && s.visibleEnd > rangeStart
        val inRange = agenda.timed.filter(::inside)
        val before = agenda.timed.count { !inside(it) && it.visibleStart < rangeStart }
        val after = agenda.timed.count { !inside(it) && it.visibleStart >= rangeEnd }

        fun minuteOf(t: Instant): Int =
            (java.time.Duration.between(rangeStart, t).toMinutes()).toInt().coerceIn(0, total)

        // 開始の順（同じなら長い方が先）。描くときもこの順に重ねるので、後の帯が上に来る
        val blocks = inRange.sortedWith(compareBy<TimedSlice> { it.visibleStart }.thenByDescending { it.visibleEnd }).map { s ->
            DayBlock(
                slice = s,
                startMinute = minuteOf(s.visibleStart),
                endMinute = minuteOf(s.visibleEnd),
                cutTop = s.instance.begin < rangeStart,
                cutBottom = s.instance.end > rangeEnd,
            )
        }

        val nowFraction = if (now >= rangeStart && now < rangeEnd) {
            java.time.Duration.between(rangeStart, now).toMinutes().toFloat() / total
        } else null

        return DayViewModel(agenda, startHour, endHour, blocks, before, after, nowFraction, gridStepHours.coerceIn(1, 3))
    }
}
