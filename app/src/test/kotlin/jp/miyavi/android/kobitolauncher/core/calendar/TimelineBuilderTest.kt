package jp.miyavi.android.kobitolauncher.core.calendar

import jp.miyavi.android.kobitolauncher.core.calendar.TimelineRow.Focus
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineRow.NowMarker
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineRow.Past
import jp.miyavi.android.kobitolauncher.core.calendar.TimelineRow.Upcoming

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineBuilderTest {

    private val teiRei = ev("定例", at(10), at(11))
    private val junbi = ev("授業準備", at(13), at(14))
    private val day = agenda(teiRei, junbi)

    private fun kinds(m: TimelineModel) = m.rows.map {
        when (it) {
            is Past -> "past:${it.slice.instance.title}"
            is Focus -> "focus:${it.slice.instance.title}${if (it.ongoing) "(now)" else ""}"
            is Upcoming -> "up:${it.slice.instance.title}"
            is NowMarker -> "now"
            is TimelineRow.Bound -> if (it.top) "start" else "end"
            is TimelineRow.Free -> "free:${it.start.atZone(TOKYO).toLocalTime()}-${it.end.atZone(TOKYO).toLocalTime()}${if (it.current) "(now)" else ""}"
        }
    }

    @Test fun `US1-1 9時は次の予定の定例が強調され、その前に今の目印`() {
        val m = TimelineBuilder.build(day, at(9))
        assertEquals(listOf("now", "focus:定例", "up:授業準備"), kinds(m))
        assertEquals(60L, m.focus!!.minutes)
        assertEquals(60L, (m.rows[0] as NowMarker).minutesToNext)
        assertEquals(2, m.remainingCount)
        // まだ始まっていないので、強調の行の上の線は「これから」
        assertEquals(false, m.focus!!.railTopDone)
    }

    @Test fun `US1-2 10時半は定例が進行中で、目印は行に重なる`() {
        val m = TimelineBuilder.build(day, at(10, 30))
        assertEquals(listOf("focus:定例(now)", "up:授業準備"), kinds(m))
        assertEquals(30L, m.focus!!.minutes)
        assertEquals(true, m.focus!!.railTopDone)
    }

    @Test fun `US1-3 11時半は定例が終わり、目印が間に入り、授業準備が次`() {
        val m = TimelineBuilder.build(day, at(11, 30))
        assertEquals(listOf("past:定例", "now", "focus:授業準備"), kinds(m))
        assertTrue(m.rows[0].railTopDone && m.rows[0].railBottomDone)
        assertEquals(1, m.remainingCount)
    }

    @Test fun `終わった予定もまとめずに全部並べる`() {
        val a = agenda(ev("朝", at(7), at(8)), teiRei, junbi, ev("夕方", at(16), at(17)))
        val m = TimelineBuilder.build(a, at(15))
        assertEquals(listOf("past:朝", "past:定例", "past:授業準備", "now", "focus:夕方"), kinds(m))
    }

    @Test fun `全部終わったら末尾に今日の終わりの目印`() {
        val m = TimelineBuilder.build(day, at(22))
        assertEquals(listOf("past:定例", "past:授業準備", "now"), kinds(m))
        assertNull((m.rows.last() as NowMarker).minutesToNext)
        assertNull(m.focus)
        assertEquals(0, m.remainingCount)
    }

    @Test fun `予定が無い日は行も目印も出さない`() {
        val m = TimelineBuilder.build(agenda(), at(9))
        assertTrue(m.rows.isEmpty())
        assertTrue(m.isEmpty)
    }

    @Test fun `終日だけの日は線を出さず終日に入る`() {
        val m = TimelineBuilder.build(agenda(allDay("出張", DAY)), at(9))
        assertTrue(m.rows.isEmpty())
        assertEquals(1, m.allDay.size)
    }

    @Test fun `進行中が重なるときは後に始まった方を強調し、もう一方も進行中として残す`() {
        val a = agenda(ev("長い会議", at(9), at(12)), ev("電話", at(10), at(10, 15)))
        val m = TimelineBuilder.build(a, at(10, 5))
        assertEquals(listOf("up:長い会議", "focus:電話(now)"), kinds(m))
        assertTrue((m.rows[0] as Upcoming).ongoing)
        assertTrue(m.rows[0].railTopDone)
    }

    @Test fun `分は切り上げる`() {
        val m = TimelineBuilder.build(day, at(9).plusSeconds(1))
        assertEquals(60L, m.focus!!.minutes)
    }

    @Test fun `明日を見ているときは今の目印を出さず、全部これからの予定`() {
        val m = TimelineBuilder.build(agenda(ev("朝", at(33), at(34)), ev("昼", at(36), at(37)), day = DAY.plusDays(1)), at(15))
        assertTrue(m.rows.all { it is Upcoming && !it.ongoing })
        assertNull(m.focus)
    }

    @Test fun `昨日を見ているときは全部終わった予定で、まとめない`() {
        val a = agenda(ev("a", at(-15), at(-14)), ev("b", at(-12), at(-11)), ev("c", at(-10), at(-9)), day = DAY.minusDays(1))
        val m = TimelineBuilder.build(a, at(15))
        assertEquals(3, m.rows.size)
        assertTrue(m.rows.all { it is Past })
    }

    @Test fun `範囲の中の空き時間を予定の間に挟み、今が空きの中ならそれが今の目印`() {
        // 範囲 8〜21 時、定例 10〜11 時・授業準備 13〜14 時、今 12 時
        val m = TimelineBuilder.build(day, at(12), 8..21)
        assertEquals(listOf("free:08:00-10:00", "past:定例", "free:11:00-13:00(now)", "focus:授業準備", "free:14:00-21:00"), kinds(m))
        val now = m.rows[2] as TimelineRow.Free
        assertTrue(now.railTopDone && !now.railBottomDone)
    }

    @Test fun `重なる予定はまとめて塞がった時間とし、30分未満の空きは出さない`() {
        val a = agenda(ev("A", at(9), at(11)), ev("B", at(10), at(12)), ev("C", at(12, 20), at(13)))
        val m = TimelineBuilder.build(a, at(7), 9..14)
        // 12:00〜12:20 の空きは 20 分なので出さない
        assertEquals(listOf("now", "focus:A", "up:B", "up:C", "free:13:00-14:00"), kinds(m))
    }

    @Test fun `予定が無い日も範囲いっぱいの空きを出す`() {
        val m = TimelineBuilder.build(agenda(), at(18, 16), 8..21)
        assertEquals(listOf("free:08:00-21:00(now)"), kinds(m))
    }

    @Test fun `同じ時刻に始まる 2 件目からは時刻の列を空ける（空きをはさめば出す）`() {
        val a = agenda(ev("A", at(10), at(11)), ev("B", at(10), at(11)), ev("C", at(10), at(10, 30)), ev("D", at(15), at(16)), ev("E", at(15), at(16)))
        val rows = TimelineBuilder.build(a, at(7), 8..21).rows
        val hidden = sameStartAsPrevious(rows)
        val titles = rows.mapIndexedNotNull { i, r ->
            val t = when (r) { is Upcoming -> r.slice.instance.title; is Focus -> r.slice.instance.title; else -> null }
            t?.let { it to (i in hidden) }
        }
        assertEquals(listOf("A" to false, "B" to true, "C" to true, "D" to false, "E" to true), titles)
    }
}
