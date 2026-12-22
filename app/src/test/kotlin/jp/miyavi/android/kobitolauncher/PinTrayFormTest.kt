package jp.miyavi.android.kobitolauncher

import androidx.compose.ui.geometry.Rect
import jp.miyavi.android.kobitolauncher.feature.drawer.trayForm
import jp.miyavi.android.kobitolauncher.feature.drawer.trayMorph
import org.junit.Assert.assertEquals
import org.junit.Test

/** ピン留めの棚の形（top = 上の段までの行、bottom = 一番下の行、right = 最後の段の列）。 */
class PinTrayFormTest {
    @Test fun formFollowsCount() {
        assertEquals(Rect(0f, 0f, 3f, 1f), trayForm(3, 4))
        assertEquals(Rect(0f, 1f, 3f, 2f), trayForm(7, 4))
        assertEquals(Rect(0f, 1f, 4f, 2f), trayForm(8, 4))
        assertEquals(Rect(0f, 2f, 1f, 3f), trayForm(9, 4))
    }

    @Test fun sameRowGrowsSideways() {
        val (a, b) = trayMorph(trayForm(7, 4), trayForm(8, 4), 4)
        assertEquals(trayForm(7, 4), a)
        assertEquals(trayForm(8, 4), b)
    }

    @Test fun newRowGrowsDownFromFullTray() {
        // 8 → 9: 満ちた 2 段から、1 列ぶんの段が下へ生える（段差が横へ走らない）
        val (a, b) = trayMorph(trayForm(8, 4), trayForm(9, 4), 4)
        assertEquals(Rect(0f, 2f, 1f, 2f), a)
        assertEquals(trayForm(9, 4), b)
    }

    @Test fun lastRowRetractsIntoFullTray() {
        // 9 → 8: 1 列ぶんの段が上へ引っ込む
        val (a, b) = trayMorph(trayForm(9, 4), trayForm(8, 4), 4)
        assertEquals(trayForm(9, 4), a)
        assertEquals(Rect(0f, 2f, 1f, 2f), b)
    }
}
