package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EventMergeTest {
    private val t0 = Instant.parse("2026-12-17T10:00:00Z")
    private fun ev(id: Long, cal: Long, title: String, start: Long = 0, end: Long = 120, uid: String? = null, response: Response = Response.None) =
        EventInstance(id, cal, title, t0.plusSeconds(start * 60), t0.plusSeconds(end * 60), false, 0, response, uid = uid)

    @Test fun `表記をそろえて完全に一致し、時刻も同じならまとめる`() {
        val out = EventMerge.merge(listOf(ev(1, 2, "【六甲道】第3週レッスン[上級]サブ待機 "), ev(2, 1, "【六甲道】第3週レッスン［上級］サブ待機")))
        assertEquals(1, out.size)
        assertEquals(1L, out[0].calendarId)
        assertEquals(listOf(1L, 2L), out[0].calendarIds)
    }

    @Test fun `前方一致や含むだけではまとめない`() {
        assertEquals(2, EventMerge.merge(listOf(ev(1, 1, "【六甲道】第3週木曜日"), ev(2, 2, "【六甲道】第3週レッスン"))).size)
        assertEquals(2, EventMerge.merge(listOf(ev(1, 1, "【六甲道】出勤"), ev(2, 2, "【六甲道】再出勤"))).size)
    }

    @Test fun `時刻が違う・同じカレンダーの中ならまとめない`() {
        assertEquals(2, EventMerge.merge(listOf(ev(1, 1, "定例"), ev(2, 2, "定例", end = 90))).size)
        assertEquals(2, EventMerge.merge(listOf(ev(1, 1, "定例"), ev(2, 1, "定例"))).size)
    }

    @Test fun `共有された同じ予定は、タイトルが違ってもまとめる`() {
        assertEquals(1, EventMerge.merge(listOf(ev(1, 1, "打合せ", uid = "abc@google.com"), ev(2, 2, "【元町】打合せ", uid = "abc@google.com"))).size)
    }

    @Test fun `返事待ちの予定は手前に出さない`() {
        val out = EventMerge.merge(listOf(ev(1, 1, "定例", response = Response.NeedsAction), ev(2, 2, "定例"))).single()
        assertEquals(2L, out.calendarId)
    }

    @Test fun `3 つまとめ、連名はグループが全部そろえば全員`() {
        val out = EventMerge.merge(listOf(ev(1, 1, "夕食"), ev(2, 2, "夕食"), ev(3, 3, "夕食"))).single()
        val names = mapOf(1L to "自分", 2L to "家族", 3L to "仕事")
        assertEquals("全員", CalendarLabels.owners(names, out.calendarIds, "全員"))
        assertEquals("自分・家族", CalendarLabels.owners(names + (4L to "趣味"), listOf(1L, 2L), "全員"))
        assertNull(CalendarLabels.owners(emptyMap(), out.calendarIds, "全員"))
    }
}
