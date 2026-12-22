package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.feature.home.StackRebuild
import org.junit.Assert.assertEquals
import org.junit.Test

/** スタックの中のウィジェットを作り直す時（編集の間は待つ）。 */
class StackRebuildTest {
    @Test fun deletingWhileEditingWaitsUntilClosed() {
        val r = StackRebuild(listOf(1, 2, 3))
        assertEquals(0, r.epoch(listOf(1, 2, 3), editing = true))
        // 編集中に 2 つ続けて変わっても作り直さない（先頭を消す・並べ替える場合も）
        assertEquals(0, r.epoch(listOf(2, 3), editing = true))
        assertEquals(0, r.epoch(listOf(3, 2), editing = true))
        // 閉じた回に 1 回だけ
        assertEquals(1, r.epoch(listOf(3, 2), editing = false))
        assertEquals(1, r.epoch(listOf(3, 2), editing = false))
    }

    @Test fun lastOneLeftIsRebuiltAtOnce() {
        // 1 つになるとその回に編集が終わる（残ったウィジェットが白くならないように作り直す）
        val r = StackRebuild(listOf(1, 2))
        assertEquals(1, r.epoch(listOf(1), editing = false))
    }

    @Test fun stackingMoreDoesNotRebuild() {
        val r = StackRebuild(listOf(1))
        assertEquals(0, r.epoch(listOf(1, 2), editing = false))
        assertEquals(0, r.epoch(listOf(1, 2, 3), editing = false))
    }
}
