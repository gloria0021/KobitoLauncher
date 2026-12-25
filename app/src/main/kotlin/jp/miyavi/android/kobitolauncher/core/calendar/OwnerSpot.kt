package jp.miyavi.android.kobitolauncher.core.calendar

/**
 * 日ビューの帯の中で、カレンダーの名前を置く場所（マスター指摘 2026-12-25「何も隠すものがなければ右下。空いている所があるなら出す」）。
 * 右下 → 左下 → 上に重なる帯のすぐ上の右 → 左、の順に、題・時刻・重なる帯のどれとも重ならない最初の所を選ぶ。単位は呼ぶ側にまかせる。
 */
object OwnerSpot {
    data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /** 帯（[width]×[height]）の中で、名前（[labelWidth]×[labelHeight]）の左上。[taken] を避けられる所が無ければ null。 */
    fun find(width: Float, height: Float, labelWidth: Float, labelHeight: Float, taken: List<Area>): Pair<Float, Float>? {
        if (labelWidth > width + EPS) return null
        val bottoms = (listOf(height) + taken.map { it.top }).filter { it <= height + EPS && it - labelHeight >= -EPS }.distinct().sortedDescending()
        for (bottom in bottoms) for (x in listOf(width - labelWidth, 0f)) {
            val y = bottom - labelHeight
            if (taken.none { it.left < x + labelWidth - EPS && x < it.right - EPS && it.top < bottom - EPS && y < it.bottom - EPS }) return x to y
        }
        return null
    }

    /** [i] 番の帯の上に描かれる帯の場所。帯の左上から、縦は分、横は全体の幅の割合。 */
    fun covers(blocks: List<DayBlock>, places: List<BlockPlacement>, i: Int): List<Area> {
        val b = blocks[i]; val p = places[i]
        return (i + 1 until blocks.size).filter { j -> blocks[j].startMinute < b.endMinute && b.startMinute < blocks[j].endMinute && places[j].left < p.right - EPS && p.left < places[j].right - EPS }
            .map { j -> Area(places[j].left - p.left, (blocks[j].startMinute - b.startMinute).toFloat(), places[j].right - p.left, (blocks[j].endMinute - b.startMinute).toFloat()) }
    }

    private const val EPS = 0.001f
}
