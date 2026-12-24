package jp.miyavi.android.kobitolauncher.core.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineDialTest {

    /** 縮み s で高さが s に比例し、下限 [min] より低くならない行。 */
    private fun height(base: List<Float>, min: Float = 10f) = { i: Int, s: Float -> maxOf(min, base[i] * s) }

    @Test fun `入りきるなら曲げない`() {
        val base = listOf(60f, 40f, 60f)
        assertNull(TimelineDial.scales(base, 1, 200f, height(base)))
    }

    @Test fun `入りきらなければ収まるまで曲げ、正面は縮めない`() {
        val base = List(10) { 60f }
        val s = TimelineDial.scales(base, 4, 400f, height(base))!!
        assertEquals(1f, s[4], 1e-6f)
        val total = base.indices.sumOf { height(base)(it, s[it]).toDouble() }
        assertTrue("total=$total", total <= 400.01 && total > 395.0)
    }

    @Test fun `正面から離れるほど縮み、同じ距離なら同じだけ縮む`() {
        val base = List(9) { 50f }
        val s = TimelineDial.scales(base, 4, 300f, height(base))!!
        for (i in 0 until 4) assertTrue("$i", s[i] <= s[i + 1] + 1e-6f)
        for (i in 4 until 8) assertTrue("$i", s[i] >= s[i + 1] - 1e-6f)
        assertEquals(s[3], s[5], 1e-6f)
        assertEquals(s[0], s[8], 1e-6f)
    }

    @Test fun `正面が端なら、反対側だけが縮む`() {
        val base = List(8) { 50f }
        val s = TimelineDial.scales(base, 0, 300f, height(base))!!
        assertEquals(1f, s[0], 1e-6f)
        assertTrue(s[7] < s[1])
    }

    @Test fun `一番強く曲げても入らなければ、一番奥まで縮めて返す`() {
        val base = List(10) { 60f }
        val s = TimelineDial.scales(base, 0, 100f, height(base, min = 30f))!!
        assertEquals(kotlin.math.cos(TimelineDial.MAX_TURN), s[9], 1e-4f)
    }
}
