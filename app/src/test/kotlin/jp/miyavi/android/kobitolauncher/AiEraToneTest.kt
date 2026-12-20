package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.core.icons.AiEraTone
import jp.miyavi.android.kobitolauncher.core.model.IconStyle
import jp.miyavi.android.kobitolauncher.core.model.LauncherSettings
import jp.miyavi.android.kobitolauncher.core.store.LauncherJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEraToneTest {
    private val n = 100
    private fun hls(c: Int) = FloatArray(3).also { AiEraTone.rgbToHls(c, it) }
    private fun solid(rgb: Int) = IntArray(n * n) { 0xFF000000.toInt() or rgb }
    private fun at(px: IntArray, x: Int, y: Int) = px[y * n + x]
    private fun hueDist(a: Float, b: Float) = kotlin.math.abs(((b - a + 1.5f) % 1f) - 0.5f)

    @Test
    fun blueStaysCoreAtTopAndTurnsLighterTowardVioletAtBottom() {
        val blue = 0x3186FF
        val px = solid(blue).also { AiEraTone.applyPixels(it, n, n) }
        val top = hls(at(px, 90, 2))      // the top corner, away from the light
        val bottom = hls(at(px, 50, 98))
        val core = hls(blue)
        assertTrue("top keeps the core hue", hueDist(top[0], core[0]) < 0.02f)
        assertTrue("bottom is lighter", bottom[1] > core[1] + 0.1f)
        assertTrue("bottom turns toward violet", bottom[0] > core[0] + 0.015f)
    }

    @Test
    fun whiteIsGreyAtTopAndWhiteAtBottom() {
        val px = solid(0xFFFFFF).also { AiEraTone.applyPixels(it, n, n) }
        assertTrue(hls(at(px, 95, 1))[1] < 0.92f)
        assertTrue(hls(at(px, 50, 98))[1] > 0.98f)
    }

    @Test
    fun existingGradientKeepsItsHues() {
        // a smooth left-to-right hue sweep (like Instagram) is one part and is not turned
        val px = IntArray(n * n) { i -> 0xFF000000.toInt() or AiEraTone.hlsToRgb((i % n) / n.toFloat() * 0.8f, 0.5f, 0.9f) }
        val before = px.copyOf()
        AiEraTone.applyPixels(px, n, n)
        for (x in listOf(10, 50, 90)) {
            assertTrue("hue at x=$x", hueDist(hls(before[98 * n + x])[0], hls(px[98 * n + x])[0]) < 0.02f)
        }
    }

    @Test
    fun oldMutedSettingIsReadAsAiEra() {
        val json = LauncherJson.encodeToString(LauncherSettings.serializer(), LauncherSettings(iconStyle = IconStyle.AiEra)).replace("\"AiEra\"", "\"Muted\"")
        assertEquals(IconStyle.AiEra, LauncherJson.decodeFromString(LauncherSettings.serializer(), json).iconStyle)
    }
}
