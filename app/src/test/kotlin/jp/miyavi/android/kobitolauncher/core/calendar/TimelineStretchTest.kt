package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineStretchTest {

    @Test fun `各行の分は次の行の始まりまで、最後の行は伸ばさない、範囲の外は数えない`() {
        // 範囲 8〜21。7:00〜9:00 の予定は 8:00 から数える。空き 9:00〜10:00、10:00〜11:00 の予定、空き 11:00〜21:00
        val m = TimelineBuilder.build(agenda(ev("朝", at(7), at(9)), ev("定例", at(10), at(11))), at(30), 8..21)
        assertEquals(listOf(60L, 60L, 60L, 0L), TimelineStretch.minutes(m))
    }

    @Test fun `重なった予定の時間を二重に数えない`() {
        // 10:00〜12:00 と 10:30〜11:00、空き 12:00〜13:00。1 件目は 10:30 まで、2 件目は 12:00 まで（空きの行の始まり）
        val m = TimelineBuilder.build(agenda(ev("長い", at(10), at(12)), ev("短い", at(10, 30), at(11))), at(30), 10..13)
        assertEquals(listOf(30L, 90L, 0L), TimelineStretch.minutes(m))
    }

    @Test fun `今の目印は今から次の行まで`() {
        val m = TimelineBuilder.build(agenda(ev("定例", at(10), at(11)), ev("授業", at(11, 20), at(12))), at(11, 10), 10..12)
        // 定例 10:00〜11:10、今 11:10〜11:20、授業は最後の行
        assertEquals(listOf(70L, 10L, 0L), TimelineStretch.minutes(m))
    }

    @Test fun `行の高さを分に比例させ、合計は使える高さと同じ`() {
        // 時間が 0 の行は 30 のまま。残り 300 を 240 分で割って 1 分 1.25 → 75・225
        val extras = TimelineStretch.extras(listOf(50f, 30f, 50f), listOf(60L, 0L, 180L), 330f)
        assertEquals(listOf(25f, 0f, 175f), extras)
    }

    @Test fun `比例させると元より低くなる短い行は元の高さのまま`() {
        // 10 分の行は 400/300×10 ≒ 13 で 50 を割るので 50 のまま。残り 350 を 290 分の行へ
        val extras = TimelineStretch.extras(listOf(50f, 50f), listOf(10L, 290L), 400f)
        assertEquals(0f, extras[0])
        assertEquals(300f, extras[1], 0.01f)
    }

    @Test fun `入りきらない・時間が無いときは伸ばさない`() {
        assertEquals(listOf(0f, 0f), TimelineStretch.extras(listOf(200f, 200f), listOf(60L, 60L), 300f))
        assertEquals(listOf(0f, 0f), TimelineStretch.extras(listOf(50f, 50f), listOf(0L, 0L), 300f))
    }

    private fun names(rows: List<TimelineRow>) = rows.map {
        when (it) {
            is TimelineRow.Bound -> (if (it.top) "start" else if (it.finished) "done" else "end") + "@" + it.at.atZone(TOKYO).toLocalTime()
            is TimelineRow.Free -> "free"
            is TimelineRow.NowMarker -> "now"
            else -> "event"
        }
    }

    @Test fun `1 日の端を前後に足し、端の空きは前後に挟まれる`() {
        val m = TimelineBuilder.build(agenda(ev("眼鏡", at(11), at(12)), ev("柴原", at(14), at(14, 30))), at(14, 34), 8..21)
        val rows = TimelineStretch.withBounds(m)!!
        assertEquals(listOf("start@08:00", "free", "event", "free", "event", "free", "end@21:00"), names(rows))
        // 端は伸ばさない。端の空き（8〜11、14:30〜21）は時間ぶん伸ばせる
        assertEquals(listOf(0L, 180L, 60L, 120L, 30L, 390L, 0L), TimelineStretch.minutes(m, rows))
    }

    @Test fun `範囲を過ぎたら終わりの端がおつかれさまになり、今日の予定は終わりの目印をまとめる`() {
        val m = TimelineBuilder.build(agenda(ev("定例", at(10), at(11))), at(22), 8..21)
        assertEquals(listOf("start@08:00", "free", "event", "free", "done@21:00"), names(TimelineStretch.withBounds(m)!!))
    }

    @Test fun `はじまりより前の今ははじまりの端にまとめ、件数を持たせる`() {
        val m = TimelineBuilder.build(agenda(ev("前田", at(12), at(14)), ev("ジャーニー", at(14, 30), at(17))), at(7, 30), 8..21).copy(nextCount = 3)
        val rows = TimelineStretch.withBounds(m)!!
        assertEquals(listOf("start@08:00", "free", "event", "free", "event", "free", "end@21:00"), names(rows))
        val start = rows.first() as TimelineRow.Bound
        val end = rows.last() as TimelineRow.Bound
        assertEquals(true, start.waiting)
        assertEquals(true, start.morning)
        assertEquals(2, start.count)
        assertEquals(3, end.count)
    }

    @Test fun `はじまりは最初の予定が始まるまでおはよう、始まったら静かに`() {
        val day = agenda(ev("前田", at(12), at(14)))
        val before = TimelineStretch.withBounds(TimelineBuilder.build(day, at(11, 59), 8..21))!!.first() as TimelineRow.Bound
        assertEquals(true, before.morning)
        assertEquals(false, before.waiting)
        val after = TimelineStretch.withBounds(TimelineBuilder.build(day, at(12), 8..21))!!.first() as TimelineRow.Bound
        assertEquals(false, after.morning)
        // 時刻のある予定が無い日は正午まで
        val none = agenda()
        assertEquals(true, (TimelineStretch.withBounds(TimelineBuilder.build(none, at(11), 8..21))?.first() as? TimelineRow.Bound)?.morning ?: true)
    }

    @Test fun `範囲の外の予定があれば端をそこまで広げる、別の日はおつかれさまにしない`() {
        val m = TimelineBuilder.build(agenda(ev("朝ラン", at(7), at(7, 45)), ev("夜", at(21, 30), at(22, 30))), at(40), 8..21)
        val rows = TimelineStretch.withBounds(m)!!
        assertEquals("start@07:00", names(rows).first())
        assertEquals("end@22:30", names(rows).last())
    }
}
