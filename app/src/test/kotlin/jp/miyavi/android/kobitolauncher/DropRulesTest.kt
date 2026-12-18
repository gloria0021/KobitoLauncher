package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.DropRules
import jp.miyavi.android.kobitolauncher.feature.home.DropTarget
import jp.miyavi.android.kobitolauncher.feature.home.FolderGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DropRulesTest {
    private fun app(id: Long, x: Int = 0, y: Int = 0) = AppItem(id, AppKey("p$id", "c$id"), Cell(x, y))

    @Test fun moveWithinPageSwaps() {
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(1, 0, 0), app(2, 1, 0)))), nextId = 3)
        val next = DropRules.apply(layout, app(1, 0, 0), DragOrigin.Page(0, Cell(0, 0)), DropTarget.Grid(0, Cell(1, 0), mapOf(2L to Cell(0, 0))), 4, 6)!!
        val cells = next.pages[0].items.associate { it.id to it.cell }
        assertEquals(Cell(1, 0), cells[1])
        assertEquals(Cell(0, 0), cells[2])
    }

    @Test fun drawerToNewPage() {
        val layout = HomeLayout(nextId = 10)
        val next = DropRules.apply(layout, app(10), DragOrigin.Drawer, DropTarget.Grid(1, Cell(2, 2), emptyMap()), 4, 6)!!
        assertEquals(2, next.pages.size)
        assertEquals(Cell(2, 2), next.pages[1].items.single().cell)
        assertEquals(11, next.nextId)
    }

    @Test fun dockFullRejectsFromPage() {
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(1)))), dock = listOf(app(5), null, null, null))
        assertNull(DropRules.apply(layout, app(1), DragOrigin.Page(0, Cell(0, 0)), DropTarget.DockSlot(0), 4, 6))
        val ok = DropRules.apply(layout, app(1), DragOrigin.Page(0, Cell(0, 0)), DropTarget.DockSlot(1), 4, 6)!!
        assertEquals(1L, ok.dock[1]!!.id)
        assertTrue(ok.pages[0].items.isEmpty())
    }

    @Test fun dockSwapWithinDock() {
        val layout = HomeLayout(dock = listOf(app(5), app(6), null, null))
        val next = DropRules.apply(layout, app(5), DragOrigin.Dock(0), DropTarget.DockSlot(1), 4, 6)!!
        assertEquals(listOf(6L, 5L), next.dock.take(2).map { it!!.id })
    }

    @Test fun widgetCannotGoToDock() {
        val w = WidgetItem(3, 1, "a/b", Cell(0, 0), Span(2, 2))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(w))))
        assertNull(DropRules.apply(layout, w, DragOrigin.Page(0, Cell(0, 0)), DropTarget.DockSlot(0), 4, 6))
    }

    @Test fun mergeCreatesFolderThenAdds() {
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(1, 1, 1), app(2, 0, 0), app(3, 2, 0)))), nextId = 20)
        val merged = DropRules.apply(layout, app(2, 0, 0), DragOrigin.Page(0, Cell(0, 0)), DropTarget.Merge(0, null, 1), 4, 6)!!
        val folder = merged.pages[0].items.filterIsInstance<FolderItem>().single()
        assertEquals(Cell(1, 1), folder.cell)
        assertEquals(listOf(1L, 2L), folder.contents.map { it.id })
        val added = DropRules.apply(merged, app(3, 2, 0), DragOrigin.Page(0, Cell(2, 0)), DropTarget.Merge(0, null, folder.id), 4, 6)!!
        assertEquals(3, added.pages[0].items.filterIsInstance<FolderItem>().single().contents.size)
    }

    @Test fun mergeOntoShiftedIconKeepsShiftedPlaces() {
        // 並べ替えで 1 が (1,0)→(2,0)、3 が (2,0)→(3,0) へずれていた所で、ずれた 1 に重ねる: 位置はずれたまま確定する
        val layout = HomeLayout(pages = listOf(Page(1, listOf(app(2, 0, 1), app(1, 1, 0), app(3, 2, 0)))), nextId = 20)
        val shown = mapOf(1L to Cell(2, 0), 3L to Cell(3, 0))
        val merged = DropRules.apply(layout, app(2, 0, 1), DragOrigin.Page(0, Cell(0, 1)), DropTarget.Merge(0, null, 1, shown), 4, 6)!!
        val items = merged.pages[0].items
        assertEquals(Cell(2, 0), items.filterIsInstance<FolderItem>().single().cell)
        assertEquals(Cell(3, 0), items.single { it.id == 3L }.cell)
    }

    @Test fun folderIndexCountsEarlierPages() {
        // 2 ページ目（13 個目から）の左上は 12 番、最後の空きのセルは最後の要素に丸める
        val g = FolderGeometry(1, androidx.compose.ui.geometry.Rect(0f, 0f, 400f, 300f), 4, androidx.compose.ui.geometry.Size(100f, 100f), count = 15, startOf = { 12 })
        assertEquals(12, g.indexAt(androidx.compose.ui.geometry.Offset(10f, 10f)))
        assertEquals(14, g.indexAt(androidx.compose.ui.geometry.Offset(390f, 290f)))
    }

    @Test fun removeFromFolderByDroppingOnX() {
        val folder = FolderItem(9, "", listOf(app(1), app(2), app(3)), Cell(0, 0))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(folder))))
        val next = jp.miyavi.android.kobitolauncher.feature.home.GridPlacement.removeItem(layout, 2)
        assertEquals(listOf(1L, 3L), (next.pages[0].items.single() as FolderItem).contents.map { it.id })
        // 残り 1 つならアイコンに戻る
        val last = jp.miyavi.android.kobitolauncher.feature.home.GridPlacement.removeItem(next, 3)
        assertTrue(last.pages[0].items.single() !is FolderItem)
    }

    @Test fun movingKeepsNameChangedAfterPickUp() {
        // 持ち上げたときは名前なし、メニューで「仕事」に変えてから置く: 名前は残る
        val picked = FolderItem(9, "", listOf(app(1), app(2)), Cell(0, 0))
        val renamed = HomeLayout(pages = listOf(Page(1, listOf(picked.copy(name = "仕事")))))
        val next = DropRules.apply(renamed, picked, DragOrigin.Page(0, Cell(0, 0)), DropTarget.Grid(0, Cell(2, 3), emptyMap()), 4, 6)!!
        val moved = next.pages[0].items.single() as FolderItem
        assertEquals("仕事", moved.name)
        assertEquals(Cell(2, 3), moved.cell)
    }

    @Test fun takeOutOfFolderUnwrapsLastOne() {
        val folder = FolderItem(9, "", listOf(app(1), app(2)), Cell(0, 0))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(folder))))
        val next = DropRules.apply(layout, app(2), DragOrigin.Folder(9), DropTarget.Grid(0, Cell(3, 3), emptyMap()), 4, 6)!!
        assertEquals(setOf(1L, 2L), next.pages[0].items.map { it.id }.toSet())
        assertTrue(next.pages[0].items.none { it is FolderItem })
    }
}
