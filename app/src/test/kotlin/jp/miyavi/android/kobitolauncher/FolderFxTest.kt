package jp.miyavi.android.kobitolauncher

import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import jp.miyavi.android.kobitolauncher.core.designsystem.DRAG_LIFT_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FOLDER_TARGET_SCALE
import jp.miyavi.android.kobitolauncher.core.designsystem.FolderSlots
import jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics
import jp.miyavi.android.kobitolauncher.core.model.AppItem
import jp.miyavi.android.kobitolauncher.core.model.AppKey
import jp.miyavi.android.kobitolauncher.core.model.Cell
import jp.miyavi.android.kobitolauncher.core.model.FolderItem
import jp.miyavi.android.kobitolauncher.core.model.HomeItem
import jp.miyavi.android.kobitolauncher.core.model.HomeLayout
import jp.miyavi.android.kobitolauncher.core.model.Page
import jp.miyavi.android.kobitolauncher.feature.home.DragController
import jp.miyavi.android.kobitolauncher.feature.home.DragOrigin
import jp.miyavi.android.kobitolauncher.feature.home.DropRules
import jp.miyavi.android.kobitolauncher.feature.home.FolderFx
import jp.miyavi.android.kobitolauncher.feature.home.HomeGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** フォルダの出入りの動き（生まれる・入る・出る・置き直す）を、実際の [DragController] と [FolderFx] で確かめる。1 マス 100px、アイコン 60px。 */
@RunWith(RobolectricTestRunner::class)
class FolderFxTest {
    private class Rig(private val test: TestScope, items: List<HomeItem>) {
        private val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { delay(8); return onFrame(test.currentTime * 1_000_000) }
        }
        private val scope = CoroutineScope(test.backgroundScope.coroutineContext + clock)
        private fun <T> fast() = spring<T>(dampingRatio = 0.6f, stiffness = 800f)
        private fun <T> normal() = spring<T>(dampingRatio = 0.8f, stiffness = 380f)
        var layout = HomeLayout(pages = listOf(Page(1, items)), nextId = 50)
        /** 着いた瞬間のアイコンの真ん中と大きさ。 */
        var absorbedAt: Offset? = null
        var absorbedScale = 0f
        var takenOut: Long? = null
        val geometry = HomeGeometry().apply {
            workspace = Rect(0f, 0f, 400f, 600f); dock = Rect(0f, 700f, 400f, 800f); cols = 4; rows = 6
            iconPx = 60f; dockIconPx = 60f; labelShift = 10f; largeFolderSlots = Rect(40f, 60f, 160f, 180f)
        }
        val drag: DragController = DragController(
            scope = scope, geometry = geometry, pager = PagerState { 2 }, haptics = { LauncherHaptics.None }, layout = { layout }, locked = { false },
            spatial = { normal() }, fastScale = { fast() }, fadeOut = { spring(1f, 3800f) }, animationsRemoved = { false },
            commit = { item, origin, target ->
                DropRules.apply(layout, item, origin, target, 4, 6)?.let { fx.onCommit(layout, it, item.id, origin, target); layout = it; true } ?: false
            },
            onLeaveFolder = {}, onAbsorb = { absorbedAt = icon(); absorbedScale = drag.scale.value; fx.gulp(folder()!!.id, FolderFx.GULP_IN) }, onTakeOut = { takenOut = it },
        )
        val fx: FolderFx = FolderFx(scope, drag, { normal() }, { fast() })
        fun folder() = layout.allItems().filterIsInstance<FolderItem>().firstOrNull()
        /** 今見えているアイコンの真ん中（箱の真ん中から、名前の分だけ上）。 */
        fun icon() = drag.offset.value + Offset(drag.visualSize.width / 2, drag.visualSize.height / 2 - geometry.labelShift * drag.scale.value)
        fun move(from: Offset, to: Offset, ms: Int = 160) { for (i in 1..ms / 8) { drag.move(from + (to - from) * (i * 8f / ms), 8f); test.advanceTimeBy(8) } }
    }
    private fun app(id: Long, x: Int, y: Int) = AppItem(id, AppKey("p$id", "c"), Cell(x, y))
    private fun near(a: Offset, b: Offset, d: Float) = assertTrue("$a と $b", (a - b).getDistance() < d)

    @Test fun iconBecomesFolderAroundHost() = runTest {
        val r = Rig(this, listOf(app(1, 0, 0), app(2, 1, 0)))
        r.drag.start(app(1, 0, 0), DragOrigin.Page(0, Cell(0, 0)), Rect(0f, 0f, 100f, 100f), Offset(50f, 50f)) {}
        r.move(Offset(50f, 50f), Offset(155f, 50f))
        advanceTimeBy(500)
        r.drag.end()
        val folder = r.folder()!!
        // 離した瞬間は、まだ相手のアイコンのまま（膨らんだ台の大きさ）。運んだアプリは中では見せない
        assertEquals(0f, r.fx.birthOf(folder.id)!!.value, 0.01f)
        assertEquals(FOLDER_TARGET_SCALE, r.fx.gulpOf(folder.id)!!.value, 0.01f)
        assertEquals(1L, r.fx.flying)
        while (r.absorbedAt == null && currentTime < 5_000) advanceTimeBy(8)
        // 中の 2 つ目の場所に、小さなアイコンの大きさで着く
        val centre = Offset(150f, 40f)
        near(centre + FolderSlots.offset(1, 2) * (60f * FOLDER_TARGET_SCALE), r.absorbedAt!!, 6f)
        assertEquals(FolderSlots.TILE * FOLDER_TARGET_SCALE, r.absorbedScale, 0.08f)
        advanceTimeBy(100)
        assertFalse(r.drag.isActive)
        advanceTimeBy(2_000)
        // 終わったら何も残さない
        assertNull(r.fx.birthOf(folder.id))
        assertNull(r.fx.gulpOf(folder.id))
    }

    @Test fun addingFliesIntoNextSlot() = runTest {
        for (inside in 2..3) {
            val f = FolderItem(9, "f", (0 until inside).map { app(10L + it, 0, 0) }, Cell(1, 0))
            val r = Rig(this, listOf(app(1, 0, 0), f))
            r.drag.start(app(1, 0, 0), DragOrigin.Page(0, Cell(0, 0)), Rect(0f, 0f, 100f, 100f), Offset(50f, 50f)) {}
            r.move(Offset(50f, 50f), Offset(150f, 50f))
            advanceTimeBy(500)
            r.drag.end()
            assertNull(r.fx.birthOf(9))
            val limit = currentTime + 3_000
            while (r.absorbedAt == null && currentTime < limit) advanceTimeBy(8)
            near(Offset(150f, 40f) + FolderSlots.offset(inside, inside + 1) * (60f * FOLDER_TARGET_SCALE), r.absorbedAt!!, 6f)
            advanceTimeBy(8)
            assertNotNull(r.fx.gulpOf(9))
            advanceTimeBy(2_000)
        }
    }

    @Test fun takingOutPopsAndRestClosesUp() = runTest {
        val large = FolderItem(9, "f", listOf(app(1, 0, 0), app(11, 0, 0), app(12, 0, 0)), Cell(0, 0), large = true)
        val r = Rig(this, listOf(large))
        // 大のフォルダの 1 つ目（48px のアイコン）を持ち上げる: 見えている大きさから始まり、ホームの 1 マスの箱になる
        val from = Offset(70f, 90f)
        r.drag.start(app(1, 0, 0), DragOrigin.Folder(9), r.geometry.homeBox(from, 0.8f), from, fromScale = 0.8f, fromLabel = false) {}
        advanceTimeBy(1)
        near(from, r.icon(), 2f)
        assertNull(r.fx.takenFrom(9))
        r.drag.move(from + Offset(20f, 0f), 8f)
        assertNull("中で動かしている間は詰めない", r.fx.takenFrom(9))
        advanceTimeBy(400)
        var peak = 0f
        for (i in 1..40) { r.drag.move(from + Offset(20f + 5f * i, 5f * i), 8f); advanceTimeBy(8); peak = maxOf(peak, r.drag.scale.value) }
        assertEquals(9L, r.takenOut)
        assertEquals(1L, r.fx.takenFrom(9))
        assertTrue("弾み $peak", peak > DRAG_LIFT_SCALE + 0.03f)
    }

    @Test fun placingFromFolderLandsExactlyWithSquash() = runTest {
        val f = FolderItem(9, "f", listOf(app(1, 0, 0), app(2, 0, 0)), Cell(0, 0))
        val r = Rig(this, listOf(f))
        val from = Offset(50f, 40f)
        r.drag.start(app(1, 0, 0), DragOrigin.Folder(9), r.geometry.homeBox(from, 1f), from) {}
        r.move(from, Offset(255f, 345f), 320)
        advanceTimeBy(300)
        r.drag.end()
        // 残り 1 つになったフォルダは、中のアプリへほどける
        assertEquals(1f, r.fx.meltOf(2)!!.progress.value, 0.01f)
        var smallest = 9f
        var last = Offset.Zero
        val limit = currentTime + 3_000
        while (r.drag.isActive && currentTime < limit) { smallest = minOf(smallest, r.drag.scale.value); last = r.icon(); advanceTimeBy(8) }
        assertTrue("つぶれ $smallest", smallest < 0.97f)
        // 置いたセルのアイコンの場所にぴったり（絵が飛ばない）
        near(Offset(250f, 340f), last, 1.5f)
        assertEquals(Cell(2, 3), r.layout.pages[0].items.single { it.id == 1L }.cell)
        advanceTimeBy(2_000)
        assertNull(r.fx.meltOf(2))
    }
}
