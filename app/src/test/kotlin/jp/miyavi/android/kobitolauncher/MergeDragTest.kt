package jp.miyavi.android.kobitolauncher

import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.core.model.Span
import jp.miyavi.android.kobitolauncher.core.model.WidgetItem
import jp.miyavi.android.kobitolauncher.feature.home.DragController
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.DropRules
import jp.miyavi.android.kobitolauncher.feature.home.HomeGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** ホームのページで重ねる（フォルダ・ウィジェットのスタック）を、実際の [DragController] で確かめる。格子は 4×6、1 マス 100px。 */
@RunWith(RobolectricTestRunner::class)
class MergeDragTest {
    private class Rig(private val test: TestScope, items: List<HomeItem>) {
        private val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { delay(8); return onFrame(test.currentTime * 1_000_000) }
        }
        private fun <T> spec() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)
        var layout = HomeLayout(pages = listOf(Page(1, items)), nextId = 50)
        val geometry = HomeGeometry().apply { workspace = Rect(0f, 0f, 400f, 600f); dock = Rect(0f, 700f, 400f, 800f); cols = 4; rows = 6 }
        val drag = DragController(
            scope = CoroutineScope(test.backgroundScope.coroutineContext + clock),
            geometry = geometry, pager = PagerState { 2 }, haptics = { LauncherHaptics.None }, layout = { layout }, locked = { false },
            spatial = { spec() }, fastScale = { spec() }, fadeOut = { spec() }, animationsRemoved = { false },
            commit = { item, origin, target -> DropRules.apply(layout, item, origin, target, 4, 6)?.let { layout = it; true } ?: false },
            onLeaveFolder = {},
        )

        var offset = 0f

        /** [item] を [to] のマスへ、指の細かい動き（8ms ごと）で運び、[hold] ms 止めて離す。止めている間も指は少しぶれる。 */
        fun carry(item: HomeItem, to: Cell, hold: Long, travelMs: Long = 240, pauses: Int = 0) {
            val size = Size(item.span.w * 100f, item.span.h * 100f)
            val from = Rect(Offset(item.cell.x * 100f, item.cell.y * 100f), size)
            val start = from.center
            val goal = Offset(to.x * 100f, to.y * 100f) + Offset(size.width / 2, size.height / 2) - Offset(offset * item.span.w, 0f)
            drag.start(item, DragOrigin.Page(0, item.cell), from, start) {}
            test.advanceTimeBy(400)
            val steps = (travelMs / 8).toInt()
            for (i in 1..steps) { drag.move(start + (goal - start) * (i.toFloat() / steps), 8f); test.advanceTimeBy(8)
                // 途中で何度か指が止まる
                if (pauses > 0 && i % (steps / (pauses + 1)).coerceAtLeast(1) == 0) test.advanceTimeBy(900)
            }
            for (i in 0 until (hold / 8).toInt()) { drag.move(goal + Offset(if (i % 2 == 0) 1f else -1f, 0f), 8f); test.advanceTimeBy(8) }
            drag.end()
            test.advanceTimeBy(1500)
        }
    }
    private fun app(id: Long, x: Int, y: Int) = AppItem(id, AppKey("p$id", "c"), Cell(x, y))
    private fun widget(id: Long, x: Int, y: Int) = WidgetItem(id, id.toInt(), "w/$id", Cell(x, y), Span(2, 2))

    @Test fun appOnNeighbourMakesFolder() = runTest {
        val r = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0)))
        r.carry(app(1, 0, 0), Cell(1, 0), hold = 600)
        assertTrue("${r.layout.pages[0].items}", r.layout.pages[0].items.single() is FolderItem)
    }

    @Test fun appOnFarAppMakesFolder() = runTest {
        val r = Rig(this, listOf(app(1, 0, 0), app(2, 3, 4), app(3, 1, 0), app(4, 2, 0)))
        r.carry(app(1, 0, 0), Cell(3, 4), hold = 600)
        assertEquals(1, r.layout.pages[0].items.count { it is FolderItem })
    }

    @Test fun appGoesIntoLargeFolder() = runTest {
        val large = FolderItem(9, "f", listOf(app(10, 0, 0), app(11, 0, 0)), Cell(2, 2), large = true)
        val r = Rig(this, listOf(app(1, 0, 0), large))
        r.carry(app(1, 0, 0), Cell(2, 2), hold = 600)
        assertEquals(3, (r.layout.pages[0].items.single() as FolderItem).contents.size)
    }

    @Test fun widgetOnSameSizeWidgetMakesStack() = runTest {
        val r = Rig(this, listOf(widget(1, 0, 0), widget(2, 2, 0)))
        r.carry(widget(1, 0, 0), Cell(2, 0), hold = 700)
        assertEquals(listOf(2L, 1L), (r.layout.pages[0].items.single() as WidgetItem).members.map { it.id })
    }

    private fun merged(r: Rig) = r.layout.pages[0].items.any { it is FolderItem || it is WidgetItem && it.stack.isNotEmpty() }

    @Test fun mergesAtAnySpeed() = runTest {
        // 素早くても、とてもゆっくりでも（隣まで 0.16〜12 秒）、途中で何度止まっても、真ん中で止めれば重なる。少しずれていてもよい
        for (off in listOf(0f, 15f)) for (t in listOf(160L, 320L, 640L, 1200L, 2000L, 5000L, 12000L)) for (p in listOf(0, 7)) {
            val near = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0))).also { it.offset = off; it.carry(app(1, 0, 0), Cell(1, 0), 600, t, p) }
            assertTrue("隣のアプリ off=$off t=$t p=$p", merged(near))
            val far = Rig(this, listOf(app(1, 0, 0), app(2, 3, 4))).also { it.offset = off; it.carry(app(1, 0, 0), Cell(3, 4), 600, t, p) }
            assertTrue("離れたアプリ off=$off t=$t p=$p", merged(far))
            val widgets = Rig(this, listOf(widget(1, 0, 0), widget(2, 2, 0))).also { it.offset = off; it.carry(widget(1, 0, 0), Cell(2, 0), 600, t, p) }
            assertTrue("ウィジェット off=$off t=$t p=$p", merged(widgets))
        }
    }

    @Test fun droppingBesideCentreReorders() = runTest {
        // 真ん中の手前で離したら並べ替えになる
        for (t in listOf(160L, 640L, 2000L)) {
            val r = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0))).also { it.offset = 30f; it.carry(app(1, 0, 0), Cell(1, 0), 600, t) }
            assertEquals("t=$t", mapOf(1L to Cell(1, 0), 2L to Cell(0, 0)), r.layout.pages[0].items.associate { it.id to it.cell })
        }
    }

    @Test fun canChaseWidgetThatMovedAway() = runTest {
        // 真ん中を通り過ぎて相手がよけた後、よけた先へ追いかけて重ねる
        val r = Rig(this, listOf(widget(1, 0, 0), widget(2, 2, 0)))
        val w = widget(1, 0, 0)
        r.drag.start(w, DragOrigin.Page(0, w.cell), Rect(0f, 0f, 200f, 200f), Offset(100f, 100f)) {}
        for (x in 100..370 step 5) { r.drag.move(Offset(x.toFloat(), 100f), 8f); advanceTimeBy(8) }
        advanceTimeBy(300)
        val moved = r.drag.displacedFor(0)[2L]!!
        assertTrue("$moved", moved != Cell(2, 0))
        val goal = Offset(moved.x * 100f + 100f, moved.y * 100f + 100f)
        for (i in 1..60) { r.drag.move(Offset(370f, 100f) + (goal - Offset(370f, 100f)) * (i / 60f), 8f); advanceTimeBy(16) }
        advanceTimeBy(500)
        r.drag.end()
        advanceTimeBy(1500)
        assertTrue("${r.layout.pages[0].items}", merged(r))
    }

    @Test fun neighbourStaysUntilPassedThenMakesRoom() = runTest {
        val r = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0)))
        r.drag.start(app(1, 0, 0), DragOrigin.Page(0, Cell(0, 0)), Rect(0f, 0f, 100f, 100f), Offset(50f, 50f)) {}
        for (x in 50..120) { r.drag.move(Offset(x.toFloat(), 50f), 8f); advanceTimeBy(60) }
        // 手前側で長く止まっても、よけない
        advanceTimeBy(5_000)
        assertEquals(null, r.drag.displacedFor(0)[2L])
        for (x in 120..180 step 4) { r.drag.move(Offset(x.toFloat(), 50f), 8f); advanceTimeBy(8) }
        advanceTimeBy(300)
        assertEquals(Cell(0, 0), r.drag.displacedFor(0)[2L])
    }

    @Test fun leavingCentreCancelsMerge() = runTest {
        // 重なって台になった後、手前へ戻して離すとフォルダにしない
        val r = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0)))
        r.drag.start(app(1, 0, 0), DragOrigin.Page(0, Cell(0, 0)), Rect(0f, 0f, 100f, 100f), Offset(50f, 50f)) {}
        for (x in 50..150 step 2) { r.drag.move(Offset(x.toFloat(), 50f), 8f); advanceTimeBy(8) }
        advanceTimeBy(500)
        assertEquals(2L, r.drag.mergeTargetId())
        for (x in 150 downTo 115 step 2) { r.drag.move(Offset(x.toFloat(), 50f), 8f); advanceTimeBy(8) }
        assertEquals(null, r.drag.mergeTargetId())
        r.drag.end()
        advanceTimeBy(1500)
        assertTrue("${r.layout.pages[0].items}", !merged(r))
    }
}
