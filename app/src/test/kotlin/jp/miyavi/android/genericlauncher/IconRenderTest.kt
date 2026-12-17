package jp.miyavi.android.genericlauncher

import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import jp.miyavi.android.genericlauncher.core.icons.IconCache
import jp.miyavi.android.genericlauncher.core.icons.IconSpec
import jp.miyavi.android.genericlauncher.core.model.IconShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** アイコンが形で切り抜かれること（角は透明、中央は不透明）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconRenderTest {
    private fun spec(shape: IconShape) = IconSpec(shape, themed = false, sizePx = 100, themedBackground = 0, themedForeground = 0)

    @Test
    fun adaptiveIconIsClippedByShape() {
        for (shape in IconShape.entries) {
            val icon = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.TRANSPARENT))
            val bmp = IconCache.render(icon, spec(shape))
            assertEquals("$shape corner", 0, Color.alpha(bmp.getPixel(1, 1)))
            assertEquals("$shape center", 255, Color.alpha(bmp.getPixel(50, 50)))
        }
    }

    @Test
    fun legacyIconIsClippedByShape() {
        val bmp = IconCache.render(ColorDrawable(Color.RED), spec(IconShape.Square))
        assertEquals(0, Color.alpha(bmp.getPixel(1, 1)))
        assertTrue(Color.alpha(bmp.getPixel(50, 50)) == 255)
    }
}
