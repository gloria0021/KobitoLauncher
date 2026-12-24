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

/** 小のフォルダを広げた面の、形と選び方（specs/004-smart-folder）。1dp = 2px、画面は 800 × 1800px。 */
@RunWith(RobolectricTestRunner::class)
class SlideRowTest {
    private fun face(x: Float, y: Float) = Rect(x - 56f, y - 56f, x + 56f, y + 56f)
    private fun row(count: Int, x: Float = 100f, y: Float = 900f, rtl: Boolean = false) =
        SlideRow(SlideRow.Metrics(800f, 80f, face(x, y), 104f, 32f, 2f, rtl), List(count) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))

    /** 止まるまで進める。止まらなければ失敗。 */
    private fun SlideRow.settle(): Int { var n = 0; while (step(1 / 120f)) assertTrue("止まる", ++n < 600); return n }

    /** 指を [x] まで、少しずつ動かす。 */
    private fun SlideRow.drag(from: Float, to: Float, y: Float = 900f, each: () -> Unit = {}) {
        val n = (abs(to - from) / 2f).toInt().coerceAtLeast(1)
        for (i in 1..n) { move(Offset(from + (to - from) * i / n, y), y); step(1 / 120f); each() }
    }

    /** フォルダが端にあっても、面もふくらみも画面の中。上に場所があれば、指の上に浮く。 */
    @Test fun staysOnScreen() {
        for (n in listOf(2, 3, 4, 5, 8, 12, 30)) for (x in listOf(90f, 400f, 710f)) for (y in listOf(140f, 900f, 1600f)) {
            val r = row(n, x, y)
            assertTrue("$n 個 x=$x", r.row.left >= 20f && r.row.right <= 780f)
            assertTrue("ふくらんでも上へはみ出さない", r.row.top - 52f >= 80f)
            if (y > 500f) assertTrue("指の上に浮く", r.row.bottom < y - 60f)
        }
    }

    /** 並びは 4 個まで 2 列、6 個まで 3 列、それより多ければ 4 列。上に入りきる段は全部見せる。 */
    @Test fun laysOutLikeTheFolder() {
        for ((n, columns) in listOf(2 to 2, 4 to 2, 5 to 3, 6 to 3, 7 to 4, 12 to 4, 30 to 4)) assertEquals("$n 個", columns, row(n).columns)
        val r = row(12, 400f).apply { spread(Offset(400f, 900f)); settle() }
        r.cells.forEachIndexed { i, c ->
            assertTrue("$i が面の中", c.x - c.size / 2 >= r.row.left && c.x + c.size / 2 <= r.row.right && c.y - c.size / 2 >= r.row.top && c.nameY + 16f <= r.row.bottom)
            if (i % 4 > 0) { assertEquals(r.cells[i - 1].y, c.y, 0.5f); assertTrue(c.x > r.cells[i - 1].x) }
            assertTrue("長い名前も面の中", r.keep(c.nameX, 248f).let { it - 124f >= r.row.left && it + 124f <= r.row.right })
            if (i >= 4) assertTrue("名前と重ならない", c.y - c.size / 2 > r.cells[i - 4].nameY + 12f)
        }
    }

    /** 1 つ進む指の長さは、マスターが選んだ「小幅（中）」（モック kobitolauncher-folder-reach/width.html）。 */
    @Test fun strideIsTheChosenOne() {
        // dp。12 個で 2.9mm、7 個で 4.9mm、4 個で 6.7mm
        for ((n, dp) in listOf(12 to 18.1f, 7 to 30.7f, 4 to 42.3f)) assertEquals("$n 個", dp, row(n).stride / 2f, 0.1f)
    }

    /** どこにあるフォルダからでも、横へ動かすだけで全部を 1 つずつ通る。選んだものは、いつも面の中に見えている。 */
    @Test fun everyAppIsReachable() {
        for (n in listOf(2, 4, 7, 12, 20, 40)) for (x in listOf(90f, 280f, 520f, 710f)) for (y in listOf(300f, 900f)) for (rtl in listOf(false, true)) {
            val r = row(n, x, y, rtl).apply { spread(Offset(x, y)); settle() }
            val from = if (rtl) 780f else 20f; val to = 800f - from
            r.drag(x, from, y)
            assertEquals("$n 個 x=$x rtl=$rtl", 0, r.selected)
            val seen = mutableListOf(0)
            r.drag(from, to, y) { if (seen.last() != r.selected) seen += r.selected }
            assertEquals("$n 個 x=$x rtl=$rtl", (0 until n).toList(), seen)
            for (i in listOf(to, 400f, from)) {
                r.drag(400f, i, y); r.settle()
                val c = r.cells[r.selected]
                val cx = if (rtl) 800f - c.x else c.x
                assertTrue("$n 個 ${r.selected}: $cx ${c.y} ${r.row}", cx - c.size / 2 >= r.row.left - 1f && cx + c.size / 2 <= r.row.right + 1f && c.y - c.size / 2 >= r.row.top - 52f && c.nameY + 16f <= r.row.bottom + 1f)
                assertTrue("組んである", r.selected in r.visible())
            }
        }
    }

    /** 境目で指が震えても、行ったり来たりしない。端を越えて動かした分は、戻すときに待たせない。 */
    @Test fun doesNotFlickerAndTurnsBackAtOnce() {
        val r = row(12, 400f).apply { spread(Offset(400f, 900f)); settle() }
        val seen = mutableListOf<Int>()
        r.drag(400f, 400f + r.stride * 0.56f); seen += r.selected
        for (i in 0..20) { r.move(Offset(400f + r.stride * 0.5f + if (i % 2 == 0) 2f else -2f, 900f), 900f); seen += r.selected }
        assertEquals("$seen", 1, seen.drop(1).distinct().size)
        r.drag(400f, 795f); assertEquals(11, r.selected)
        r.drag(795f, 795f - r.stride * 1.2f); assertTrue("${r.selected}", r.selected <= 10)
    }

    /** 上か下へ外れると選択が消え、戻せばまた選べる。大きく引き出したら持ち上がる。横へは、どれだけ動かしても外れない。 */
    @Test fun leavingCancelsThenLifts() {
        val r = row(4).apply { spread(Offset(100f, 900f)); settle() }
        r.move(Offset(300f, 900f), 900f); assertTrue(r.selected >= 0); assertFalse(r.out)
        for (way in listOf(1f, -1f)) {
            r.move(Offset(300f, 900f + way * 100f), 900f); assertFalse("少しずれただけなら選べる", r.out)
            r.move(Offset(300f, 900f + way * 116f), 900f); assertTrue(r.out); assertEquals(-1, r.selected); assertTrue(r.away in 0.01f..0.99f)
            r.move(Offset(300f, 900f), 900f); assertFalse(r.out); assertTrue(r.selected >= 0)
            r.move(Offset(300f, 900f + way * 242f), 900f); assertEquals(1f, r.away, 0f)
        }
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

    /** 開いたままの面は、押したものを選び、そこから横へ続けられる。 */
    @Test fun touchingAgainPicksWhatIsUnderTheFinger() {
        val r = row(12, 400f).apply { spread(Offset(400f, 900f)); stay(); settle() }
        r.cells.indices.forEach { i ->
            val c = r.cells[i]
            assertTrue(r.touch(Offset(c.x, c.y))); assertEquals(i, r.selected)
            r.stay(); r.settle()
        }
        val c = r.cells[5]
        r.touch(Offset(c.x, c.y)); r.move(Offset(c.x + r.stride * 2, c.y), c.y); assertEquals(7, r.selected)
        assertFalse("面の外", r.touch(Offset(400f, 1300f)))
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
        assertTrue("${p.getBounds()} ${r.row}", p.getBounds().width in r.row.width - 2f..r.row.width + 8f)
    }

    /** ふくらみは、アイコンの形をそのまま外へ広げた輪郭。丸なら丸く、四角なら上が平らで角が丸い。 */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun swellFollowsTheIconShape() {
        for (round in listOf(0.5f, 0.28f)) {
            val r = SlideRow(SlideRow.Metrics(800f, 80f, face(400f, 900f), 104f, 32f, 2f, false, round), List(5) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            r.spread(Offset(400f, 900f)); r.settle(); r.move(Offset(400f, 900f), 900f); r.settle()
            val c = r.cells[r.selected]; assertTrue("一番上の段", r.selected < 3)
            val p = Path().also(r::outline)
            val m = android.graphics.PathMeasure(p.asAndroidPath(), false)
            val at = FloatArray(2); val half = c.size / 2 + 18f; val corner = c.size * round + 18f
            var checked = 0
            for (i in 0..4000) {
                assertTrue(m.getPosTan(m.length * i / 4000f, at, null))
                val dx = abs(at[0] - c.x); val dy = c.y - at[1]
                // 板と溶け合う幅（24dp）より上
                if (dy <= 0f || at[1] > r.row.top - 49f || dx > dy) continue
                val over = (dx - (half - corner)).coerceAtLeast(0f)
                assertEquals("round=$round dx=$dx", corner, kotlin.math.hypot(over, dy - (half - corner)), 1.5f); checked++
            }
            assertTrue("$checked", checked > 20)
        }
    }

    /** 輪郭はどこも折れない。端のアプリで板の角とふくらみが重なっても、選び替える途中でも。 */
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun outlineHasNoCorners() {
        for (round in listOf(0.5f, 0.28f)) for (n in listOf(2, 5, 7, 12, 20)) {
            val r = SlideRow(SlideRow.Metrics(800f, 80f, face(400f, 900f), 104f, 32f, 2f, false, round), List(n) { it + 1L }, SlideRow.Laws(SpringLaw(800f, 0.6f), SpringLaw(380f, 0.8f)))
            r.spread(Offset(400f, 900f)); r.settle()
            for (x in listOf(5f, 400f, 795f)) {
                r.drag(if (x == 400f) 5f else 400f, x)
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

    /** 選んだ所だけ、板の上の縁がふくらむ。一番上の段でなければ、上の縁は動かない。 */
    @Test fun plateSwellsAtTheChosenOne() {
        val r = row(12, 400f).apply { spread(Offset(400f, 900f)); settle() }
        val p = Path()
        r.outline(p); assertEquals(r.row.top, p.getBounds().top, 1f)
        r.drag(400f, 40f); r.settle(); assertEquals(0, r.selected)
        r.outline(p); assertEquals(r.row.top - 52f, p.getBounds().top, 1f)
        assertTrue("選んだものは大きい", r.cells[0].size > r.cells[1].size * 1.1f); assertEquals(1f, r.focus, 0.01f)
        r.drag(40f, 40f + r.stride * 5); r.settle(); assertTrue(r.selected in 4..7)
        r.outline(p); assertEquals(r.row.top, p.getBounds().top, 1f)
    }
}

/** 面の指の扱い（[FolderSlide]）: 戻る途中のつかみ直し、別のフォルダ、開く・持ち上げる。 */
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
