package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EmptyMoodTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private val day = LocalDate.of(2026, 12, 24)
    private fun at(h: Int) = day.atTime(h, 0).atZone(zone).toInstant()
    private fun mood(date: LocalDate, h: Int, end: Int = 22) = EmptyMood.of(DayAgenda(date, zone, emptyList(), emptyList()), at(h), day, end)

    @Test fun `時刻と日で、過ごし方が変わる`() {
        assertEquals(EmptyMood.Morning, mood(day, 6)); assertEquals(EmptyMood.Morning, mood(day, 9))
        assertEquals(EmptyMood.Daytime, mood(day, 10)); assertEquals(EmptyMood.Daytime, mood(day, 17))
        assertEquals(EmptyMood.Night, mood(day, 18)); assertEquals("範囲が終わったら夜", EmptyMood.Night, mood(day, 15, end = 15))
        assertEquals(EmptyMood.Ahead, mood(day.plusDays(1), 20)); assertEquals(EmptyMood.Night, mood(day.minusDays(1), 9))
    }

    @Test fun `終日の予定だけでも、空の日ではない`() {
        val e = EventInstance(1, 1, "旅行", at(0), at(23), true, 0, ownColor = false)
        assertNull(EmptyMood.of(DayAgenda(day, zone, listOf(e), emptyList()), at(12), day, 22))
    }
}
