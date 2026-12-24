package jp.miyavi.android.kobitolauncher

import jp.miyavi.android.kobitolauncher.feature.feed.SourceLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 下のピルの並べ方。大きさは dp のまま（1dp = 1px）で確かめる。 */
class SourceLensTest {
    private val width = 336f
    private fun lens(n: Int) = SourceLens(n, 46f, 52f, 18f)

    /** 左から右へなぞると、どのサイトも飛ばさず、順に 1 回ずつ通る。 */
    @Test fun everySourceCanBeReached() {
        for (n in listOf(3, 7, 13, 19, 40, 101)) {
            val l = lens(n)
            val length = l.length(width)
            val seen = (0..(length * 2).toInt()).map { l.at(it / 2f, width, 1f) }
            assertEquals("$n 個", (0 until n).toList(), seen.distinct())
            assertEquals(seen.sorted(), seen)
        }
    }

    /** 指の所は、いつも見分けられる大きさになる。並びの長さは変わらない。 */
    @Test fun theOneUnderTheFingerIsLarge() {
        for (n in listOf(3, 13, 19, 40, 101)) {
            val l = lens(n)
            val length = l.length(width)
            for (f in listOf(0.2f, 0.5f, 0.8f)) {
                val i = l.at(length * f, width, 1f)
                val (a, b) = l.slot(i, length * f, width, 1f)
                assertTrue("$n 個で ${b - a}", b - a >= 32f)
                assertEquals(length, l.slot(n - 1, length * f, width, 1f).second, 0.1f)
            }
        }
    }
}
