package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherIconTest {
    @Test
    fun bothLayersFitTheAdaptiveIconSafeCircle() {
        val app = RuntimeEnvironment.getApplication()
        // 108dp を 4 倍で描き、にじみを除いた絵が中央の直径 66dp に入ること。
        for (id in listOf(R.drawable.ic_launcher_foreground, R.drawable.ic_launcher_monochrome)) {
            val layer = checkNotNull(app.getDrawable(id))
            val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
            layer.setBounds(0, 0, 432, 432)
            layer.draw(Canvas(bitmap))
            var top = 432
            var bottom = -1
            for (y in 0 until 432) for (x in 0 until 432) {
                if ((bitmap.getPixel(x, y) ushr 24) < 250) continue
                val dx = x - 216
                val dy = y - 216
                assertTrue(dx * dx + dy * dy <= 132 * 132)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
            assertTrue(top in 115..125 && bottom in 305..315)
        }
    }
}
