package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import jp.miyavi.android.kobitolauncher.feature.home.SlideRow
import jp.miyavi.android.kobitolauncher.feature.home.SpringLaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** 小のフォルダの列の、形と選び方（specs/004-smart-folder）。1dp = 2px、画面は 800 × 1800px。 */
@RunWith(RobolectricTestRunner::class)
class SlideRowTest {
    private fun face(x: Float, y: Float) = Rect(x - 56f, y - 56f, x + 56f, y + 56f)
    private fun row(count: Int, x: Float = 100f, y: Float = 900f, rtl: Boolean = false) =
        SlideRow(SlideRow.Metrics(800f, 80f, face(x, y), 104f, 32f, 2f, rtl), List(count) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            .also { r -> r.cells.forEach { it.nameWidth = 120f } }

    /** 止まるまで進める。止まらなければ失敗。 */
    private fun SlideRow.settle(): Int { var n = 0; while (step(1 / 120f)) assertTrue("止まる", ++n < 600); return n }

    /** フォルダが端にあっても、列は画面の中。広がりきると、名前の並びも列の中に収まる。 */
    @Test fun staysOnScreen() {
        for (n in listOf(2, 3, 4, 5, 8, 12, 30)) for (x in listOf(90f, 400f, 710f)) for (y in listOf(140f, 900f, 1600f)) {
            val r = row(n, x, y)
            assertTrue("$n 個 x=$x", r.row.left >= 0f && r.row.right <= 800f)
            assertTrue("ふくらんでも上へはみ出さない", r.row.top - 60f >= 80f)
            if (y > 500f) assertTrue("指の上に浮く", r.row.bottom < y - 60f)
        }
        val r = row(5).apply { spread(Offset(100f, 900f)); settle() }
        r.move(Offset(400f, 900f), 900f); r.settle()
        assertTrue("5 個までは送らずに入る", r.cells.all { it.x - it.size / 2 >= r.row.left && it.x + it.size / 2 <= r.row.right })
    }

    /** 端から端まで滑らせると、全部を 1 つずつ通る。選んだものは、いつも列の中に見えている。 */
    @Test fun everyAppIsReachable() {
        for (n in listOf(2, 4, 7, 12, 40)) for (rtl in listOf(false, true)) {
            val r = row(n, 400f, rtl = rtl).apply { spread(Offset(400f, 900f)); settle() }
            val seen = LinkedHashSet<Int>()
            for (px in 0..800 step 2) {
                r.move(Offset(if (rtl) 800f - px else px.toFloat(), 900f), 900f); r.step(1 / 120f); seen += r.selected
            }
            assertEquals("$n 個 rtl=$rtl", (0 until n).toList(), seen.toList())
            for (x in listOf(5f, 300f, 640f, 795f)) {
                r.move(Offset(x, 900f), 900f); r.settle()
                val c = r.cells[r.selected]
                assertTrue("$n 個 x=$x: ${c.x}", c.x - c.size / 2 >= r.row.left - 1f && c.x + c.size / 2 <= r.row.right + 1f)
            }
        }
    }

    /** 列から外れると選択が消え、戻せばまた選べる。大きく引き出したら持ち上がる。横へは、どれだけ動かしても外れない。 */
    @Test fun leavingCancelsThenLifts() {
        val r = row(4).apply { spread(Offset(100f, 900f)); settle() }
        r.move(Offset(300f, 900f), 900f); assertTrue(r.selected >= 0); assertFalse(r.out)
        r.move(Offset(300f, 985f), 900f); assertFalse("少し下がっただけなら選べる", r.out)
        r.move(Offset(300f, 1010f), 900f); assertTrue(r.out); assertEquals(-1, r.selected); assertTrue(r.away in 0.01f..0.99f)
        r.move(Offset(300f, 900f), 900f); assertFalse(r.out); assertTrue(r.selected >= 0)
        r.move(Offset(300f, 1140f), 900f); assertEquals(1f, r.away, 0f)
        r.move(Offset(300f, r.row.center.y), 900f); assertFalse("列の上まで指を上げても選べる", r.out)
        r.move(Offset(300f, r.row.top - 40f), 900f); assertTrue(r.out)
        r.move(Offset(300f, r.row.top - 130f), 900f); assertEquals(1f, r.away, 0f)
        for (x in listOf(-50f, 0f, 799f, 900f)) { r.move(Offset(x, 900f), 900f); assertFalse(r.out) }
    }

    /** 戻ると、始めと同じ絵の場所・大きさになる。途中でつかみ直しても、絵が飛ばない。 */
    @Test fun foldsBackWithoutJumps() {
        val r = row(7)
        r.spread(Offset(100f, 900f)); r.step(0f)
        val start = r.cells.map { Triple(it.x, it.y, it.size) }
        var before = start
        fun walk(frames: Int) = repeat(frames) {
            r.step(1 / 120f)
            val now = r.cells.map { Triple(it.x, it.y, it.size) }
            now.zip(before).forEach { (a, b) -> assertTrue("1 コマで飛んだ ${a.first - b.first}", abs(a.first - b.first) < 90f && abs(a.second - b.second) < 60f) }
            before = now
        }
        walk(9); r.fold(); walk(6); r.spread(Offset(100f, 900f)); walk(12)
        r.move(Offset(500f, 900f), 900f); walk(30); r.fold(); walk(200)
        assertTrue(r.folded)
        r.cells.map { Triple(it.x, it.y, it.size) }.zip(start).forEach { (a, b) -> assertEquals(b.first, a.first, 1.5f); assertEquals(b.second, a.second, 1.5f); assertEquals(b.third, a.third, 1.5f) }
    }

    /** 開いたままの列は、押したものを選ぶ。送れる列でも、そこから両端まで届く。 */
    @Test fun touchingAgainPicksWhatIsUnderTheFinger() {
        val r = row(12, 400f).apply { spread(Offset(400f, 900f)); stay(); settle() }
        val i = r.cells.indices.first { r.cells[it].x in 500f..620f }
        assertTrue(r.touch(Offset(r.cells[i].x, r.row.center.y)))
        assertEquals(i, r.selected)
        r.move(Offset(2f, r.row.center.y), r.row.center.y); assertEquals(0, r.selected)
        r.move(Offset(798f, r.row.center.y), r.row.center.y); assertEquals(11, r.selected)
        assertFalse("列の外", r.touch(Offset(400f, 1300f)))
    }

    /** 中のアプリが減っても、残りは今の場所から詰まり、選んでいたものが消えたら選択も消える。 */
    @Test fun keepsGoingWhenAnAppDisappears() {
        val r = row(4).apply { spread(Offset(100f, 900f)); settle(); move(Offset(560f, 900f), 900f); settle() }
        val gone = r.selected
        val left = r.cells.map { it.id }.filterIndexed { i, _ -> i != gone }
        r.sync(left)
        assertEquals(-1, r.selected); assertEquals(left, r.cells.map { it.id })
        r.settle()
        val p = Path(); r.outline(p)
        assertTrue(p.getBounds().width in r.row.width - 2f..r.row.width + 2f)
    }

    /** ふくらみは、アイコンの形をそのまま外へ広げた輪郭。丸なら丸く、四角なら上が平らで角が丸い。 */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun swellFollowsTheIconShape() {
        for (round in listOf(0.5f, 0.28f)) {
            val r = SlideRow(SlideRow.Metrics(800f, 80f, face(400f, 900f), 104f, 32f, 2f, false, round), List(5) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            r.spread(Offset(400f, 900f)); r.settle(); r.move(Offset(400f, 900f), 900f); r.settle()
            val c = r.cells[r.selected]
            val p = Path().also(r::outline)
            val m = android.graphics.PathMeasure(p.asAndroidPath(), false)
            val at = FloatArray(2); val half = c.size / 2 + 18f; val corner = c.size * round + 18f
            var checked = 0
            for (i in 0..4000) {
                assertTrue(m.getPosTan(m.length * i / 4000f, at, null))
                val dx = abs(at[0] - c.x); val dy = c.y - at[1]
                // 板と溶け合う幅（24dp）より上
                if (dy <= 0f || at[1] > r.row.top - 49f) continue
                val over = (dx - (half - corner)).coerceAtLeast(0f)
                assertEquals("round=$round dx=$dx", corner, kotlin.math.hypot(over, dy - (half - corner)), 1.5f); checked++
            }
            assertTrue("$checked", checked > 20)
        }
    }

    /** 輪郭はどこも折れない。端のアプリで板の角とふくらみが重なっても、選び替える途中でも。 */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun outlineHasNoCorners() {
        for (round in listOf(0.5f, 0.28f)) for (n in listOf(2, 5, 12)) {
            val r = SlideRow(SlideRow.Metrics(800f, 80f, face(400f, 900f), 104f, 32f, 2f, false, round), List(n) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            r.spread(Offset(400f, 900f)); r.settle()
            for (x in listOf(5f, 400f, 795f)) {
                r.move(Offset(x, 900f), 900f)
                var frame = 0
                do {
                    val live = r.step(1 / 120f)
                    if (frame++ % 6 != 0 && live) continue
                    val p = Path().also(r::outline)
                    val m = android.graphics.PathMeasure(p.asAndroidPath(), false)
                    val b = p.getBounds()
                    assertTrue("画面の中 $b", b.left >= 0f && b.right <= 800f)
                    // 8dp ごとの向きの変わり方
                    val at = FloatArray(2); val pts = generateSequence(0f) { it + 8f }.takeWhile { it < m.length }.map { m.getPosTan(it, at, null); Offset(at[0], at[1]) }.toList()
                    for (i in pts.indices) {
                        val a = pts[i]; val o = pts[(i + 1) % pts.size]; val e = pts[(i + 2) % pts.size]
                        val u = o - a; val v = e - o
                        if (u.getDistance() < 4f || v.getDistance() < 4f) continue
                        val turn = abs(kotlin.math.atan2(u.x * v.y - u.y * v.x, u.x * v.x + u.y * v.y))
                        assertTrue("round=$round n=$n x=$x frame=$frame $o: $turn", turn < 0.62f)
                    }
                } while (live)
            }
        }
    }

    /** 選んだ所だけ、板の上の縁がふくらむ。 */
    @Test fun plateSwellsAtTheChosenOne() {
        val r = row(5, 400f).apply { spread(Offset(400f, 900f)); settle() }
        val p = Path()
        r.outline(p); assertEquals(r.row.top, p.getBounds().top, 1f)
        r.move(Offset(400f, 900f), 900f); r.settle()
        r.outline(p); assertEquals(r.row.top - 60f, p.getBounds().top, 1f)
        assertTrue("選んだものは大きい", r.cells[r.selected].size > r.cells.first().size * 1.1f)
    }
}

/** 列の指の扱い（[FolderSlide]）: 戻る途中のつかみ直し、別のフォルダ、開く・持ち上げる。 */
@RunWith(RobolectricTestRunner::class)
class FolderSlideTest {
    private class Rig(test: kotlinx.coroutines.test.TestScope, locked: Boolean = false) {
        private val clock = object : androidx.compose.runtime.MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.delay(8); return onFrame(test.testScheduler.currentTime * 1_000_000) }
        }
        val opened = mutableListOf<Long>(); val landed = mutableListOf<Long>(); var lifted: Offset? = null; var carry: Pair<Offset, Float>? = null
        private fun folder(id: Long) = jp.miyavi.android.kobitolauncher.core.model.FolderItem(
            id, "f$id", List(4) { jp.miyavi.android.kobitolauncher.core.model.AppItem(id * 10 + it, jp.miyavi.android.kobitolauncher.core.model.AppKey("p$it", "c"), jp.miyavi.android.kobitolauncher.core.model.Cell(0, 0)) },
            jp.miyavi.android.kobitolauncher.core.model.Cell(0, 0),
        )
        val slide = jp.miyavi.android.kobitolauncher.feature.home.FolderSlide(
            kotlinx.coroutines.CoroutineScope(test.backgroundScope.coroutineContext + clock), { jp.miyavi.android.kobitolauncher.core.designsystem.LauncherHaptics.None }, { false },
            folderOf = ::folder, canLift = { !locked }, onLaunch = { leaf, _ -> opened += leaf.id; false }, onLift = { _, at -> lifted = at; carry = at to 1.1f }, carried = { carry }, onLanded = { landed += it },
        )
        fun hold(id: Long, x: Float) {
            val face = Rect(x - 56f, 844f, x + 56f, 956f)
            slide.start(id, jp.miyavi.android.kobitolauncher.feature.home.DragOrigin.Dock(0), face, face, Offset(x, 900f)) {
                SlideRow(SlideRow.Metrics(800f, 80f, face, 104f, 32f, 2f, false), folder(id).contents.map { it.id }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            }
        }
    }
    private fun kotlinx.coroutines.test.TestScope.wait(ms: Long) = testScheduler.advanceTimeBy(ms)

    @Test fun picksOpensAndLands() = kotlinx.coroutines.test.runTest {
        val r = Rig(this)
        r.hold(1, 100f); wait(400); r.slide.move(Offset(5f, 900f), 16f); r.slide.release()
        assertEquals(listOf(10L), r.opened); wait(1500)
        assertEquals("戻って片付く", listOf(1L), r.landed); assertEquals(null, r.slide.session)
    }

    /** 残った列は時間で閉じる。戻る途中に別のフォルダを長押ししても、そちらがちゃんと広がる。 */
    @Test fun staysThenFoldsAndAnotherCanStart() = kotlinx.coroutines.test.runTest {
        val r = Rig(this)
        r.hold(1, 100f); wait(400); r.slide.release(); assertTrue(r.slide.staying)
        wait(2700); assertFalse(r.slide.staying); assertTrue(r.opened.isEmpty())
        val back = r.slide.session!!.row.progress
        r.hold(2, 700f); wait(600)
        assertTrue("$back", back > 0f); assertEquals(2L, r.slide.folderId); assertTrue(r.slide.session!!.row.progress > 0.95f)
        // 同じフォルダなら、今の形から続ける
        r.slide.move(Offset(700f, 1020f), 16f); r.slide.release(); wait(40)
        val row = r.slide.session!!.row; r.hold(2, 700f); assertTrue(row === r.slide.session!!.row)
    }

    @Test fun liftsWhenPulledFarUnlessLocked() = kotlinx.coroutines.test.runTest {
        val r = Rig(this)
        r.hold(1, 100f); wait(400); r.slide.move(Offset(100f, 1000f), 16f); assertEquals(null, r.lifted)
        r.slide.move(Offset(100f, 1200f), 16f); assertEquals(Offset(100f, 1200f), r.lifted); assertFalse("指はドラッグへ渡す", r.slide.held)
        wait(1200); assertEquals("持ち上げた絵へ替わる", null, r.slide.session)
        val l = Rig(this, locked = true)
        l.hold(1, 100f); wait(400); l.slide.move(Offset(100f, 1300f), 16f); assertEquals(null, l.lifted)
        l.slide.release(); wait(1500); assertTrue(l.opened.isEmpty()); assertEquals(null, l.slide.session)
    }
}
