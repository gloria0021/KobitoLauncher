package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.unit.dp
import jp.miyavi.android.kobitolauncher.feature.home.Faces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 広い画面で、どの 2 面を並べるか（specs/005-foldable）。 */
class FacesTest {
    @Test fun splitsByRoomNotByDevice() {
        assertFalse("スマホ", Faces.two(411.dp, 914.dp))
        assertFalse("横向きのスマホ（低い）", Faces.two(914.dp, 411.dp))
        assertFalse("縦に開く機種", Faces.two(360.dp, 879.dp))
        assertTrue("折りたたみの内側", Faces.two(852.dp, 883.dp))
        assertTrue("横に広い内側", Faces.two(932.dp, 704.dp))
        assertTrue("タブレット", Faces.two(1280.dp, 800.dp))
    }

    /** 隣の面が 2 つ・ホームが 2 ページ。番号は 0 奥の面、1 手前の面、2・3 ホーム。 */
    @Test fun homePagesComeFirst() {
        assertEquals("ホーム 1 → ホーム 1・2", 2, Faces.opened(2, 2, 2))
        assertEquals("1 ページでも同じ", 2, Faces.opened(2, 2, 1))
        assertEquals("ホーム 2 → ホーム 1・2", 2, Faces.opened(3, 2, 2))
        assertEquals("手前の面 → 奥＋手前", 0, Faces.opened(1, 2, 2))
        assertEquals("奥の面だけは左へ", 0, Faces.opened(0, 2, 2))
        assertEquals("ホーム 3 → ホーム 2・3", 3, Faces.opened(4, 2, 3))
        assertEquals("ホーム 1・2 はホーム 1 へ、ほかは右が残る", listOf(1, 2, 2, 4), (0..3).map { Faces.closed(it, 2, 3) })
    }

    @Test fun withoutSidesTheHomePagesShareTheScreen() {
        assertEquals(0, Faces.opened(0, 0, 3)); assertEquals(0, Faces.home(0))
        assertEquals("1 ページでも、空きのページと並ぶ", 0, Faces.last(0, 1))
        assertEquals("空きのページは残らない", 0, Faces.closed(0, 0, 1))
        assertEquals("隣の面があっても、ふだんはホームが 2 つ", listOf(0, 1, 2), (0..2).map { Faces.home(it) })
    }

    @Test fun countsOpenSidesAndTheFirstPage() {
        assertEquals(listOf(2, 1, 0, 0), (0..3).map { Faces.openSides(it, 2) })
        assertEquals(listOf(0, 0, 0, 1), (0..3).map { Faces.page(it, 2) })
    }
}
