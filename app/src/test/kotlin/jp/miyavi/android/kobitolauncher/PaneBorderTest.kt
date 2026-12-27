package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.designsystem.paneBorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** アプリ一覧・フィード・カレンダーを、軽い力で開く・閉じる境（AGENTS.md 2.8）。 */
class PaneBorderTest {
    private fun opens(start: Float, opened: Boolean, end: Float) = end >= paneBorder(start, opened)

    @Test fun opensAndClosesAfterALittle() {
        assertEquals(0.06f, paneBorder(0f, false), 1e-4f)
        assertEquals(0.94f, paneBorder(1f, true), 1e-4f)
        assertFalse(opens(0f, false, 0.05f)); assertTrue(opens(0f, false, 0.07f))
        assertTrue(opens(1f, true, 0.95f)); assertFalse(opens(1f, true, 0.93f))
    }

    /** 動いている途中でつかんで、そのまま離したら、元の行き先へ続く。 */
    @Test fun keepsGoingWhenCaughtHalfway() {
        for (at in listOf(0.3f, 0.5f, 0.7f)) { assertTrue(opens(at, true, at)); assertFalse(opens(at, false, at)) }
        assertFalse(opens(0.5f, true, 0.25f)); assertTrue(opens(0.5f, false, 0.75f))
    }

    /** どこでつかんでも、開くことも閉じることもできる。 */
    @Test fun bothSidesStayReachable() {
        for (i in 0..20) for (opened in listOf(true, false)) { assertTrue(opens(i / 20f, opened, 1f)); assertFalse(opens(i / 20f, opened, 0f)) }
    }
}
