package jp.miyavi.android.kobitolauncher

import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import jp.miyavi.android.kobitolauncher.core.icons.IconCache
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.IconShape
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
    fun themedIconWithoutMonochromeUsesThemeColors() {
        val bg = Color.rgb(0xE3, 0xE4, 0xD6)
        val fg = Color.rgb(0x46, 0x48, 0x3D)
        val spec = IconSpec(IconShape.Square, themed = true, sizePx = 100, themedBackground = bg, themedForeground = fg)
        // 白い面（明るい）→ 面の色、黒（暗い）→ 線の色
        val white = IconCache.render(AdaptiveIconDrawable(ColorDrawable(Color.WHITE), ColorDrawable(Color.TRANSPARENT)), spec)
        val black = IconCache.render(AdaptiveIconDrawable(ColorDrawable(Color.BLACK), ColorDrawable(Color.TRANSPARENT)), spec)
        fun near(a: Int, b: Int) = listOf(16, 8, 0).all { kotlin.math.abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) <= 3 }
        assertTrue(near(white.getPixel(50, 50), bg))
        assertTrue(near(black.getPixel(50, 50), fg))
        assertEquals(0, Color.alpha(white.getPixel(1, 1)))
    }

    @Test
    fun mutedKeepsHueButLowersSaturation() {
        // くすみ: 赤の絵は赤みを残したまま、彩度だけが落ちる（緑・青が持ち上がる）
        val spec = IconSpec(IconShape.Square, themed = false, sizePx = 100, themedBackground = 0, themedForeground = 0, muted = true)
        val p = IconCache.render(AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.TRANSPARENT)), spec).getPixel(50, 50)
        assertTrue("still reddish: ${Integer.toHexString(p)}", Color.red(p) > Color.green(p) + 100)
        assertTrue("less saturated: ${Integer.toHexString(p)}", Color.red(p) < 200 && Color.green(p) in 20..50 && Color.blue(p) in 20..50)
        assertEquals(0, Color.alpha(IconCache.render(AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.TRANSPARENT)), spec).getPixel(1, 1)))
    }

    @Test
    fun normalShapeDrawsShapelessIconAsIs() {
        // 通常の形では、形を持たない絵（アイコンパックの絵）を切り抜かず、台も敷かない（マスター指定 2026-12-20）
        val bmp = IconCache.render(ColorDrawable(Color.RED), spec(IconShape.Normal))
        assertEquals(Color.RED, bmp.getPixel(1, 1))
        assertEquals(Color.RED, bmp.getPixel(50, 50))
    }

    @Test
    fun minimalStyleAppliesToShapelessIconInNormalShape() {
        // ミニマルはアイコンパックの絵にもかかる（形はそのまま、色はテーマ）
        val bg = Color.rgb(0xE3, 0xE4, 0xD6)
        val fg = Color.rgb(0x46, 0x48, 0x3D)
        val spec = IconSpec(IconShape.Normal, themed = true, sizePx = 100, themedBackground = bg, themedForeground = fg)
        val bmp = IconCache.render(ColorDrawable(Color.BLACK), spec)
        fun near(a: Int, b: Int) = listOf(16, 8, 0).all { kotlin.math.abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) <= 3 }
        assertTrue(near(bmp.getPixel(1, 1), fg))
        assertEquals(255, Color.alpha(bmp.getPixel(1, 1)))
    }

    /** 余白付きの角丸の四角の台（青）に、真ん中の赤い印（アイコンパックによくある絵）。 */
    private fun platedIcon() = object : android.graphics.drawable.Drawable() {
        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            val m = b.width() * 0.1f
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.color = Color.BLUE
            val r = b.width() * 0.22f
            canvas.drawRoundRect(b.left + m, b.top + m, b.right - m, b.bottom - m, r, r, p)
            p.color = Color.RED
            canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), b.width() * 0.15f, p)
        }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    @Test
    fun platedIconIsReshapedKeepingItsDesign() {
        // 角丸の四角の台の絵は、白い台に縮めず、台の色のまま選んだ形に描き直す（マスター指定 2026-12-20）
        for (shape in listOf(IconShape.Square, IconShape.Circle)) {
            val bmp = IconCache.render(platedIcon(), spec(shape))
            // 形の縁のすぐ内側（元の台の丸みの外だった所）も台の青
            val edge = if (shape == IconShape.Circle) bmp.getPixel(50, 3) else bmp.getPixel(12, 12)
            assertTrue("$shape edge should be blue, was ${Integer.toHexString(edge)}", Color.blue(edge) > 200 && Color.red(edge) < 60 && Color.green(edge) < 60)
            assertEquals("$shape center keeps the design", Color.RED, bmp.getPixel(50, 50) or (0xFF shl 24))
            assertEquals("$shape outside the shape", 0, Color.alpha(bmp.getPixel(0, 0)))
        }
    }

    @Test
    fun legacyIconIsClippedByShape() {
        val bmp = IconCache.render(ColorDrawable(Color.RED), spec(IconShape.Square))
        assertEquals(0, Color.alpha(bmp.getPixel(1, 1)))
        assertTrue(Color.alpha(bmp.getPixel(50, 50)) == 255)
    }

    @Test
    fun roundLegacyIconFillsWithoutWhiteRing() {
        // もともと丸いアイコン（青い円）は、白い台に縮めず形いっぱいに広げる（縁の内側も青）
        val round = android.graphics.drawable.ShapeDrawable(android.graphics.drawable.shapes.OvalShape()).apply { paint.color = Color.BLUE }
        val bmp = IconCache.render(round, spec(IconShape.Circle))
        val nearEdge = bmp.getPixel(50, 4)
        assertEquals(255, Color.alpha(nearEdge))
        assertTrue("near edge should be blue, was ${Integer.toHexString(nearEdge)}", Color.blue(nearEdge) > 200 && Color.red(nearEdge) < 60)
    }

    @Test
    fun smallLegacyIconStaysOnPlate() {
        // 周りに余白のある小さな絵は、白い台に載せたまま（縁の内側は白）
        val small = android.graphics.drawable.InsetDrawable(ColorDrawable(Color.RED), 30)
        val bmp = IconCache.render(small, spec(IconShape.Circle))
        assertEquals(Color.WHITE, bmp.getPixel(50, 4) or 0xFF000000.toInt())
    }
}
