package jp.miyavi.android.kobitolauncher.core.calendar

import jp.miyavi.android.kobitolauncher.core.calendar.OwnerSpot.Area
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnerSpotTest {
    private val title = Area(0f, 0f, 60f, 20f)

    @Test fun `空いていれば右下。途中に予定が重なっていても変わらない`() {
        assertEquals(70f to 184f, OwnerSpot.find(100f, 200f, 30f, 16f, listOf(title)))
        assertEquals(70f to 184f, OwnerSpot.find(100f, 200f, 30f, 16f, listOf(title, Area(8f, 60f, 100f, 100f))))
    }

    @Test fun `右下がふさがっていれば左下、左下もふさがっていれば重なる予定のすぐ上`() {
        assertEquals(0f to 184f, OwnerSpot.find(100f, 200f, 30f, 16f, listOf(title, Area(40f, 100f, 100f, 200f))))
        assertEquals(70f to 84f, OwnerSpot.find(100f, 200f, 30f, 16f, listOf(title, Area(8f, 100f, 100f, 200f))))
    }

    @Test fun `時刻の横が空いていれば、そこに置く。どこにも無ければ置かない`() {
        val time = Area(0f, 20f, 64f, 36f); val over = Area(8f, 40f, 100f, 90f)
        assertEquals(70f to 24f, OwnerSpot.find(100f, 90f, 30f, 16f, listOf(title, time, over)))
        assertNull(OwnerSpot.find(100f, 36f, 45f, 16f, listOf(title, time)))
    }

    @Test fun `上に重なる帯だけを数える`() {
        val m = DayViewBuilder.build(agenda(ev("A", at(8), at(14)), ev("B", at(10), at(11), calendarId = 2), ev("C", at(14), at(16))), 8, 21, at(11, 40))
        val places = DayViewBuilder.layout(m.blocks, 50f)
        assertEquals(listOf(120f to 180f), OwnerSpot.covers(m.blocks, places, 0).map { it.top to it.bottom })
        assertEquals(emptyList<Area>(), OwnerSpot.covers(m.blocks, places, 1))
    }
}
