package jp.miyavi.android.kobitolauncher

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import jp.miyavi.android.kobitolauncher.feature.feed.FeedFolds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 読んだ記事が消える・戻る動きの後始末（specs/002-original-feed FR-046b）。 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FeedFoldTest {
    private fun TestScope.folds(): FeedFolds {
        val test = this
        val clock = object : MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { delay(8); return onFrame(test.testScheduler.currentTime * 1_000_000) }
        }
        return FeedFolds(CoroutineScope(backgroundScope.coroutineContext + clock))
    }
    private fun TestScope.wait(ms: Long) = repeat((ms / 8).toInt()) { Snapshot.sendApplyNotifications(); testScheduler.advanceTimeBy(8); testScheduler.runCurrent() }

    /** 縮みきったら、設定が変わるのを待って一覧から抜ける。 */
    @Test fun leavesWhenShut() = runTest {
        val f = folds(); val hides = mutableStateOf(false)
        f.shut(listOf("a")) { snapshotFlow { hides.value }.first { it } }
        wait(1500); assertTrue("設定が変わるまでは残す", f.leaves("a"))
        hides.value = true; wait(50); assertFalse(f.busy)
    }

    /** 縮んでいる途中で戻した。戻す相手に入っていない（画面の外へ出た）ものも、縮んだまま残らない。 */
    @Test fun nothingStaysShutAfterTurningBack() = runTest {
        val f = folds(); val hides = mutableStateOf(true)
        f.shut(listOf("a", "b")) { snapshotFlow { hides.value }.first { it } }
        wait(80); hides.value = false
        f.open(listOf("b")); assertFalse("画面の外のものは、すぐ元の大きさ", f.leaves("a"))
        wait(2000); assertEquals(emptySet<String>(), f.ids)
    }
}
