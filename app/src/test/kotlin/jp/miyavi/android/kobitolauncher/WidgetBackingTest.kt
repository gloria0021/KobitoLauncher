package jp.miyavi.android.kobitolauncher

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import org.robolectric.RuntimeEnvironment
import jp.miyavi.android.kobitolauncher.core.widgets.BackingShape
import jp.miyavi.android.kobitolauncher.core.widgets.backgroundShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** ウィジェットの後ろの透過効果を、背景の形で切り抜くこと（丸い背景に四角の縁を出さない）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetBackingTest {
    private fun viewWith(background: android.graphics.drawable.Drawable?): View =
        FrameLayout(RuntimeEnvironment.getApplication()).apply {
            this.background = background
            measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY))
            layout(0, 0, 200, 100)
        }

    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = 50f }

    @Test fun pillBackgroundIsCutToItsShape() {
        val shape = backgroundShape(viewWith(pill(Color.DKGRAY)))
        assertTrue(shape is BackingShape.Shaped)
        val mask = (shape as BackingShape.Shaped).mask
        assertEquals("corner", 0, Color.alpha(mask.getPixel(1, 1)))
        assertEquals("center", 255, Color.alpha(mask.getPixel(100, 50)))
    }

    @Test fun translucencyAppliedByLauncherDoesNotThinTheShape() {
        // 透過効果で背景を薄めたあとでも、形は不透明として写す
        val d = pill(Color.DKGRAY).mutate().apply { alpha = 40 }
        val shape = backgroundShape(viewWith(d)) as BackingShape.Shaped
        assertEquals(255, Color.alpha(shape.mask.getPixel(100, 50)))
    }

    @Test fun halfTransparentFillStillCountsAsShape() {
        val shape = backgroundShape(viewWith(pill(Color.argb(0x80, 0, 0, 0)))) as BackingShape.Shaped
        assertEquals(255, Color.alpha(shape.mask.getPixel(100, 50)))
    }

    @Test fun fullRectStaysRect() {
        assertEquals(BackingShape.Full, backgroundShape(viewWith(ColorDrawable(Color.WHITE))))
    }

    @Test fun transparentBackgroundGetsNoSurface() {
        assertEquals(BackingShape.Empty, backgroundShape(viewWith(ColorDrawable(Color.TRANSPARENT))))
    }
}
