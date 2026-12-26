package jp.miyavi.android.kobitolauncher

import androidx.compose.runtime.MonotonicFrameClock
import jp.miyavi.android.kobitolauncher.feature.home.WallpaperTravel
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** ページの増減・開閉で、壁紙が行き過ぎたり逆へ飛んだりしない。 */
class WallpaperTravelTest {
    private var page = 0f
    private val seen = mutableListOf<Float>()

    private suspend fun WallpaperTravel.watch() {
        var t = 0L
        withContext(object : MonotonicFrameClock { override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { seen += at(); t += 16_000_000; return onFrame(t) } }) { settle(true) }
        seen += at()
    }
    private fun between(a: Float, b: Float) {
        assertEquals(a, seen.first(), 0.001f); assertEquals(b, seen.last(), 0.001f)
        assertTrue("行き過ぎない $seen", seen.all { it in minOf(a, b) - 0.02f..maxOf(a, b) + 0.02f })
    }

    @Test fun `5 ページの 4 枚目で開くと、行き過ぎずに寄る`() = runTest {
        page = 3f
        val t = WallpaperTravel({ page }, 4f, 4f, false)
        t.change(3f, 3f, true); seen += t.at()
        t.settle(true); seen += t.at()
        page = 2f; seen += t.at()
        t.release(); t.watch()
        between(0.75f, 2f / 3f)
    }

    @Test fun `閉じる側も同じ`() = runTest {
        page = 2f
        val t = WallpaperTravel({ page }, 3f, 3f, true)
        t.change(4f, 4f, false); seen += t.at()
        page = 3f; seen += t.at()
        t.release(); t.watch()
        between(2f / 3f, 0.75f)
    }

    /** 3 ページでは、開いても分母も最後のページも変わらないことがある。 */
    @Test fun `決まりの数が同じでも、開閉では止める`() = runTest {
        page = 0f
        val t = WallpaperTravel({ page }, 3f, 0f, false)
        t.change(3f, 0f, true)
        assertTrue(t.holding)
        t.release(); assertTrue(!t.holding); assertEquals(0f, t.at(), 0f)
    }

    @Test fun `最後のページが消えても動かない`() = runTest {
        page = 4f
        val t = WallpaperTravel({ page }, 4f, 4f, false)
        t.change(3f, 3f, false); seen += t.at()
        page = 3f; t.watch()
        between(1f, 1f)
    }
}
