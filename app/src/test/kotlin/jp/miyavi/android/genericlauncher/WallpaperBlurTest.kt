package jp.miyavi.android.genericlauncher

import android.graphics.Bitmap
import android.graphics.Color
import jp.miyavi.android.genericlauncher.core.wallpaper.WallpaperSource
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** 代わりのぼかし（箱型 3 回）が、白と黒の境をなめらかな坂にすること（段差＝ギザギザにならない）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperBlurTest {
    @Test
    fun edgeBecomesSmoothRamp() {
        val w = 64
        val src = Bitmap.createBitmap(w, 8, Bitmap.Config.ARGB_8888)
        for (x in 0 until w) for (y in 0 until 8) src.setPixel(x, y, if (x < w / 2) Color.BLACK else Color.WHITE)
        val out = WallpaperSource.boxBlur(src, 4)
        val row = (0 until w).map { Color.red(out.getPixel(it, 4)) }
        // 左から右へ明るさが減らない（坂）
        assertTrue(row.zipWithNext().all { (a, b) -> b >= a })
        // 隣どうしの差は小さい（段差にならない）
        assertTrue(row.zipWithNext().maxOf { (a, b) -> abs(b - a) } < 40)
        // 端は元の色のまま（暗くならない）
        assertTrue(row.first() == 0 && row.last() == 255)
    }
}
