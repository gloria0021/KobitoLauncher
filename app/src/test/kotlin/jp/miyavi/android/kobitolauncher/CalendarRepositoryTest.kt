package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.calendar.CalendarInfo
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarKeys
import jp.miyavi.android.kobitolauncher.core.calendar.CalendarRepository
import jp.miyavi.android.kobitolauncher.core.model.CalendarPick
import jp.miyavi.android.kobitolauncher.core.model.CalendarView
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.feature.feed.SideOrder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarRepositoryTest {
    private val fake = FakeCalendars().fill()
    private val own = CalendarView("own", pick = CalendarPick.Primary)
    private fun load(vararg v: CalendarView, colors: Map<String, Int> = emptyMap()) = runBlocking { CalendarRepository(fake).load(v.toList(), FakeCalendars.DAY, FakeCalendars.ZONE, colors) }

    @Test fun `ビューごとに選んだカレンダーだけを、1 回の問い合わせで読む`() {
        val d = load(own, CalendarView("all", pick = CalendarPick.All), CalendarView("work", pick = CalendarPick.Chosen, calendars = setOf("k-school")))!!
        assertEquals(1, fake.reads)
        assertEquals(5, d.getValue("own").agenda.timed.size)
        assertEquals(11, d.getValue("all").agenda.timed.size)
        assertEquals(6, d.getValue("work").agenda.timed.size)
        assertEquals("次の日の件数", 1, d.getValue("own").nextCount)
        assertTrue("カレンダーが 1 つなら持ち主は出さない", d.getValue("own").names.isEmpty())
        assertEquals("アドレスは @ の前だけ", "me", d.getValue("all").names[1])
    }

    @Test fun `初めのビューは同じ予定の 2 つの見せ方で、カレンダーのアプリで隠したものは出さない`() {
        assertEquals(listOf(jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode.Timeline, jp.miyavi.android.kobitolauncher.core.model.CalendarViewMode.Day), LauncherSettings.DEFAULT_CALENDAR_VIEWS.map { it.mode })
        fake.list[1] = fake.list[1].copy(visible = false)
        load(*LauncherSettings.DEFAULT_CALENDAR_VIEWS.toTypedArray())!!.values.forEach { assertEquals(5, it.agenda.timed.size) }
        fake.list[0] = fake.list[0].copy(visible = false)
        assertEquals("全部隠してあれば、何も出さない", 0, load(CalendarView("x"))!!.getValue("x").agenda.timed.size)
    }

    @Test fun `前の試作で作ったビューは、そのまま読める`() {
        val old = """{"calendarViews":[{"id":"own","name":"","mode":"Timeline","pick":"Primary"},{"id":"all","name":"","mode":"Day","pick":"All"}]}"""
        val s = jp.miyavi.android.kobitolauncher.core.store.LauncherJson.decodeFromString<LauncherSettings>(old).sanitized()
        assertEquals(listOf(CalendarPick.Primary, CalendarPick.All), s.calendarViews.map { it.pick })
    }

    @Test fun `許可が無ければ読まない`() {
        fake.allowed = false
        assertNull(load(own))
        assertEquals(0, fake.reads)
    }

    @Test fun `変えた色は、予定自身に色が無いときだけ当たる`() {
        val red = 0xFFD50000.toInt()
        val t = load(own, colors = mapOf("k-me" to red))!!.getValue("own").agenda.timed.associate { it.instance.title to it.instance.color }
        assertEquals(red, t["朝のランニング"])
        assertEquals(0xFFE67C73.toInt(), t["歯医者"])
    }

    @Test fun `見分けの値にはアドレスが残らず、端末の番号にもよらない`() {
        val a = CalendarKeys.of("com.google", "me@example.com", "team@group.calendar.google.com", "チーム")
        assertEquals("名前を変えても同じ", a, CalendarKeys.of("com.google", "me@example.com", "team@group.calendar.google.com", "新しい名前"))
        assertNotEquals(a, CalendarKeys.of("com.google", "me@example.com", "other@group.calendar.google.com", "チーム"))
        assertFalse(a.contains("example"))
    }

    @Test fun `隣の面の順番`() {
        assertEquals("cal", SideOrder.first("cal", "feed", true)); assertEquals("feed", SideOrder.second("cal", "feed", true))
        assertEquals("feed", SideOrder.first("cal", "feed", false)); assertEquals("cal", SideOrder.second("cal", "feed", false))
        for (before in listOf(true, false)) {
            assertEquals("片方だけなら、いつもすぐ隣", "feed", SideOrder.first(null, "feed", before)); assertEquals("cal", SideOrder.first("cal", null, before))
            assertNull(SideOrder.second("cal", null, before)); assertNull(SideOrder.first<String>(null, null, before))
        }
    }

    @Test fun `設定の範囲の外を丸め、ビューは空にしない`() {
        val s = LauncherSettings(calendarViews = listOf(own.copy(startHour = 30, endHour = 2)), calendarCorner = 99).sanitized()
        assertEquals(23 to 24, s.calendarViews.single().let { it.startHour to it.endHour })
        assertEquals(12, s.calendarCorner)
        assertEquals(3, LauncherSettings(calendarViews = listOf(own.copy(gridHours = 9))).sanitized().calendarViews.single().gridHours)
        assertEquals(LauncherSettings.DEFAULT_CALENDAR_VIEWS, LauncherSettings(calendarViews = emptyList()).sanitized().calendarViews)
        assertTrue("初めはフィードの手前", LauncherSettings().calendarBeforeFeed)
        assertFalse(LauncherSettings().calendarEnabled)
    }

    private fun info(id: Long, key: String, visible: Boolean = true, primary: Boolean = false) = CalendarInfo(id, "c$id", 0, "me", "x", primary, key, visible)

    /** カレンダーのアプリで全部隠していれば、何も出さない。全部を出すのは、そう選んだときだけ。 */
    @Test fun hiddenCalendarsStayHidden() {
        val all = listOf(info(1, "a", visible = false), info(2, "b", visible = false))
        assertEquals(emptySet<Long>(), CalendarRepository.pick(CalendarView("v"), all))
        assertEquals(emptySet<Long>(), CalendarRepository.pick(CalendarView("v", pick = CalendarPick.Primary), all))
        assertEquals(setOf(1L, 2L), CalendarRepository.pick(CalendarView("v", pick = CalendarPick.All), all))
    }

    /** 同じ持ち主のカレンダーが並んでも見分ける。どれのことか決まらない古い値では、どれも出さない。1 つになっても選択は残る。 */
    @Test fun calendarsOfTheSameOwnerAreDistinct() {
        val both = CalendarKeys.distinct(listOf(info(1, "same") to "work", info(2, "same") to "home", info(3, "other") to "x"))
        assertEquals(3, both.map { it.key }.toSet().size); assertEquals("ふつうの値は変えない", "other", both[2].key)
        assertEquals(setOf(1L), CalendarRepository.pick(CalendarView("v", pick = CalendarPick.Chosen, calendars = setOf(both[0].key)), both))
        assertEquals(emptySet<Long>(), CalendarRepository.pick(CalendarView("v", pick = CalendarPick.Chosen, calendars = setOf("same")), both))
        val alone = CalendarKeys.distinct(listOf(info(1, "same") to "work"))
        assertEquals("same", alone[0].key)
        assertEquals(setOf(1L), CalendarRepository.pick(CalendarView("v", pick = CalendarPick.Chosen, calendars = setOf(both[0].key)), alone))
        assertEquals(7, alone[0].colorIn(mapOf(both[0].key to 7)))
    }
}
