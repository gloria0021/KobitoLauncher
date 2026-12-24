package jp.miyavi.android.kobitolauncher.core.calendar

import com.materialkolor.hct.Hct
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EnergyShiftTest {

    /** Google カレンダーの予定の色とカレンダーの色（ColorContrastTest と同じ並びの一部）。 */
    private val googleColors = listOf(
        0xFFD50000, 0xFFE67C73, 0xFFF4511E, 0xFFF6BF26, 0xFF33B679, 0xFF0B8043,
        0xFF039BE5, 0xFF3F51B5, 0xFF7986CB, 0xFF8E24AA, 0xFF616161,
        0xFF795548, 0xFFEF6C00, 0xFFF09300, 0xFF009688, 0xFF7CB342, 0xFFC0CA33,
        0xFFE4C441, 0xFF4285F4, 0xFFB39DDB, 0xFFA79B8E, 0xFFAD1457, 0xFFD81B60, 0xFF9E69AF,
    ).map { it.toInt() }

    private fun hct(argb: Int) = Hct.fromInt(argb)

    @Test fun `赤は暖かいピンクへ、青はペリウィンクルへ、緑は空色へ回る`() {
        // 赤（Tomato）は色相が減る向き（ピンク）、青（Blueberry 系）は紫の向き、緑（Basil）は青緑の向き
        val red = hct(0xFFD50000.toInt()).hue
        assertTrue(EnergyShift.wrap(hct(EnergyShift.lift(0xFFD50000.toInt(), dark = true)).hue - red) < -5)
        val blue = hct(0xFF4285F4.toInt()).hue
        assertTrue(EnergyShift.wrap(hct(EnergyShift.lift(0xFF4285F4.toInt(), dark = true)).hue - blue) > 5)
        val green = hct(0xFF0B8043.toInt()).hue
        assertTrue(EnergyShift.wrap(hct(EnergyShift.lift(0xFF0B8043.toInt(), dark = true)).hue - green) > 5)
    }

    @Test fun `どの色でも同系色に留まる（色相の差は上限まで）`() {
        for (seed in googleColors) for (dark in listOf(false, true)) {
            val base = if (dark) EventTones.ofDark(seed).accent else EventTones.of(seed).accent
            val lift = EnergyShift.lift(base, dark)
            val d = EnergyShift.hueDistance(hct(base).hue, hct(lift).hue)
            // 明るさを変えると HCT の色相がわずかに動くぶんの余裕を見る
            assertTrue("${Integer.toHexString(seed)} dark=$dark 差 $d", d <= EnergyShift.MAX_SHIFT + 5.0)
        }
    }

    @Test fun `明るい側は元より暗くならず、ライトでは背景との差が残る明るさまで`() {
        for (seed in googleColors) {
            val light = EventTones.of(seed).accent
            val l = EnergyShift.lift(light, dark = false)
            assertTrue(hct(l).tone >= hct(light).tone - 1.0)
            assertTrue(hct(l).tone <= maxOf(hct(light).tone, EnergyShift.LIGHT_MAX_TONE) + 1.0)

            val dark = EventTones.ofDark(seed).accent
            val n = EnergyShift.lift(dark, dark = true)
            assertTrue(hct(n).tone >= hct(dark).tone - 1.0)
            assertTrue(hct(n).tone <= maxOf(hct(dark).tone, EnergyShift.DARK_MAX_TONE) + 1.0)
        }
    }

    @Test fun `どの色相でも、変化が見える量から同系色に留まる量まで回す`() {
        for (i in 0 until 720) {
            val s = abs(EnergyShift.hueShift(i / 2.0))
            assertTrue("hue ${i / 2.0}: $s", s >= EnergyShift.MIN_SHIFT && s <= EnergyShift.MAX_SHIFT)
        }
    }

    @Test fun `灰色は色相を回さず、色を付けない`() {
        val gray = 0xFF616161.toInt()
        val lift = EnergyShift.lift(gray, dark = false)
        assertTrue(hct(lift).chroma < 4.0)
    }
}
