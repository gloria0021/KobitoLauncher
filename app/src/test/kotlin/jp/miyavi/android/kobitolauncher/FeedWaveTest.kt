package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.feature.feed.FeedWave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** フィードとホームが段ごとに入れ替わる波。 */
class FeedWaveTest {
    private fun FeedWave.run(progress: Float, frames: Int): Int {
        repeat(frames) { if (step(1f / 120f, progress)) return it + 1 }
        return frames
    }

    @Test fun rowUnderTheFingerLeads() {
        val w = FeedWave().apply { grab(0.8f, resting = true) }
        w.run(0.4f, 5)
        assertEquals(0.4f, w.at(0.8f, 0.4f), 0.0001f)
        assertTrue(w.at(0.5f, 0.4f) < 0.4f)
        assertTrue(w.at(0.1f, 0.4f) < w.at(0.5f, 0.4f))
    }

    @Test fun everyRowArrivesAndRests() {
        val w = FeedWave().apply { grab(0.2f, resting = true) }
        assertTrue("1 秒以内に落ち着く", w.run(1f, 240) < 120)
        for (i in 0..10) assertEquals(1f, w.at(i / 10f, 1f), 0.001f)
        assertTrue(w.run(0f, 240) < 120)
        for (i in 0..10) assertEquals(0f, w.at(i / 10f, 0f), 0.001f)
    }

    /** 離れた段だけが、いつまでも残らない（ぬるっと重く見えた。マスター指摘 2026-12-27）。 */
    @Test fun farRowsDoNotLinger() {
        val w = FeedWave().apply { grab(0.1f, resting = true) }
        w.run(1f, 27) // 約 0.22 秒
        for (i in 0..10) assertEquals(1f, w.at(i / 10f, 1f), 0.02f)
    }

    /** 動いている途中で別の高さをつかんでも、段は飛ばない。 */
    @Test fun grabbingElsewhereDoesNotJump() {
        val w = FeedWave().apply { grab(0.1f, resting = true) }
        w.run(0.5f, 6)
        val before = List(21) { w.at(it / 20f, 0.5f) }
        w.grab(0.9f, resting = false)
        for (i in 0..20) assertEquals(before[i], w.at(i / 20f, 0.5f), 0.0001f)
        w.run(0.5f, 240)
        assertEquals(0.5f, w.at(0.9f, 0.5f), 0.0001f)
    }
}
