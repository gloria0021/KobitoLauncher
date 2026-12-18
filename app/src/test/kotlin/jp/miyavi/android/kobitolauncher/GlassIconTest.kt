package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import jp.miyavi.android.kobitolauncher.core.icons.IconCache
import jp.miyavi.android.kobitolauncher.core.icons.IconSpec
import jp.miyavi.android.kobitolauncher.core.model.IconShape
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** 透過効果のアイコン: 背景は透明、印だけを指定の色で描く（マスター指定 2026-12-18）。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassIconTest {
    private val glyph = Color.rgb(0xE3, 0xE4, 0xD6)
    private val spec = IconSpec(IconShape.Square, themed = false, sizePx = 100, themedBackground = 0, themedForeground = glyph, glass = true)

    @Test fun plainBackgroundBecomesTransparentAndLogoBecomesGlyph() {
        // 白い背景に黒い丸のロゴ: 背景は透明、ロゴの所は印の色で不透明
        val logo = object : ColorDrawable(Color.TRANSPARENT) {
            override fun draw(canvas: Canvas) {
                val b = bounds
                canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), b.width() / 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
            }
        }
        val bmp: Bitmap = IconCache.render(AdaptiveIconDrawable(ColorDrawable(Color.WHITE), logo), spec)
        assertEquals("background", 0, Color.alpha(bmp.getPixel(20, 20)))
        val center = bmp.getPixel(50, 50)
        assertTrue("glyph alpha ${Color.alpha(center)}", Color.alpha(center) in 90..230)
        // レンズの面は印の色（光・影は縁だけ）
        assertTrue("center red ${Color.red(center)}", kotlin.math.abs(Color.red(center) - Color.red(glyph)) <= 8)
    }

    @Test fun oldSwitchMapsToMinimal() {
        assertEquals(IconStyle.Minimal, LauncherSettings(themedIcons = true).effectiveIconStyle)
        assertEquals(IconStyle.Normal, LauncherSettings().effectiveIconStyle)
        assertEquals(IconStyle.Glass, LauncherSettings(themedIcons = true, iconStyle = IconStyle.Glass).effectiveIconStyle)
    }
}
