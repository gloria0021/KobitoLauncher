package jp.miyavi.android.genericlauncher

import jp.miyavi.android.genericlauncher.core.model.AppItem
import jp.miyavi.android.genericlauncher.core.model.AppKey
import jp.miyavi.android.genericlauncher.core.model.Cell
import jp.miyavi.android.genericlauncher.core.model.FolderItem
import jp.miyavi.android.genericlauncher.core.model.ShortcutItem
import jp.miyavi.android.genericlauncher.feature.home.FolderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRulesTest {
    private fun app(id: Long, pkg: String = "p$id", x: Int = 0, y: Int = 0) = AppItem(id, AppKey(pkg, "c$id"), Cell(x, y))

    @Test fun createKeepsTargetCell() {
        val folder = FolderRules.create(10, app(1, x = 2, y = 3), app(2, x = 0, y = 0))
        assertEquals(Cell(2, 3), folder.cell)
        assertEquals(listOf(1L, 2L), folder.contents.map { it.id })
    }

    @Test fun addAndRemove() {
        var folder = FolderRules.create(10, app(1), app(2))
        folder = FolderRules.add(folder, app(3))
        assertEquals(3, folder.contents.size)
        val (after, leaf) = FolderRules.remove(folder, 3)
        assertEquals(3L, leaf!!.id)
        assertTrue(after is FolderItem)
    }

    @Test fun oneLeftBecomesItemZeroRemoves() {
        val folder = FolderItem(10, "x", listOf(app(1), app(2)), Cell(1, 1))
        val (after, _) = FolderRules.remove(folder, 2)
        assertTrue(after is AppItem)
        assertEquals(Cell(1, 1), after!!.cell)
        assertNull(FolderRules.normalize(folder.copy(contents = emptyList())))
    }

    @Test fun badgeTotalSumsApps() {
        val folder = FolderItem(10, "", listOf(app(1, "a"), app(2, "b"), ShortcutItem(3, "a", "s")))
        assertEquals(5, FolderRules.badgeTotal(folder) { mapOf("a" to 3, "b" to 2)[it] ?: 0 })
    }

    @Test fun reorder() {
        val folder = FolderItem(10, "", listOf(app(1), app(2), app(3)))
        assertEquals(listOf(3L, 1L, 2L), FolderRules.reorder(folder, 2, 0).contents.map { it.id })
    }
}
