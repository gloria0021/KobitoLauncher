package jp.miyavi.android.kobitolauncher.core.calendar

import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorContrastTest {

    /** Google カレンダーの予定の 11 色と、カレンダーの 24 色（現行）、旧来のカレンダーの色の一部。 */
    private val googleColors = listOf(
        // 予定の色
        0xFFD50000, 0xFFE67C73, 0xFFF4511E, 0xFFF6BF26, 0xFF33B679, 0xFF0B8043,
        0xFF039BE5, 0xFF3F51B5, 0xFF7986CB, 0xFF8E24AA, 0xFF616161,
        // カレンダーの色
        0xFF795548, 0xFFEF6C00, 0xFFF09300, 0xFF009688, 0xFF7CB342, 0xFFC0CA33,
        0xFFE4C441, 0xFF4285F4, 0xFFB39DDB, 0xFFA79B8E, 0xFFAD1457, 0xFFD81B60, 0xFF9E69AF,
        // 旧来の色
        0xFFAC725E, 0xFFF83A22, 0xFFFFAD46, 0xFF42D692, 0xFF16A765, 0xFF7BD148,
        0xFFFBE983, 0xFF9FC6E7, 0xFF4986E7, 0xFF9A9CFF, 0xFFC2C2C2, 0xFFCD74E6,
        // 端の色
        0xFFFFFFFF, 0xFF000000,
    ).map { it.toInt() }

    @Test fun `どの Google の色でも、面の上端と下端の両方で文字が AA を満たす`() {
        for (seed in googleColors) {
            val t = EventTones.of(seed)
            val top = BackgroundOpacity.ratio(t.onContainer, t.container)
            val bottom = BackgroundOpacity.ratio(t.onContainer, t.containerDeep)
            val hex = Integer.toHexString(seed)
            assertTrue("$hex 上端 $top", top >= BackgroundOpacity.AA)
            assertTrue("$hex 下端 $bottom", bottom >= BackgroundOpacity.AA)
        }
    }

    @Test fun `ダークテーマでも、どの色でも面の上端と下端の両方で文字が AA を満たし、面は暗い`() {
        for (seed in googleColors) {
            val t = EventTones.ofDark(seed)
            val hex = Integer.toHexString(seed)
            assertTrue("$hex 上端", BackgroundOpacity.ratio(t.onContainer, t.container) >= BackgroundOpacity.AA)
            assertTrue("$hex 下端", BackgroundOpacity.ratio(t.onContainer, t.containerDeep) >= BackgroundOpacity.AA)
            assertTrue("$hex 面のトーン", Hct.fromInt(t.container).tone <= EventTones.DARK_SURFACE_TONE + 1)
        }
    }

    @Test fun `カレンダーの持ち主の名前は控えめでも、ライト・ダークとも面の上端と下端で 3 対 1 は保つ`() {
        for (seed in googleColors) for (t in listOf(EventTones.of(seed), EventTones.ofDark(seed))) {
            val hex = Integer.toHexString(seed)
            assertTrue("$hex 上端", BackgroundOpacity.ratio(t.label, t.container) >= EventTones.LABEL_MIN_CONTRAST)
            assertTrue("$hex 下端", BackgroundOpacity.ratio(t.label, t.containerDeep) >= EventTones.LABEL_MIN_CONTRAST)
            // 文字より控えめ（面との差が文字より小さい）
            assertTrue("$hex 控えめ", BackgroundOpacity.ratio(t.label, t.container) < BackgroundOpacity.ratio(t.onContainer, t.container))
        }
    }

    @Test fun `明るい色と、白い文字で AA を満たす色は、Google の色のまま`() {
        for (seed in googleColors) {
            val tone = Hct.fromInt(seed).tone
            if (tone >= EventTones.LIGHT_TONE || tone <= EventTones.WHITE_TEXT_MAX_TONE) {
                assertEquals(Integer.toHexString(seed), seed, EventTones.of(seed).container)
            }
        }
    }

    @Test fun `暗くする色も、色相は変えない`() {
        for (seed in googleColors) {
            val src = Hct.fromInt(seed)
            if (src.chroma < 8) continue
            val out = Hct.fromInt(EventTones.of(seed).container)
            val d = Math.abs(((out.hue - src.hue + 540) % 360) - 180)
            assertTrue("${Integer.toHexString(seed)} 色相のずれ $d", d < 8)
        }
    }

    @Test fun `今のカードは、色が満ちた所でも満ちていない所でも、文字が読める`() {
        for (seed in googleColors) for (dark in listOf(true, false)) {
            val t = EventTones.card(seed, dark)
            val hex = Integer.toHexString(seed) + if (dark) " 暗" else " 明"
            assertTrue(hex, BackgroundOpacity.ratio(t.onContainer, t.container) >= BackgroundOpacity.AA)
            val filled = BackgroundOpacity.ratio(t.onContainer, BackgroundOpacity.blend(t.accent, t.container, EventTones.CARD_FILL))
            assertTrue("$hex 満ちた所 $filled", filled >= BackgroundOpacity.AA)
        }
    }

    @Test fun `ガラスの今のカードは、どんな壁紙が透けても文字が読める`() {
        val walls = listOf(0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFB0A060, 0xFF3060C0).map { it.toInt() }
        val themes = listOf(0xFF7A7A3A, 0xFFFFB68A, 0xFFAAC7FF, 0xFF006A6A, 0xFFB3261E).map { it.toInt() }
        for (theme in themes) for (seed in googleColors) for (dark in listOf(true, false)) {
            val t = EventTones.glass(theme, seed, dark)
            for (w in walls) {
                val a = EventTones.glassOpacity(0.24f, t.container, t.accent, t.onContainer, listOf(w))
                val seen = BackgroundOpacity.blend(t.container, w, a)
                assertTrue(a in 0.24f..1f)
                assertTrue(BackgroundOpacity.ratio(t.onContainer, seen) >= BackgroundOpacity.AA)
                assertTrue(BackgroundOpacity.ratio(t.onContainer, BackgroundOpacity.blend(t.accent, seen, EventTones.GLASS_FILL)) >= BackgroundOpacity.AA)
            }
        }
        // 壁紙と同じ向きの明るさなら、どのテーマ・どの色の予定でも透けたまま
        for (theme in themes) for (seed in googleColors) {
            val d = EventTones.glass(theme, seed, true); val l = EventTones.glass(theme, seed, false)
            listOf(0xFF3A2A20, 0xFF50401C, 0xFF602040).forEach { assertTrue(EventTones.glassOpacity(0.24f, d.container, d.accent, d.onContainer, listOf(it.toInt())) <= 0.5f) }
            listOf(0xFFE8E0D0, 0xFFC8D8F0).forEach { assertTrue(EventTones.glassOpacity(0.24f, l.container, l.accent, l.onContainer, listOf(it.toInt())) <= 0.5f) }
        }
    }
}
