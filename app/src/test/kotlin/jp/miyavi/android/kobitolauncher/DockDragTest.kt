package jp.miyavi.android.kobitolauncher

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.feature.home.DragAction
import jp.miyavi.android.kobitolauncher.feature.home.DragController
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.DropRules
import jp.miyavi.android.kobitolauncher.feature.home.DropTarget
import jp.miyavi.android.kobitolauncher.feature.home.HomeGeometry
import jp.miyavi.android.kobitolauncher.feature.home.PinGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** ドックの中のドラッグ（隣へ運ぶと入れ替え、真ん中で止めるとフォルダ）を、実際の [DragController] で確かめる。 */
@RunWith(RobolectricTestRunner::class)
class DockDragTest {
    private fun app(id: Long) = AppItem(id, AppKey("p$id", "c"))
    /** ドックは 4 枠、1 枠 100px（0〜400、y 1000〜1100）。 */
    private fun slot(i: Int) = Rect(Offset(i * 100f, 1000f), Size(100f, 100f))
    private fun center(i: Int) = slot(i).center

    private class Rig(test: TestScope, removed: Boolean = false) {
        private val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { delay(8); return onFrame(test.currentTime * 1_000_000) }
        }
        var layout = HomeLayout(dock = listOf(AppItem(5, AppKey("p5", "c")), AppItem(6, AppKey("p6", "c")), AppItem(7, AppKey("p7", "c")), null), nextId = 20)
        /** 本物と同じくばねで動かす（途中の様子を確かめる）。 */
        private fun <T> spec() = androidx.compose.animation.core.spring<T>(dampingRatio = 0.6f, stiffness = 800f)
        var committed: DropTarget? = null
        val geometry = HomeGeometry().apply { dock = Rect(0f, 1000f, 400f, 1100f); workspace = Rect(0f, 0f, 400f, 900f) }
        val drag = DragController(
            scope = CoroutineScope(test.backgroundScope.coroutineContext + clock),
            geometry = geometry, pager = PagerState { 1 }, haptics = { LauncherHaptics.None }, layout = { layout }, locked = { false },
            spatial = { spec() }, fastScale = { spec() }, fadeOut = { spec() }, animationsRemoved = { removed },
            commit = { item, origin, target ->
                committed = target
                if (target is DropTarget.Action) true else DropRules.apply(layout, item, origin, target, 4, 6)?.let { layout = it; true } ?: false
            },
            onLeaveFolder = {},
        )
    }

    private fun Rig.lift() {
        drag.start(app(5), DragOrigin.Dock(0), slot(0), center(0)) {}
        drag.move(center(0) + Offset(20f, 0f), 8f)
    }

    @Test fun quickDropOnNeighbourSwaps() = runTest {
        val r = Rig(this)
        r.lift()
        // 隣の真ん中へ素早く運んで、すぐ離す
        r.drag.move(center(1), 8f)
        r.drag.end()
        advanceTimeBy(100)
        assertEquals(DropTarget.DockSlot(1), r.committed)
        assertEquals(listOf(6L, 5L, 7L), r.layout.dock.take(3).map { it!!.id })
    }

    /** 端末に指を取り上げられた・ホームが隠れた: 候補があっても、待っている候補があっても、どこにも置かない。 */
    @Test fun takenAwayFingerPlacesNothing() = runTest {
        for (wait in listOf(0L, 200L, 1_000L)) {
            val r = Rig(this)
            r.lift(); r.drag.move(center(1) + Offset(35f, 0f), 8f); advanceTimeBy(wait)
            r.drag.cancel(); advanceTimeBy(2_000)
            assertNull(r.committed); assertEquals(listOf(5L, 6L, 7L), r.layout.dock.take(3).map { it!!.id })
            assertEquals("片付く", false, r.drag.isActive)
        }
    }

    /** 引き出して持ち上げたフォルダは、その場で離しても、そこに置ける（もう一度動かすのを待たない）。 */
    @Test fun liftedByPullingIsAlreadyMoving() = runTest {
        val r = Rig(this)
        r.drag.start(app(5), DragOrigin.Dock(0), slot(0), center(0)) {}
        r.drag.move(center(0), 0f); assertEquals(false, r.drag.pending)
        r.drag.move(center(1), 8f); r.drag.end(); advanceTimeBy(100)
        assertEquals(DropTarget.DockSlot(1), r.committed)
    }

    @Test fun neighbourMakesRoomBeforeRelease() = runTest {
        val r = Rig(this)
        r.lift()
        assertNull(r.drag.dockShift())
        // 手前側では、長く止まってもずれない
        r.drag.move(center(1) - Offset(35f, 0f), 8f)
        advanceTimeBy(3_000)
        assertNull(r.drag.dockShift())
        // 真ん中を通り過ぎると、相手が元の場所へずれる
        r.drag.move(center(1) + Offset(35f, 0f), 8f)
        advanceTimeBy(200)
        assertEquals(6L to 0, r.drag.dockShift())
        // もう 1 つ隣へ行くと、前の相手は元へ戻る
        r.drag.move(center(2) - Offset(35f, 0f), 8f)
        assertNull(r.drag.dockShift())
        r.drag.move(center(2) + Offset(35f, 0f), 8f)
        advanceTimeBy(200)
        assertEquals(7L to 0, r.drag.dockShift())
    }

    @Test fun holdingOnCentreMakesFolder() = runTest {
        val r = Rig(this)
        r.lift()
        r.drag.move(center(1), 8f)
        advanceTimeBy(200)
        // 指が少しぶれても待ち直さない
        r.drag.move(center(1) + Offset(3f, 0f), 8f)
        advanceTimeBy(200)
        assertEquals(6L, r.drag.mergeTargetId())
        r.drag.end()
        advanceTimeBy(100)
        assertTrue(r.committed is DropTarget.Merge)
    }

    @Test fun mergesAtAnySpeedInDock() = runTest {
        for (t in listOf(160L, 640L, 1200L, 2000L, 5000L, 12000L)) {
            val r = Rig(this)
            r.lift()
            val steps = (t / 8).toInt()
            for (i in 1..steps) { r.drag.move(center(0) + (center(1) - center(0)) * (i.toFloat() / steps), 8f); advanceTimeBy(8) }
            advanceTimeBy(500)
            r.drag.end()
            advanceTimeBy(1500)
            assertTrue("t=$t ${r.committed}", r.committed is DropTarget.Merge)
        }
    }

    @Test fun canMergeWithShiftedNeighbour() = runTest {
        // 入れ替わって元の場所へずれた相手を追いかけて重ねる。見えている場所（0 番）でフォルダになる
        val r = Rig(this)
        r.lift()
        r.drag.move(center(1) + Offset(35f, 0f), 8f)
        advanceTimeBy(300)
        assertEquals(6L to 0, r.drag.dockShift())
        for (x in 185 downTo 50 step 5) { r.drag.move(Offset(x.toFloat(), 1050f), 8f); advanceTimeBy(16) }
        advanceTimeBy(500)
        assertEquals(6L, r.drag.mergeTargetId())
        assertEquals(6L to 0, r.drag.dockShift())
        r.drag.end()
        advanceTimeBy(1500)
        assertTrue(r.layout.dock[0] is jp.miyavi.android.kobitolauncher.core.model.FolderItem)
        assertNull(r.layout.dock[1])
    }

    @Test fun returningToOwnSlotKeepsOrder() = runTest {
        val r = Rig(this)
        r.lift()
        r.drag.move(center(1) - Offset(35f, 0f), 8f)
        advanceTimeBy(200)
        // 元の場所へ戻してすぐ離せば、並びは元のまま
        r.drag.move(center(0), 8f)
        r.drag.end()
        advanceTimeBy(100)
        assertEquals(listOf(5L, 6L, 7L), r.layout.dock.take(3).map { it!!.id })
    }

    private fun Rig.unpin() {
        geometry.pins = PinGeometry("k", fromIndex = 0, count = 3, columns = 4, from = Rect(Offset(0f, 300f), Size(100f, 100f)))
        geometry.actionTargets = mapOf(DragAction.Pin to Rect(0f, 0f, 100f, 80f))
        drag.start(app(5), DragOrigin.Drawer, geometry.pins!!.from, Offset(50f, 350f)) {}
        drag.move(Offset(50f, 40f), 8f)
        drag.end()
    }

    @Test fun unpinPopsInPinnedAreaThenVanishes() = runTest {
        val r = Rig(this)
        r.unpin()
        assertTrue(r.drag.warping)
        var peak = 0f
        var atPeak = Offset.Zero
        var smallest = Float.MAX_VALUE
        // 消えるまでは外さない。段の元の場所で膨らんでから縮む
        while (r.committed == null && currentTime < 3_000) {
            advanceTimeBy(8)
            if (r.committed == null) {
                val s = r.drag.scale.value
                if (s > peak) { peak = s; atPeak = r.drag.offset.value }
                smallest = minOf(smallest, s)
            }
        }
        assertEquals(DropTarget.Action(DragAction.Pin), r.committed)
        assertTrue("膨らみ $peak", peak >= DragController.WARP_POP)
        assertTrue("場所 $atPeak", (atPeak - Offset(0f, 300f)).getDistance() < 30f)
        assertTrue("縮み $smallest", smallest < 0.1f)
        assertTrue("長さ $currentTime", currentTime < 900)
        advanceTimeBy(50)
        assertFalse(r.drag.isActive)
        assertFalse(r.drag.warping)
    }

    @Test fun unpinIsImmediateWithoutAnimations() = runTest {
        val r = Rig(this, removed = true)
        r.unpin()
        assertEquals(DropTarget.Action(DragAction.Pin), r.committed)
        assertFalse(r.drag.warping)
    }
}
