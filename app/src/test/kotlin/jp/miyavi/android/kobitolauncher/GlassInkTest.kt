package jp.miyavi.android.kobitolauncher

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands
import jp.miyavi.android.kobitolauncher.core.designsystem.readableAccent
import jp.miyavi.android.kobitolauncher.core.designsystem.shouldInvertInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 透過効果の面の上の文字の明暗（マスター指摘 2026-12-19: ライトで暗い壁紙の上のメニューが沈んだ）。 */
@RunWith(RobolectricTestRunner::class)
class GlassInkTest {
    // ライトのテーマの文字の色とその反転、ライトの色味（薄いガラス）
    private val ink = Color(0xFF1B1C17)
    private val inverse = Color(0xFFF2F1E9)
    private val lightTint = Color(0xFFFBFAF2).copy(alpha = 0.1f)

    @Test
    fun lightThemeOnDarkWallpaperTurnsInkLight() {
        val darkHills = Color(0xFF34371F)
        assertTrue(shouldInvertInk(ink, inverse, lightTint.compositeOver(darkHills)))
    }

    /** お知らせの「元に戻す」が、ライトの濃い差し色のまま暗い壁紙に沈んだ（マスター指摘 2026-12-23）。 */
    @Test
    fun accentThatSinksFallsBackToInk() {
        val back = lightTint.compositeOver(Color(0xFF34371F))
        assertEquals(inverse, readableAccent(Color(0xFF5C5E22), inverse, back))
        assertEquals(Color(0xFFD5D69A), readableAccent(Color(0xFFD5D69A), inverse, back))
    }

    @Test
    fun lightThemeOnLightWallpaperKeepsThemeInk() {
        val sky = Color(0xFFC9C6A8)
        assertFalse(shouldInvertInk(ink, inverse, lightTint.compositeOver(sky)))
    }

    @Test
    fun thickLightSurfaceKeepsThemeInkEvenOnDarkWallpaper() {
        val darkHills = Color(0xFF34371F)
        val thick = Color(0xFFFBFAF2).copy(alpha = 0.9f)
        assertFalse(shouldInvertInk(ink, inverse, thick.compositeOver(darkHills)))
    }

    @Test
    fun bandsFollowTheHeightOnScreen() {
        // 上半分が明るく、下半分が暗い壁紙
        val bmp = Bitmap.createBitmap(40, 200, Bitmap.Config.ARGB_8888)
        for (y in 0 until 200) for (x in 0 until 40) bmp.setPixel(x, y, if (y < 100) 0xFFE0E0D0.toInt() else 0xFF202010.toInt())
        val bands = WallpaperBands.of(bmp)
        assertTrue(bands.average(0f, 0.3f).luminance() > 0.5f)
        assertTrue(bands.average(0.7f, 1f).luminance() < 0.1f)
    }

    /** カレンダーとフィードの後ろに敷く色: 明るい壁紙には明るい色、暗い壁紙には暗い色。不透明度に付いて濃くなり、35% より薄くしない。 */
    @Test fun sideVeilFollowsTheWallpaper() {
        for (colors in listOf(androidx.compose.material3.lightColorScheme(), androidx.compose.material3.darkColorScheme())) {
            val bright = jp.miyavi.android.kobitolauncher.core.designsystem.sideVeil({ _, _ -> Color(0xFF9FC0F5) }, colors, 10)
            val dim = jp.miyavi.android.kobitolauncher.core.designsystem.sideVeil({ _, _ -> Color(0xFF101418) }, colors, 60)
            val night = colors.surface.luminance() < 0.5f
            // ダークでは、明るい壁紙でも暗い色を敷く
            org.junit.Assert.assertTrue(bright.copy(alpha = 1f).luminance().let { if (night) it < 0.2f else it > 0.5f } && dim.copy(alpha = 1f).luminance() < 0.2f)
            if (!night) assertEquals(0.35f, bright.alpha, 0.01f); assertEquals(0.6f, dim.alpha, 0.01f)
            // 上が白、下が黒の壁紙でも、どの高さでも読める
            val split = jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone { top, bottom -> if (bottom - top > 0.9f) Color(0xFFB0B0B0) else if (top < 0.5f) Color.White else Color.Black }
            val veil = jp.miyavi.android.kobitolauncher.core.designsystem.sideVeil(split, colors, 10)
            org.junit.Assert.assertTrue("濃くなる: ${veil.alpha}", veil.alpha > 0.4f)
            val ink = if (night) Color.White else listOf(colors.onSurface, colors.inverseOnSurface).minBy { it.luminance() }
            // 左 4 割が黒、右 6 割が白（横の平均では中くらいの灰色になる）
            val halves = android.graphics.Bitmap.createBitmap(100, 200, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE); for (y in 0 until 200) for (x in 0 until 40) setPixel(x, y, android.graphics.Color.BLACK) }
            val bands = jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperBands.of(halves)
            val sides = object : jp.miyavi.android.kobitolauncher.core.designsystem.WallpaperTone {
                override fun at(top: Float, bottom: Float) = bands.average(top, bottom)
                override fun across(top: Float, bottom: Float) = bands.across(top, bottom)
            }
            val both = jp.miyavi.android.kobitolauncher.core.designsystem.sideVeil(sides, colors, 10)
            val pen = if (both.copy(alpha = 1f).luminance() > 0.5f) ink else Color.White
            for (back in listOf(Color.White, Color.Black)) org.junit.Assert.assertTrue("左右: ${both.alpha}", jp.miyavi.android.kobitolauncher.core.designsystem.contrast(pen, both.compositeOver(back)) >= 4.5)
            for (back in listOf(Color.White, Color.Black)) org.junit.Assert.assertTrue(jp.miyavi.android.kobitolauncher.core.designsystem.contrast(ink, veil.compositeOver(back)) >= 4.5)
        }
    }
}
