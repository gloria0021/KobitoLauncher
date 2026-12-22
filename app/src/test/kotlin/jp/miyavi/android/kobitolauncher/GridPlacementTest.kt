package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.FolderRules
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridPlacementTest {
    private fun app(id: Long, x: Int, y: Int) = AppItem(id, AppKey("p$id", "c$id"), Cell(x, y))

    @Test fun rejectsOverlapAndOutside() {
        val items = listOf(app(1, 0, 0))
        assertFalse(GridPlacement.canPlace(items, Cell(0, 0), Span(), 4, 6))
        assertFalse(GridPlacement.canPlace(items, Cell(4, 0), Span(), 4, 6))
        assertFalse(GridPlacement.canPlace(items, Cell(3, 5), Span(2, 1), 4, 6))
        assertTrue(GridPlacement.canPlace(items, Cell(1, 0), Span(), 4, 6))
        assertTrue(GridPlacement.canPlace(items, Cell(0, 0), Span(), 4, 6, ignoreId = 1))
    }

    @Test fun findsFirstEmptyForWidget() {
        val items = listOf(app(1, 0, 0), app(2, 1, 0))
        assertEquals(Cell(2, 0), GridPlacement.findEmpty(items, Span(2, 2), 4, 6))
    }

    @Test fun makeRoomSwapsWithOriginOnSamePage() {
        val items = listOf(app(1, 0, 0), app(2, 1, 0))
        assertEquals(mapOf(2L to Cell(0, 0)), GridPlacement.makeRoom(items, 1, Cell(1, 0), Span(), 4, 6, origin = Cell(0, 0)))
    }

    @Test fun reorderShiftsChainTowardOriginInReadingOrder() {
        // 0,1,2,3 が 1 行目に並ぶ。0 を 3 の所へ動かすと、1・2・3 が 1 つずつ左へ詰まる（遠くへ飛ばない）
        val items = listOf(app(1, 0, 0), app(2, 1, 0), app(3, 2, 0), app(4, 3, 0))
        val moved = GridPlacement.makeRoom(items, 1, Cell(3, 0), Span(), 4, 6, origin = Cell(0, 0))
        assertEquals(mapOf(2L to Cell(0, 0), 3L to Cell(1, 0), 4L to Cell(2, 0)), moved)
    }

    @Test fun reorderStopsAtFirstEmptyCell() {
        // 3 の右が空いていれば、そこまでしかずらさない
        val items = listOf(app(1, 0, 1), app(2, 1, 0), app(3, 2, 0))
        val moved = GridPlacement.makeRoom(items, 1, Cell(1, 0), Span(), 4, 6, origin = Cell(0, 1))
        assertEquals(mapOf(2L to Cell(2, 0), 3L to Cell(3, 0)), moved)
    }

    @Test fun reorderWrapsToNextRowAndSkipsWidgets() {
        val widget = WidgetItem(9, 1, "a/b", Cell(0, 1), Span(2, 1))
        val items = listOf(app(1, 3, 0), widget, app(5, 0, 2))
        // 別のページから (3,0) へ: 3,0 の要素は次の空き (2,1)（ウィジェットのセルを飛ばす）へ
        val moved = GridPlacement.makeRoom(items, 99, Cell(3, 0), Span(), 4, 6, origin = null)
        assertEquals(mapOf(1L to Cell(2, 1)), moved)
        assertNull(GridPlacement.makeRoom(items, 99, Cell(1, 1), Span(), 4, 6, origin = null))
    }

    @Test fun makeRoomRejectsWidgetTarget() {
        val items = listOf(WidgetItem(3, 1, "a/b", Cell(0, 0), Span(2, 2)))
        assertNull(GridPlacement.makeRoom(items, 9, Cell(1, 1), Span(), 4, 6, origin = null))
    }

    @Test fun makeRoomFromOtherPageUsesNearestEmpty() {
        val items = listOf(app(1, 0, 0))
        val moved = GridPlacement.makeRoom(items, 9, Cell(0, 0), Span(), 4, 6, origin = null)
        assertNotNull(moved)
        assertEquals(Cell(1, 0), moved!![1])
    }

    @Test fun widgetsOfSameSizeSwap() {
        // 2×2 のウィジェット A を、右の 2×2 のウィジェット B の上へ: B は A の元の場所へ
        val a = WidgetItem(1, 1, "a/a", Cell(0, 0), Span(2, 2))
        val b = WidgetItem(2, 2, "b/b", Cell(2, 0), Span(2, 2))
        assertEquals(mapOf(2L to Cell(0, 0)), GridPlacement.makeRoom(listOf(a, b), 1, Cell(2, 0), Span(2, 2), 4, 6, origin = Cell(0, 0)))
    }

    @Test fun widgetsSwapVertically() {
        val a = WidgetItem(1, 1, "a/a", Cell(0, 0), Span(4, 2))
        val b = WidgetItem(2, 2, "b/b", Cell(0, 2), Span(4, 2))
        assertEquals(mapOf(2L to Cell(0, 0)), GridPlacement.makeRoom(listOf(a, b), 1, Cell(0, 2), Span(4, 2), 4, 6, origin = Cell(0, 0)))
    }

    @Test fun widgetOfDifferentSizeMovesIntoVacatedSpace() {
        // 2×3 の A を、2×2 の B の上へ: B は A の空けた所に入る
        val a = WidgetItem(1, 1, "a/a", Cell(0, 0), Span(2, 3))
        val b = WidgetItem(2, 2, "b/b", Cell(2, 0), Span(2, 2))
        val moved = GridPlacement.makeRoom(listOf(a, b), 1, Cell(2, 0), Span(2, 3), 4, 6, origin = Cell(0, 0))
        assertEquals(mapOf(2L to Cell(0, 0)), moved)
    }

    @Test fun widgetPushesSeveralIconsAside() {
        // 2×1 のウィジェットを、アイコン 2 つの上へ: どちらも近くの空きへ
        val w = WidgetItem(1, 1, "a/a", Cell(0, 3), Span(2, 1))
        val items = listOf(w, app(2, 0, 0), app(3, 1, 0))
        val moved = GridPlacement.makeRoom(items, 1, Cell(0, 0), Span(2, 1), 4, 6, origin = Cell(0, 3))!!
        assertEquals(setOf(2L, 3L), moved.keys)
        val cells = moved.values.toSet()
        assertEquals(2, cells.size)
        assertTrue(cells.none { it.y == 0 && it.x < 2 })
    }

    @Test fun widgetSwapRejectedWhenNoRoom() {
        // 全部埋まったページでは、どかす先が無いので置けない
        val a = WidgetItem(1, 1, "a/a", Cell(0, 0), Span(2, 2))
        val b = WidgetItem(2, 2, "b/b", Cell(2, 0), Span(2, 3))
        val fill = (0 until 4).flatMap { x -> (3 until 6).map { y -> app((x * 10 + y + 100).toLong(), x, y) } } +
            listOf(app(200, 0, 2), app(201, 1, 2))
        assertNull(GridPlacement.makeRoom(listOf(a, b) + fill, 1, Cell(2, 0), Span(2, 2), 4, 6, origin = Cell(0, 0)))
    }

    @Test fun folderGrowsIntoFreeSpaceWithoutPushing() {
        // (1,1) の小さいフォルダ。右 (2,1) が埋まっていれば、押し出さずに、フォルダのセルを含む空いた 2×2 へ広がる
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(1, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(1, 1))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(folder, app(2, 2, 1)))))
        val next = FolderRules.resize(layout, 1, large = true, cols = 4, rows = 6)!!
        val items = next.pages[0].items
        val f = items.single { it.id == 1L }
        assertEquals(Span(2, 2), f.span)
        // 右下へは (2,1) が塞ぐので、左下へ広がる（左上が (0,1)）
        assertEquals(Cell(0, 1), f.cell)
        // ほかの要素は動かない
        assertEquals(Cell(2, 1), items.single { it.id == 2L }.cell)
        // 小に戻すと 1×1、位置は 2×2 の左上
        val back = FolderRules.resize(next, 1, large = false, cols = 4, rows = 6)!!
        assertEquals(Span(), back.pages[0].items.single { it.id == 1L }.span)
    }

    @Test fun folderGrowsRightDownWhenFree() {
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(1, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(1, 1))
        val next = FolderRules.resize(HomeLayout(pages = listOf(Page(1, listOf(folder)))), 1, true, 4, 6)!!
        assertEquals(Cell(1, 1), next.pages[0].items.single().cell)
    }

    @Test fun folderAtEdgeGrowsInward() {
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(1, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(3, 5))
        val next = FolderRules.resize(HomeLayout(pages = listOf(Page(1, listOf(folder)))), 1, true, 4, 6)!!
        assertEquals(Cell(2, 4), next.pages[0].items.single().cell)
    }

    @Test fun folderDoesNotGrowWhenEverySideIsTaken() {
        // (1,1) の周りの 8 マスが埋まっていれば、押し出さずに null（「スペースがありません」）
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(1, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(1, 1))
        val around = listOf(0 to 0, 1 to 0, 2 to 0, 0 to 1, 2 to 1, 0 to 2, 1 to 2, 2 to 2).mapIndexed { i, (x, y) -> app((100 + i).toLong(), x, y) }
        assertNull(FolderRules.resize(HomeLayout(pages = listOf(Page(1, listOf(folder) + around))), 1, true, 4, 6))
    }

    @Test fun folderCannotGrowOnFullPage() {
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(1, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(0, 0))
        val full = (0 until 4).flatMap { x -> (0 until 6).map { y -> app((x * 10 + y + 100).toLong(), x, y) } }.filterNot { it.cell == Cell(0, 0) }
        assertNull(FolderRules.resize(HomeLayout(pages = listOf(Page(1, listOf(folder) + full))), 1, true, 4, 6))
    }

    @Test fun addToHomeCreatesNewPageWhenFull() {
        val full = (0 until 4).flatMap { x -> (0 until 6).map { y -> app((x * 10 + y + 100).toLong(), x, y) } }
        val layout = HomeLayout(pages = listOf(Page(1, full)))
        val next = GridPlacement.addToHome(layout, app(5, 0, 0), 0, 4, 6)
        assertEquals(2, next.pages.size)
        assertEquals(Cell(0, 0), next.pages[1].items.single().cell)
    }

    @Test fun reflowMovesOverflowWithoutLosingItems() {
        // 6×8 から 4×6 へ。右下の要素は消えずに空きか新しいページへ
        val items = listOf(app(1, 5, 7), app(2, 0, 0), WidgetItem(3, 7, "a/b", Cell(2, 0), Span(4, 2)))
        val layout = HomeLayout(pages = listOf(Page(1, items)), dock = listOf(app(10, 0, 0), null, null, null, null, app(11, 0, 0)))
        val next = GridPlacement.reflow(layout, 4, 6, 4) { Span(2, 1) }
        val all = next.allItems().map { it.id }.toSet()
        assertEquals(setOf(1L, 2L, 3L, 10L, 11L), all)
        next.pages.forEach { p -> p.items.forEach { assertTrue(GridPlacement.fits(it.cell, it.span, 4, 6)) } }
        assertEquals(4, next.dock.size)
        val widget = next.allItems().first { it.id == 3L }
        assertEquals(Span(2, 2), widget.span)
    }

    @Test fun trimKeepsFirstPage() {
        val layout = HomeLayout(pages = listOf(Page(1), Page(2), Page(3, listOf(app(1, 0, 0))), Page(4)))
        assertEquals(listOf(1L, 3L), GridPlacement.trimEmptyPages(layout).pages.map { it.id })
    }

    @Test fun removePackageCleansFolders() {
        val folder = jp.miyavi.android.kobitolauncher.core.model.FolderItem(5, "f", listOf(app(1, 0, 0), app(2, 0, 0)), Cell(1, 1))
        val layout = HomeLayout(pages = listOf(Page(1, listOf(folder))))
        val next = GridPlacement.removePackage(layout, "p1") { null }
        val remaining = next.pages[0].items.single()
        assertTrue(remaining is AppItem)
        assertEquals(Cell(1, 1), remaining.cell)
    }
}
