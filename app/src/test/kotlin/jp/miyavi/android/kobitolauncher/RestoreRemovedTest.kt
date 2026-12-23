package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

/** 「元に戻す」（外した直後ならそのまま、間に動かしていれば今の配置を保って戻す）。 */
class RestoreRemovedTest {
    private fun app(id: Long, x: Int = 0, y: Int = 0) = AppItem(id, AppKey("p$id", "c$id"), Cell(x, y))
    private fun removed(before: HomeLayout, id: Long) = GridPlacement.trimEmptyPages(GridPlacement.removeItem(before, id))
    private fun restore(current: HomeLayout, before: HomeLayout, item: HomeItem) = GridPlacement.restoreRemoved(current, before, item, 4, 6)

    @Test fun untouchedLayoutComesBackAsItWas() {
        val folder = FolderItem(10, "仕事", listOf(app(1), app(2)), Cell(1, 1))
        val stack = WidgetItem(20, 5, "a/b", Cell(0, 2), Span(2, 2), stack = listOf(WidgetItem(21, 6, "a/c", Cell(0, 2), Span(2, 2))))
        val before = HomeLayout(pages = listOf(Page(1, listOf(folder, stack)), Page(2, listOf(app(3)))), dock = listOf(app(4), null, null, null), nextId = 30)
        // フォルダの中（1 つになってほどける）・スタック・最後の 1 つ（ページごと消える）・ドック
        for (item in listOf(app(1), stack, app(3), app(4))) assertEquals(before, restore(removed(before, item.id), before, item))
    }

    @Test fun movedOthersStayAndItemReturnsToItsPlace() {
        val before = HomeLayout(pages = listOf(Page(1, listOf(app(1, 0, 0), app(2, 1, 0)))))
        val now = removed(before, 1).copy(pages = listOf(Page(1, listOf(app(2, 3, 3)))))
        val after = restore(now, before, app(1, 0, 0))
        assertEquals(setOf(1L to Cell(0, 0), 2L to Cell(3, 3)), after.pages[0].items.map { it.id to it.cell }.toSet())
    }

    @Test fun takenPlaceFallsBackToAnEmptyCell() {
        val before = HomeLayout(pages = listOf(Page(1, listOf(app(1, 0, 0), app(2, 1, 0)))))
        val now = removed(before, 1).copy(pages = listOf(Page(1, listOf(app(2, 0, 0)))))
        val items = restore(now, before, app(1, 0, 0)).pages[0].items
        assertEquals(setOf(1L, 2L), items.map { it.id }.toSet())
        assertEquals(2, items.map { it.cell }.toSet().size)
    }

    @Test fun goesBackIntoTheFolderAndDockSlot() {
        val folder = FolderItem(10, "", listOf(app(1), app(2), app(3)), Cell(0, 0))
        val before = HomeLayout(pages = listOf(Page(1, listOf(folder, app(5, 2, 2)))), dock = listOf(null, app(4), null, null))
        val moved = { l: HomeLayout -> l.copy(pages = l.pages.map { p -> p.copy(items = p.items.map { if (it.id == 5L) it.moved(Cell(3, 3)) else it }) }) }
        val f = GridPlacement.findItem(restore(moved(removed(before, 1)), before, app(1)), 10) as FolderItem
        assertEquals(setOf(1L, 2L, 3L), f.contents.map { it.id }.toSet())
        assertEquals(4L, restore(moved(removed(before, 4)), before, app(4)).dock[1]?.id)
    }

    @Test fun neverDuplicates() {
        val before = HomeLayout(pages = listOf(Page(1, listOf(app(1, 0, 0), app(2, 1, 0)))))
        assertEquals(before, restore(before, before, app(1, 0, 0)))
    }
}
