package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.feature.home.GridPlacement
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** 場所を空けたあとの並びで、要素どうしが重ならないこと（フォルダを並べて動かすと重なっていた。マスター指摘 2026-12-19）。 */
class MakeRoomFuzzTest {
    private fun overlaps(a: HomeItem, ac: Cell, b: HomeItem, bc: Cell) =
        ac.x < bc.x + b.span.w && bc.x < ac.x + a.span.w && ac.y < bc.y + b.span.h && bc.y < ac.y + a.span.h

    @Test fun displacedItemsNeverOverlap() {
        val rnd = Random(7)
        repeat(4000) { round ->
            val cols = listOf(4, 5, 6).random(rnd)
            val rows = 6
            val items = mutableListOf<HomeItem>()
            var id = 1L
            repeat(rnd.nextInt(3, 12)) {
                val large = rnd.nextInt(3) == 0
                val folder = rnd.nextBoolean() || large
                val item: HomeItem = if (folder) FolderItem(id, "", listOf(AppItem(id * 100, AppKey("a", "b")), AppItem(id * 100 + 1, AppKey("c", "d"))), Cell(0, 0), large = large)
                else AppItem(id, AppKey("p$id", "c"), Cell(0, 0))
                val spot = GridPlacement.findEmpty(items, item.span, cols, rows) ?: return@repeat
                items += item.moved(spot); id++
            }
            if (items.size < 2) return@repeat
            val dragged = items.random(rnd)
            val target = Cell(rnd.nextInt(0, cols - dragged.span.w + 1), rnd.nextInt(0, rows - dragged.span.h + 1))
            val moved = GridPlacement.makeRoom(items, dragged.id, target, dragged.span, cols, rows, origin = dragged.cell) ?: return@repeat
            val placed = items.filter { it.id != dragged.id }.map { it to (moved[it.id] ?: it.cell) } + (dragged to target)
            for (i in placed.indices) for (j in i + 1 until placed.size) {
                val (a, ac) = placed[i]; val (b, bc) = placed[j]
                if (overlaps(a, ac, b, bc)) fail("round $round cols $cols dragged ${dragged.id}${dragged.span} ${dragged.cell}->$target: ${a.id}${a.span}@$ac overlaps ${b.id}${b.span}@$bc; items=${items.map { "${it.id}${it.span}@${it.cell}" }}")
            }
        }
    }
}
