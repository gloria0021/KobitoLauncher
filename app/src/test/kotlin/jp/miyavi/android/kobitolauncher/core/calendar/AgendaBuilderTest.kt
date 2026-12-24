package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class AgendaBuilderTest {

    @Test fun `時刻の順に並び、同じ開始なら長い方が先`() {
        val a = agenda(ev("短い", at(10), at(10, 30)), ev("朝", at(7), at(8)), ev("長い", at(10), at(12)))
        assertEquals(listOf("朝", "長い", "短い"), a.timed.map { it.instance.title })
    }

    @Test fun `日をまたぐ予定はその日に掛かる部分だけ`() {
        val late = ev("夜更かし", at(23), at(25))
        val today = agenda(late)
        assertEquals(at(23), today.timed.single().visibleStart)
        assertEquals(at(24), today.timed.single().visibleEnd)
        assertTrue(today.timed.single().endsAfterDay)

        val tomorrow = agenda(late, day = DAY.plusDays(1))
        assertEquals(at(24), tomorrow.timed.single().visibleStart)
        assertTrue(tomorrow.timed.single().startsBeforeDay)
    }

    @Test fun `終日の予定は UTC の日付で判定し前日に漏れない`() {
        // 東京（+9）で 12/14 の終日 = UTC の 12/14 0:00〜12/15 0:00。東京の 12/13 には出ない
        val e = allDay("出張", DAY)
        assertEquals(1, agenda(e).allDay.size)
        assertEquals(0, agenda(e, day = DAY.minusDays(1)).allDay.size)
        assertEquals(0, agenda(e, day = DAY.plusDays(1)).allDay.size)
        assertTrue(agenda(e).timed.isEmpty())
    }

    @Test fun `西のタイムゾーンでも終日の日付はずれない`() {
        val la = ZoneId.of("America/Los_Angeles")
        val e = allDay("休み", DAY)
        assertEquals(1, agenda(e, zone = la).allDay.size)
        assertEquals(0, agenda(e, day = DAY.minusDays(1), zone = la).allDay.size)
    }

    @Test fun `複数日の終日は掛かる各日に出る`() {
        val e = allDay("合宿", DAY, DAY.plusDays(2))
        (0L..2L).forEach { assertEquals(1, agenda(e, day = DAY.plusDays(it)).allDay.size) }
        assertEquals(0, agenda(e, day = DAY.plusDays(3)).allDay.size)
    }

    @Test fun `辞退・キャンセル・グループ外は出さず、未回答は出す`() {
        val a = agenda(
            ev("辞退", at(9), at(10), response = Response.Declined),
            ev("中止", at(10), at(11), canceled = true),
            ev("他のカレンダー", at(11), at(12), calendarId = 9),
            ev("未回答", at(13), at(14), response = Response.NeedsAction),
        )
        assertEquals(listOf("未回答"), a.timed.map { it.instance.title })
    }

    @Test fun `ほかの日の予定は出さない`() {
        assertTrue(agenda(ev("昨日", at(-5), at(-4)), ev("明日", at(30), at(31))).timed.isEmpty())
    }

    @Test fun `長さ 0 の予定は開始がその日なら出る`() {
        assertEquals(1, agenda(ev("目印", at(12), at(12))).timed.size)
        assertFalse(agenda(ev("翌日の 0 時", at(24), at(24))).timed.isNotEmpty())
    }

    @Test fun `問い合わせの範囲は前後 1 日広い`() {
        val (from, to) = AgendaBuilder.queryWindow(DAY, TOKYO)
        assertEquals(at(-24), from)
        assertEquals(at(48), to)
    }
}
