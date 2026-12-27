package jp.miyavi.android.kobitolauncher.core.designsystem

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 検索欄の G の 4 色（Pixel のホームに合わせた）。上・左・下・右が別の色で、形を保つ明るさの差が取れること。
 * 色はマスターの Pixel の画面（オリーブの壁紙、ライト）に近いテーマで確かめる。
 */
@RunWith(RobolectricTestRunner::class)
class GoogleMarkColorsTest {
    private val light = lightColorScheme(
        primary = Color(0xFF4C662B), secondary = Color(0xFF586249), tertiary = Color(0xFF6B5D2F),
        primaryContainer = Color(0xFFCDEDA3), secondaryContainer = Color(0xFFDCE7C8), tertiaryContainer = Color(0xFFF4E1A7),
        inversePrimary = Color(0xFFB1D18A), surface = Color(0xFFF9FAEF), onSurface = Color(0xFF1A1C16),
    )
    private val dark = darkColorScheme(
        primary = Color(0xFFB1D18A), secondary = Color(0xFFBFCBAD), tertiary = Color(0xFFD8C68D),
        primaryContainer = Color(0xFF354E16), secondaryContainer = Color(0xFF404A33), tertiaryContainer = Color(0xFF524619),
        surface = Color(0xFF12140E), onSurface = Color(0xFFE2E3D8),
    )

    private fun contrast(a: Color, b: Color) = ColorUtils.calculateContrast(a.toArgb(), b.toArgb())

    /** 止め位置から部品ごとの色を取る（右・下・左・上）。 */
    private fun parts(stops: Array<Pair<Float, Color>>) = listOf(stops[0].second, stops[2].second, stops[4].second, stops[6].second)

    @Test
    fun lightPillGivesFourDistinctDeepColors() {
        val pill = Color(0xFFEAF5D5)
        val stops = googleMarkStops(MarkRoles.of(light), pill)
        val (right, bottom, left, top) = parts(stops)
        assertEquals(4, setOf(right, bottom, left, top).size)
        assertTrue(contrast(top, pill) >= 4.0)
        assertTrue(contrast(bottom, pill) >= 4.0)
        assertTrue(contrast(right, pill) >= 3.0)
        assertTrue(contrast(left, pill) >= 2.0)
        // 左は淡い差し色（上より明るい）
        assertTrue(contrast(left, pill) < contrast(top, pill))
    }

    @Test
    fun darkWallpaperBehindLightThemeGivesLightG() {
        // ライトでもピルが薄く、後ろが暗い壁紙なら明るい G（マスター指摘 2026-12-18）
        val behind = Color(0xFF2A2E1C)
        val (right, bottom, left, top) = parts(googleMarkStops(MarkRoles.of(light), behind))
        listOf(right, bottom, top).forEach { assertTrue(contrast(it, behind) >= 3.0) }
        assertTrue(contrast(left, behind) >= 2.0)
        assertTrue(ColorUtils.calculateLuminance(top.toArgb()) > ColorUtils.calculateLuminance(behind.toArgb()))
    }

    @Test
    fun darkThemeUsesLightRoles() {
        val behind = Color(0xFF1E2118)
        val (_, _, _, top) = parts(googleMarkStops(MarkRoles.of(dark), behind))
        assertEquals(dark.primary, top)
    }

    /** 透過効果の面の上で、文字のために面と文字の明暗だけが入れ替わっても、G の深い側と明るい側は変わらない（灰色になっていた。2026-12-27）。 */
    @Test
    fun flippedNeutralsKeepTheRoles() {
        assertEquals(MarkRoles.of(dark), MarkRoles.of(dark.copy(surface = dark.onSurface, onSurface = dark.surface)))
        assertEquals(MarkRoles.of(light), MarkRoles.of(light.copy(surface = light.onSurface, onSurface = light.surface)))
    }

    /** 薄い面は、周りの壁紙と見分けがつくまで濃くする。足りていれば変えない。上限より濃くはしない。 */
    @Test
    fun thinBarStandsOut() {
        val bar = Color(0xFF2B2B28); val wall = Color(0xFFA7A9A4)
        val out = standOut(bar.copy(alpha = 0.1f), Color.Transparent, wall)
        assertTrue(contrast(out.compositeOver(wall), wall) >= 2.3)
        assertTrue(out.alpha < 0.6f)
        assertEquals(0.65f, standOut(bar.copy(alpha = 0.65f), Color.Transparent, wall).alpha, 0.01f)
        assertEquals(0.7f, standOut(bar.copy(alpha = 0.1f), Color.Transparent, Color.Black).alpha, 0.01f)
    }

    @Test
    fun sweepWrapsSeamlessly() {
        val stops = googleMarkStops(MarkRoles.of(light), Color(0xFFEAF5D5))
        assertEquals(stops.first().second, stops.last().second)
        assertTrue(stops.toList().zipWithNext().all { (a, b) -> b.first >= a.first })
    }

    @Test
    fun rightArcStaysNearPrimaryHue() {
        // tertiary の色相が primary から大きく離れるテーマ（紫の primary に黄土色の tertiary）でも、右は primary の同系色
        val scheme = lightColorScheme(
            primary = Color(0xFF4F4A8E), secondary = Color(0xFF7A5A6E), tertiary = Color(0xFF6B5A1F),
            primaryContainer = Color(0xFFE3DFFF), secondaryContainer = Color(0xFFFFD8EC), tertiaryContainer = Color(0xFFF7E09A),
            inversePrimary = Color(0xFFC5C0FF), surface = Color(0xFFFCF8FF), onSurface = Color(0xFF1C1B22),
        )
        val pill = Color(0xFFDCC4BA)
        val (right, _, _, top) = parts(googleMarkStops(MarkRoles.of(scheme), pill))
        fun hue(c: Color) = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }[0]
        val d = Math.abs(hue(right) - hue(top)).let { if (it > 180f) 360f - it else it }
        assertTrue("右と上の色相の差 $d", d < 60f)
        assertTrue(contrast(right, pill) >= 3.0)
    }

    @Test
    fun orangePrimaryDoesNotTurnYellow() {
        // 茶色の壁紙のダイナミック（オレンジの primary）で、右が黄色に飛ばない（マスター指摘 2026-12-22）
        val scheme = darkColorScheme(
            primary = Color(0xFFFFB59A), secondary = Color(0xFFE7BDB0), tertiary = Color(0xFFD9C68E),
            primaryContainer = Color(0xFF733520), secondaryContainer = Color(0xFF5D4037), tertiaryContainer = Color(0xFF574719),
            surface = Color(0xFF1A110E), onSurface = Color(0xFFF1DFDA),
        )
        val pill = Color(0xFF624F41)
        val (right, _, _, top) = parts(googleMarkStops(MarkRoles.of(scheme), pill))
        val r = com.materialkolor.hct.Hct.fromInt(right.toArgb())
        val t = com.materialkolor.hct.Hct.fromInt(top.toArgb())
        val d = Math.abs(r.hue - t.hue).let { if (it > 180.0) 360.0 - it else it }
        assertTrue("右と上の色相の差 $d", d in 10.0..30.0)
        assertTrue("右が黄色 ${r.hue}", !com.materialkolor.hct.Hct.isYellow(r.hue))
    }
}
