package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import jp.miyavi.android.kobitolauncher.core.apps.DrawerPins
import jp.miyavi.android.kobitolauncher.feature.home.PinGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrawerPinsTest {
    private val apps = listOf("a", "b", "c", "d", "e")

    @Test
    fun pinnedComeFirstInSavedOrder() {
        val r = DrawerPins.arrange(apps, listOf("d", "b")) { it }
        assertEquals(listOf("d", "b", "a", "c", "e"), r.items)
        assertEquals(listOf("d", "b"), r.pinned)
    }

    @Test
    fun missingOrHiddenPinsAreSkipped() {
        // "x" は消えた・隠したアプリ（渡す一覧に無い）
        val r = DrawerPins.arrange(apps, listOf("x", "c", "c")) { it }
        assertEquals(listOf("c", "a", "b", "d", "e"), r.items)
        assertEquals(listOf("c"), r.pinned)
        assertEquals(apps, DrawerPins.arrange(apps, listOf("x")) { it }.items)
    }

    @Test
    fun pinAppendsAndUnpinRemoves() {
        assertEquals(listOf("a", "b"), DrawerPins.pin(listOf("a"), "b"))
        assertEquals(listOf("a"), DrawerPins.pin(listOf("a"), "a"))
        assertEquals(listOf("b"), DrawerPins.unpin(listOf("a", "b"), "a"))
    }

    @Test
    fun movedPlacesKeyAtIndex() {
        val shown = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), DrawerPins.moved(shown, "a", 2))
        assertEquals(listOf("d", "a", "b", "c"), DrawerPins.moved(shown, "d", 0))
        assertEquals(listOf("b", "c", "d", "a"), DrawerPins.moved(shown, "a", 99))
        assertEquals(shown, DrawerPins.moved(shown, "z", 1))
    }

    @Test
    fun reorderKeepsPinsThatAreNotShown() {
        // "x" は今は隠している（入れ直したら戻る）
        assertEquals(listOf("c", "a", "x"), DrawerPins.reorder(listOf("a", "x", "c"), listOf("c", "a")))
    }

    @Test
    fun pinGeometryMapsPointerToSlot() {
        // 4 列、ピン留め 6 個、持ち上げたのは 5 番目（2 行目の 2 列目）。セルは 100×120
        val from = Rect(Offset(110f, 320f), androidx.compose.ui.geometry.Size(100f, 120f))
        val g = PinGeometry("k", fromIndex = 5, count = 6, columns = 4, from = from)
        assertEquals(Rect(Offset(10f, 200f), androidx.compose.ui.geometry.Size(100f, 120f)), g.slot(0))
        assertEquals(0, g.indexAt(Offset(50f, 250f)))
        assertEquals(3, g.indexAt(Offset(390f, 250f)))
        // 2 行目の空いた所（7・8 番目）は最後のピン留めへ寄せる
        assertEquals(5, g.indexAt(Offset(390f, 380f)))
        // 段より上（検索欄の辺り）は先頭の行
        assertEquals(1, g.indexAt(Offset(150f, 20f)))
        // 段の下の端から半行までは段の中、それより下は持ち出し
        assertEquals(4, g.indexAt(Offset(50f, 490f)))
        assertNull(g.indexAt(Offset(50f, 510f)))
    }
}
