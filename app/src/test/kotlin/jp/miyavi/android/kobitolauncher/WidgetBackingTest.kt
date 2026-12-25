package jp.miyavi.android.kobitolauncher

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.FrameLayout
import org.robolectric.RuntimeEnvironment
import jp.miyavi.android.kobitolauncher.core.widgets.BackingShape
import jp.miyavi.android.kobitolauncher.core.widgets.LauncherAppWidgetHostView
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

    private fun shapeOf(v: View) = backgroundShape(v, listOf(v))

    private fun pill(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = 50f }

    /** 余白 10px の中に [child] を置いたホストを描いた絵。 */
    private fun drawn(child: View): android.graphics.Bitmap {
        val host = LauncherAppWidgetHostView(RuntimeEnvironment.getApplication())
        host.setPadding(10, 10, 10, 10)
        host.addView(child, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        host.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, 300, 200)
        return android.graphics.Bitmap.createBitmap(300, 200, android.graphics.Bitmap.Config.ARGB_8888).also { host.draw(android.graphics.Canvas(it)) }
    }

    @Test fun squareWidgetsAreRoundedByTheLauncher() {
        val context = RuntimeEnvironment.getApplication()
        // ColorOS の天気: 印の無い入れ物に、角ばった絵を全面に置くだけ
        val weather = FrameLayout(context).apply { addView(android.widget.ImageView(context).apply { background = ColorDrawable(Color.BLUE) }) }
        for (widget in listOf(weather, View(context).apply { background = ColorDrawable(Color.DKGRAY) })) {
            val b = drawn(widget)
            for ((x, y) in listOf(11 to 11, 288 to 11, 11 to 188, 288 to 188)) assertEquals("角 $x,$y", 0, Color.alpha(b.getPixel(x, y)))
            assertEquals("辺の真ん中は端まで残る", 255, Color.alpha(b.getPixel(150, 11)))
            assertEquals(255, Color.alpha(b.getPixel(150, 100)))
        }
    }

    @Test fun widgetsThatRoundThemselvesAreLeftAlone() {
        val b = drawn(View(RuntimeEnvironment.getApplication()).apply { id = android.R.id.background; clipToOutline = true; background = ColorDrawable(Color.DKGRAY) })
        assertEquals(255, Color.alpha(b.getPixel(11, 11)))
    }

    @Test fun pillBackgroundIsCutToItsShape() {
        val shape = shapeOf(viewWith(pill(Color.DKGRAY)))
        assertTrue(shape is BackingShape.Shaped)
        val mask = (shape as BackingShape.Shaped).mask
        assertEquals("corner", 0, Color.alpha(mask.getPixel(1, 1)))
        assertEquals("center", 255, Color.alpha(mask.getPixel(100, 50)))
    }

    @Test fun translucencyAppliedByLauncherDoesNotThinTheShape() {
        // 透過効果で背景を薄めたあとでも、形は不透明として写す
        val d = pill(Color.DKGRAY).mutate().apply { alpha = 40 }
        val shape = shapeOf(viewWith(d)) as BackingShape.Shaped
        assertEquals(255, Color.alpha(shape.mask.getPixel(100, 50)))
    }

    @Test fun halfTransparentFillStillCountsAsShape() {
        val shape = shapeOf(viewWith(pill(Color.argb(0x80, 0, 0, 0)))) as BackingShape.Shaped
        assertEquals(255, Color.alpha(shape.mask.getPixel(100, 50)))
    }

    @Test fun fullRectStaysRect() {
        assertEquals(BackingShape.Full, shapeOf(viewWith(ColorDrawable(Color.WHITE))))
    }

    @Test fun transparentBackgroundGetsNoSurface() {
        assertEquals(BackingShape.Empty, shapeOf(viewWith(ColorDrawable(Color.TRANSPARENT))))
    }

    @Test fun backgroundSplitIntoChildrenIsReadTogether() {
        // 上の帯と下の一覧で背景を分けて持つウィジェット（ColorOS の世界時計）。2 つで全面を覆えば四角いっぱい
        val context = RuntimeEnvironment.getApplication()
        val top = View(context).apply { background = ColorDrawable(Color.DKGRAY) }
        val bottom = View(context).apply { background = ColorDrawable(Color.GRAY) }
        val root = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            addView(top, android.widget.LinearLayout.LayoutParams(200, 40))
            addView(bottom, android.widget.LinearLayout.LayoutParams(200, 60))
            measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY))
            layout(0, 0, 200, 100)
        }
        assertEquals(BackingShape.Full, backgroundShape(root, listOf(top, bottom)))
        // 上だけなら下半分が空く形
        assertTrue(backgroundShape(root, listOf(top)) is BackingShape.Shaped)
    }

    @Test fun strokeOnlyOuterDoesNotThinTranslucentTiles() {
        // ColorOS の世界時計: 外は透明の塗りに不透明な縁の線、面は半透明の 2 つの子。面も形として濃さいっぱいに数える
        val context = RuntimeEnvironment.getApplication()
        val top = View(context).apply { background = ColorDrawable(Color.argb(0xb2, 0x24, 0x24, 0x24)) }
        val bottom = View(context).apply { background = ColorDrawable(Color.argb(0x7e, 0x24, 0x24, 0x24)) }
        val root = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT); setStroke(2, Color.DKGRAY); cornerRadius = 20f }
            addView(top, android.widget.LinearLayout.LayoutParams(200, 40))
            addView(bottom, android.widget.LinearLayout.LayoutParams(200, 60))
            measure(View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY))
            layout(0, 0, 200, 100)
        }
        val mask = (backgroundShape(root, listOf(root, top, bottom)) as? BackingShape.Shaped)?.mask
        if (mask != null) {
            assertEquals("top", 255, Color.alpha(mask.getPixel(100, 20)))
            assertEquals("bottom", 255, Color.alpha(mask.getPixel(100, 70)))
        }
    }
}
