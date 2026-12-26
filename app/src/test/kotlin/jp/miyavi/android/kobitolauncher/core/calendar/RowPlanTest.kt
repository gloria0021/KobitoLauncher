package jp.miyavi.android.kobitolauncher.core.calendar

import jp.miyavi.android.kobitolauncher.feature.calendar.RowPlan
import jp.miyavi.android.kobitolauncher.feature.calendar.minuteOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 行の高さと、今の時刻の線の上の位置。 */
class RowPlanTest {
    private fun plan(a: DayAgenda, height: Float, now: java.time.Instant = at(9), card: Float = 0f, size: Float = 1f): RowPlan {
        val m = TimelineBuilder.build(a, now, 8..21)
        val rows = m.day()
        return RowPlan(rows, TimelineStretch.minutes(m, rows), rows.map { minuteOf(it.start, a.date, a.zone) }, height, top = 30f, titleH = 24f * size, subH = 16f * size, pillH = 28f * size, gap = 12f, nowH = card)
    }

    @Test fun `今の位置は、始まる前は上の端、終わった後は下の端で、時刻と一緒に下がる`() {
        // 8:00 の端と 8:00 からの空き、10:00 に始まる 2 件は、同じ時刻の行が続く
        val p = plan(agenda(ev("A", at(10), at(11)), ev("B", at(10), at(12)), ev("C", at(15), at(16))), 700f)
        assertEquals(p.y.first(), p.yOf(6 * 60f), 0.01f)
        assertEquals("ちょうど始まりの時刻も、まだ上の端", p.y.first(), p.yOf(8 * 60f), 0.01f)
        assertEquals(p.y.last(), p.yOf(23 * 60f), 0.01f)
        val ys = (8 * 60..21 * 60).map { p.yOf(it.toFloat()) }
        assertTrue("戻らない", ys.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("分ごとに飛ばない", ys.zipWithNext().all { (a, b) -> b - a < 8f })
        assertEquals("高さをちょうど使いきる", 700f, p.total, 1f)
        assertFalse(p.scrolls)
    }

    @Test fun `今の予定は大きなカードになり、印は上端の始まりから下端の終わりまで下がる`() {
        val a = agenda(ev("A", at(10), at(11)), ev("B", at(12), at(14)), ev("C", at(16), at(17)))
        val p = plan(a, 700f, at(13), card = 150f)
        assertEquals(150f, p.cardBottom() - p.cardTop(), 60f); assertTrue(p.cardBottom() - p.cardTop() >= 150f)
        assertEquals("始まりは点の高さ", p.y[p.now], p.yOf(12 * 60f), 0.01f)
        assertEquals("終わりは下端の手前", p.cardBottom() - 12f, p.yOf(14 * 60f), 0.01f)
        val ys = (8 * 60..21 * 60).map { p.yOf(it.toFloat()) }
        assertTrue("戻らない", ys.zipWithNext().all { (x, y) -> y >= x })
        assertTrue("空きの文字はカードに重ならない", p.freeCenter(p.now + 1) - p.freeH / 2 >= p.cardBottom())
        assertTrue(p.freeCenter(p.now - 1) + p.freeH / 2 <= p.cardTop())
        assertEquals("始まる前と終わった後は、カードなし", listOf(-1, -1), listOf(plan(a, 700f, at(7), 150f).now, plan(a, 700f, at(22), 150f).now))
        // 混んだ日でも、今のカードは縮めない
        val many = plan(agenda(*Array(12) { ev("$it", at(8 + it), at(8 + it, 45)) }), 560f, at(12, 10), card = 150f)
        assertTrue(many.cardBottom() - many.cardTop() >= 149f); assertEquals(1f, many.scale[many.now]); assertTrue(many.scale.any { it < 1f })
    }

    @Test fun `混んだ日でも、空きのピルは前後の文字に重ならない`() {
        val a = agenda(*Array(12) { ev("$it", at(8 + it), at(8 + it, 45)) }, ev("最後", at(20), at(20, 20)))
        for (height in listOf(120f, 300f, 420f, 560f, 900f)) for (now in listOf(at(7), at(9), at(12, 10), at(20, 10), at(22))) for (card in listOf(0f, 150f)) for (size in listOf(1f, 2f)) {
            val m = TimelineBuilder.build(a, now, 8..21)
            val rows = m.day()
            val p = plan(a, height, now, card, size)
            rows.forEachIndexed { i, r ->
                if (r is TimelineRow.Bound || i == p.now) return@forEachIndexed
                if (r !is TimelineRow.Free) {
                    if (rows[i + 1] is TimelineRow.Free && i + 1 != p.now) return@forEachIndexed
                    val end = p.y[i] + 12f * size * p.font(p.scale[i]) + if (p.showsSub(p.scale[i])) 16f * size * p.font(p.scale[i]) else 0f
                    val next = if (i + 1 == p.now) p.cardTop() else if (rows[i + 1] is TimelineRow.Bound) p.y[i + 1] - 14f * size else p.y[i + 1] - 12f * size * p.font(p.scale[i + 1])
                    assertTrue("文字 $size・高さ $height・$now・$i 番目の予定: $end / $next", end <= next + 0.01f)
                    return@forEachIndexed
                }
                val top = p.freeCenter(i) - p.freeH * p.font(p.scale[i]) / 2; val bottom = p.freeCenter(i) + p.freeH * p.font(p.scale[i]) / 2
                val f = p.font(p.scale[i - 1])
                val above = if (i - 1 == p.now) p.cardBottom() else if (rows[i - 1] is TimelineRow.Bound) p.y[i - 1] + 14f * size else p.y[i - 1] + 12f * size * f + if (p.showsSub(p.scale[i - 1])) 16f * size * f else 0f
                val below = if (i + 1 == p.now) p.cardTop() else if (rows[i + 1] is TimelineRow.Bound) p.y[i + 1] - 14f * size else p.y[i + 1] - 12f * size * p.font(p.scale[i + 1])
                assertTrue("文字 $size・高さ $height・$now・$i 番目: $above..$top / $bottom..$below", top >= above - 0.01f && bottom <= below + 0.01f)
            }
        }
    }

    @Test fun `入りきらない日は縮め、それでも入らなければ送る`() {
        val many = agenda(*Array(12) { ev("$it", at(8 + it), at(8 + it, 45)) })
        val tight = plan(many, 500f)
        assertTrue(tight.scale.any { it < 1f }); assertTrue(tight.scale.max() == 1f)
        assertFalse(tight.scrolls)
        assertTrue(plan(many, 120f).scrolls)
    }
}
